// Shapes the bones and the skin of the avatar once, in a headless browser, and saves them as
// app/src/main/assets/avatar/body.bin, so the app loads them instead of building them on the phone.
//
//   python3 tools/muscle_generator/build.py && node tools/bake_avatar.js [avatar dir]
//
// The page is served from a made-up https origin (as the app does), so it can fetch its files.
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

const dir = path.resolve(process.argv[2] || path.join(__dirname, '..', 'app', 'src', 'main', 'assets', 'avatar'));
const ORIGIN = 'https://appassets.androidplatform.net/assets/avatar/';
/** the page (python3 tools/muscle_generator/build.py), served with the app's avatar assets unless the folder has its own */
const PAGE = path.join(__dirname, 'muscle_generator', 'index.html');

/** serves `dir` at ORIGIN; anything missing is a 404 */
async function serve(page, root = dir) {
  await page.route(ORIGIN + '**', (route) => {
    const rel = decodeURIComponent(new URL(route.request().url()).pathname.replace('/assets/avatar/', '')).split('?')[0] || 'index.html';
    const own = path.join(root, rel), f = rel === 'index.html' && !fs.existsSync(own) ? PAGE : own;
    if (f !== PAGE && !f.startsWith(root) || !fs.existsSync(f)) return route.fulfill({ status: 404, body: '' });
    const type = f.endsWith('.html') ? 'text/html' : 'application/octet-stream';
    route.fulfill({ status: 200, body: fs.readFileSync(f), headers: { 'content-type': type } });
  });
}

async function launch() {
  return chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
}

async function bake() {
  const browser = await launch();
  const page = await browser.newPage({ viewport: { width: 360, height: 640 }, acceptDownloads: true });
  page.on('console', (m) => { if (m.text().startsWith('@')) console.log(m.text().slice(0, 2000)); });
  page.on('pageerror', (e) => console.log('page error:', e.message));
  await page.addInitScript(() => { window.FSN_BAKE = 1; });
  await serve(page);
  const dl = page.waitForEvent('download', { timeout: 300000 });
  await page.goto(ORIGIN + 'index.html');
  const d = await dl;
  const out = path.join(dir, 'body.bin');
  await d.saveAs(out);
  console.log(out, fs.statSync(out).size, 'bytes');
  await browser.close();
}

module.exports = { serve, launch, ORIGIN };
if (require.main === module) bake().catch((e) => { console.error(e); process.exit(1); });
