// Hands what the app's own OpenGL renderer needs over from the generator page, which stays the reference implementation:
//   app/src/main/assets/avatar/native.json  shaders, fixed numbers, the muscles' rows
//   app/src/main/assets/avatar/rest.bin     what the page uploads to the GPU for the default body at rest (FSNB, f32 arrays)
// and, with a scenes file, the same for other bodies and poses as test data (app/src/test/resources/native/<name>.bin).
//
//   python3 tools/muscle_generator/build.py && node tools/export_native.js [scenes.json]
const fs = require('fs');
const path = require('path');
const { serve, launch, ORIGIN } = require('./bake_avatar.js');

const root = path.join(__dirname, '..');
const assets = path.join(root, 'app', 'src', 'main', 'assets', 'avatar');
const tests = path.join(root, 'app', 'src', 'test', 'resources', 'native');

/** FSNB file of plain f32 arrays (65_cache.js reads the same layout) */
function fsnb(arrays) {
  const head = { v: 1, parts: { d: {} } }, blobs = [];
  let off = 0;
  for (const [k, b64] of Object.entries(arrays)) {
    const buf = Buffer.from(b64, 'base64');
    head.parts.d[k] = { enc: 'f32', n: buf.length / 4, off, c: 1 };
    blobs.push([off, buf]);
    off += Math.ceil(buf.length / 4) * 4;
  }
  let hj = Buffer.from(JSON.stringify(head));
  const hl = Math.ceil(hj.length / 4) * 4;
  hj = Buffer.concat([hj, Buffer.alloc(hl - hj.length, 32)]);
  const out = Buffer.alloc(12 + hl + off);
  out.write('FSNB', 0, 'latin1');
  out.writeUInt32LE(1, 4);
  out.writeUInt32LE(hl, 8);
  hj.copy(out, 12);
  for (const [o, b] of blobs) b.copy(out, 12 + hl + o);
  return out;
}

async function main() {
  const browser = await launch();
  const page = await browser.newPage({ viewport: { width: 360, height: 640 } });
  page.on('pageerror', (e) => console.log('page error:', e.message));
  // the saved figure, unpacked next to the page for now: without it the page builds the figure itself, which takes minutes
  const bin = path.join(assets, 'body.bin'), made = !fs.existsSync(bin);
  if (made) fs.writeFileSync(bin, require('zlib').gunzipSync(fs.readFileSync(path.join(assets, 'body.bin.gz'))));
  process.on('exit', () => { if (made && fs.existsSync(bin)) fs.unlinkSync(bin); });
  await serve(page, assets);
  await page.goto(ORIGIN + 'index.html');
  page.on('console', (m) => { if (!m.text().includes('GL Driver')) console.log('page:', m.text().slice(0, 300)); });
  try {
    await page.waitForFunction(() => window.FSN && window.FSN.state && window.FSN.state().ready, null, { timeout: 120000, polling: 500 });
  } catch (e) {
    console.log('not ready:', await page.evaluate(() => (document.querySelector('#load') || {}).textContent));
    throw e;
  }
  const d = await page.evaluate(() => window.FSN.dump());
  const { arr, ...meta } = d;
  fs.writeFileSync(path.join(assets, 'native.json'), JSON.stringify(meta));
  const keep = ['BM', 'GRID', 'PA', 'DEL', 'FAT', 'ACD', 'X', 'XN', 'DYN'];
  fs.writeFileSync(path.join(assets, 'rest.bin'), fsnb(Object.fromEntries(keep.map((k) => [k, arr[k]]))));
  console.log('native.json', JSON.stringify(meta).length, 'rest.bin', fs.statSync(path.join(assets, 'rest.bin')).size, 'rows', meta.NR, 'bones', meta.NB);
  const st = await page.evaluate(() => window.FSN.statics());
  fs.writeFileSync(path.join(assets, 'sim.json'), JSON.stringify(st));
  console.log('sim.json', JSON.stringify(st).length, 'nodes', st.NN, 'fibers', st.FIB.length);
  const scenes = process.argv[2] ? JSON.parse(fs.readFileSync(process.argv[2], 'utf8')) : {};
  fs.mkdirSync(tests, { recursive: true });
  for (const [name, sc] of Object.entries(scenes)) {
    const t0 = Date.now();
    const s = await page.evaluate((o) => window.FSN.dump(o), { ...sc, shaders: false });
    console.log(name, Date.now() - t0, 'ms');
    const { arr: a, ...m } = s;
    fs.writeFileSync(path.join(tests, name + '.json'), JSON.stringify(m));
    fs.writeFileSync(path.join(tests, name + '.bin'), fsnb(a));
    console.log(name, 'written');
  }
  await browser.close();
}
main().catch((e) => { console.error(e); process.exit(1); });
