// Runs tools/muscle_reference.html in headless Chromium and dumps the sculpted body surface
// (positions, normals, base colours, per-vertex muscle) plus the muscle catalogue.
// Usage: node tools/export_reference.js <out-dir>
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
(async () => {
  const out = process.argv[2];
  fs.mkdirSync(out, { recursive: true });
  let html = fs.readFileSync(path.join(__dirname, 'muscle_reference.html'), 'utf8');
  const hook = "$('#load').style.display='none';ready=true;";
  if (!html.includes(hook)) throw new Error('hook not found');
  // after the normal (superficial) surface, also build the "deep layer": every muscle sculpted
  // above layer 1 hidden, so the deep muscles underneath become the visible surface
  html = html.replace(hook, hook + `{const b=BODY,cp=a=>a.slice();const S={P:cp(b.P),N:cp(b.N),C:cp(b.C),D:cp(b.D),Id:cp(b.Id)};
    for(const d of DEF)if(d[1]>=2)hidden.add(d[0]);surface();const Dp={P:cp(b.P),N:cp(b.N),C:cp(b.C),D:cp(b.D),Id:cp(b.Id)};
    hidden.clear();surface();window.__EXP={BODY,S,Dp,KEYS,INFO,GROUPS,DEF};}`);
  const tmp = path.join(out, 'page.html');
  fs.writeFileSync(tmp, html);
  const browser = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const page = await browser.newPage({ viewport: { width: 1200, height: 900 } });
  page.on('console', m => console.log('page:', m.text()));
  page.on('pageerror', e => console.log('pageerror:', e.message));
  await page.goto('file://' + tmp);
  await page.waitForFunction(() => window.__EXP, null, { timeout: 600000, polling: 1000 });
  const meta = await page.evaluate(() => {
    const e = window.__EXP, b = e.BODY;
    return { keys: e.KEYS, info: e.INFO, groups: e.GROUPS, nv: b.nv, ni: b.I.length,
      defs: e.DEF.map(d => [d[0], d[1], !!d[2].tendon]) };
  });
  fs.writeFileSync(path.join(out, 'meta.json'), JSON.stringify(meta));
  const arrays = [['I', 'e.BODY.I']];
  for (const v of ['S', 'Dp']) for (const k of ['P', 'N', 'C', 'D', 'Id']) arrays.push([v + '_' + k, 'e.' + v + '.' + k]);
  for (const [name, expr] of arrays) {
    const b64 = await page.evaluate(expr => {
      const e = window.__EXP; const a = eval(expr);
      const u8 = new Uint8Array(a.buffer, a.byteOffset, a.byteLength);
      let s = ''; for (let i = 0; i < u8.length; i += 0x8000) s += String.fromCharCode.apply(null, u8.subarray(i, i + 0x8000));
      return btoa(s);
    }, expr);
    fs.writeFileSync(path.join(out, name + '.bin'), Buffer.from(b64, 'base64'));
  }
  await page.screenshot({ path: path.join(out, 'reference.png') });
  console.log('exported', meta.nv, 'vertices', meta.ni / 3, 'triangles');
  await browser.close();
})();
