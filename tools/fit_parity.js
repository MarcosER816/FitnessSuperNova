// The page's fit of a movement to the figure (76_fit.js) against the app's own (avatar/MotionFit.kt): the cases MotionFitTest
// writes to app/build/fit_cases are played in the page and the equipment's offsets, the lift and the limbs' angles compared.
//   ./gradlew :app:testDebugUnitTest --tests '*MotionFitTest.writeCases' && python3 tools/muscle_generator/build.py && node tools/fit_parity.js
const fs = require('fs');
const path = require('path');
const { serve, launch, ORIGIN } = require('./bake_avatar.js');

const root = path.join(__dirname, '..');
const assets = path.join(root, 'app', 'src', 'main', 'assets', 'avatar');
const cases = path.join(root, 'app', 'build', 'fit_cases');

async function main() {
  const browser = await launch();
  const page = await browser.newPage({ viewport: { width: 360, height: 640 } });
  page.on('pageerror', (e) => console.log('page error:', e.message));
  const bin = path.join(assets, 'body.bin'), made = !fs.existsSync(bin);
  if (made) fs.writeFileSync(bin, require('zlib').gunzipSync(fs.readFileSync(path.join(assets, 'body.bin.gz'))));
  process.on('exit', () => { if (made && fs.existsSync(bin)) fs.unlinkSync(bin); });
  await serve(page, assets);
  await page.goto(ORIGIN + 'index.html');
  await page.waitForFunction(() => window.FSN && window.FSN.state && window.FSN.state().ready, null, { timeout: 120000, polling: 500 });
  let bad = 0;
  for (const f of fs.readdirSync(cases).filter((n) => n.endsWith('.json'))) {
    const c = JSON.parse(fs.readFileSync(path.join(cases, f), 'utf8'));
    const r = await page.evaluate((c) => window.FSN.fitProbe(c), c);
    const raw = await page.evaluate((c) => window.FSN.fitProbe({ ...c, raw: true }), c);
    let moved = 0;
    raw.ang.forEach((a, i) => a.forEach((v, j) => { moved = Math.max(moved, Math.abs(v - r.ang[i][j])); }));
    let worstA = 0, worstO = Math.abs(r.lift - c.lift);
    r.ang.forEach((a, i) => a.forEach((v, j) => { worstA = Math.max(worstA, Math.abs(v - c.angles[i][j])); }));
    for (const k of new Set([...Object.keys(r.off), ...Object.keys(c.off)])) {
      const a = r.off[k] || [0, 0, 0], b = c.off[k] || [0, 0, 0];
      for (let i = 0; i < 3; i++) worstO = Math.max(worstO, Math.abs(a[i] - b[i]));
    }
    const ok = worstA < 1.5 && worstO < .01;
    if (!ok) bad++;
    console.log(`${ok ? 'ok ' : 'BAD'} ${c.name}/${f.split('-').pop().replace('.json', '')}: angles ${worstA.toFixed(2)}°, equipment ${(worstO * 100).toFixed(2)} cm (the fit turned joints up to ${moved.toFixed(1)}°, moved ${Object.keys(r.off).length} pieces)`);
  }
  await browser.close();
  process.exit(bad ? 1 : 0);
}
main().catch((e) => { console.error(e); process.exit(1); });
