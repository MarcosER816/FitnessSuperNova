// Renders the avatar page (app/src/main/assets/avatar) in a headless browser, the way the app shows it.
//   node tools/avatar_shots.js OUT_DIR [scenes.json]
// scenes.json: [{name, w, h, set: {...FSN.set...}, wait: ms, eval: "js"}]; without it, a standard set of views.
// Or {host: {avatar: "saved JSON"}, scenes: [...]}: the page runs as inside the app (FSNHost), with that saved avatar.
const { serve, launch, ORIGIN } = require('./bake_avatar.js');
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const os = require('os');

const out = path.resolve(process.argv[2] || 'avatar-shots');
const src = path.join(__dirname, '..', 'app', 'src', 'main', 'assets', 'avatar');
const status = { bic: 0xFFEF4444, brach: 0xFFEF4444, brad: 0xFFF59E0B, trilong: 0xFF22C55E, trilat: 0xFF22C55E, trimed: 0xFF22C55E, dela: 0xFFF59E0B };
const given = process.argv[3] ? JSON.parse(fs.readFileSync(process.argv[3], 'utf8')) : null;
const host = given && !Array.isArray(given) ? given.host : null;
const scenes = given ? (Array.isArray(given) ? given : given.scenes) : [
  { name: 'muscles', set: { mode: 'embed', layer: 'muscle', colors: null, focus: { ids: [], yaw: 0.5, snap: true } } },
  { name: 'status', set: { mode: 'embed', layer: 'muscle', colors: status, defaultColor: 0xFF6B7280, focus: { ids: [], yaw: 0, snap: true } } },
  { name: 'fat', set: { mode: 'embed', layer: 'fat', colors: null, focus: { ids: [], yaw: 0.5, snap: true } } },
  { name: 'skin', set: { mode: 'embed', layer: 'skin', focus: { ids: [], yaw: 0.5, snap: true } } },
  { name: 'arms_focus', set: { mode: 'embed', layer: 'muscle', colors: status, defaultColor: 0xFF6B7280, focus: { ids: ['bic', 'brach', 'trilong', 'trilat', 'brad'], snap: true } } },
  { name: 'editor', w: 390, h: 844, set: { mode: 'editor', colors: null, layer: 'muscle' } },
];

(async () => {
  fs.mkdirSync(out, { recursive: true });
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'avatar-'));
  fs.copyFileSync(path.join(__dirname, 'muscle_generator', 'index.html'), path.join(dir, 'index.html'));
  fs.writeFileSync(path.join(dir, 'body.bin'), zlib.gunzipSync(fs.readFileSync(path.join(src, 'body.bin.gz'))));
  const browser = await launch();
  const page = await browser.newPage({ viewport: { width: 360, height: 560 } });
  page.on('pageerror', (e) => console.log('page error:', e.message));
  page.on('console', (m) => { if (m.type() === 'error' || m.text().startsWith('post')) console.log('console:', m.text().slice(0, 200)); });
  await serve(page, dir);
  if (host) {
    // the app's side of the bridge: what the page posts is logged, the avatar it saves is kept
    await page.exposeFunction('__hostPost', (j) => console.log('post', j));
    await page.addInitScript((a) => {
      let saved = a || '';
      window.FSNHost = { post: (j) => window.__hostPost(j), avatar: () => saved, save: (j) => { saved = j; window.__hostPost(JSON.stringify({ type: 'saved', avatar: j })); } };
    }, host.avatar || '');
  }
  await page.goto(ORIGIN + 'index.html');
  await page.waitForFunction(() => window.FSN && window.FSN.state && window.FSN.state().ready, null, { timeout: 120000, polling: 250 });
  for (const s of scenes) {
    await page.setViewportSize({ width: s.w || 360, height: s.h || 560 });
    await page.evaluate((o) => window.FSN.set(o), s.set || {});
    if (s.eval) await page.evaluate(s.eval);
    await page.waitForTimeout(s.wait || 6000);
    await page.screenshot({ path: path.join(out, s.name + '.png') });
    console.log('shot', s.name);
  }
  await browser.close();
  fs.rmSync(dir, { recursive: true, force: true });
})().catch((e) => { console.error(e); process.exit(1); });
