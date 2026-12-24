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
  await serve(page);
  await page.goto(ORIGIN + 'index.html');
  await page.waitForFunction(() => window.FSN && window.FSN.state && window.FSN.state().ready, null, { timeout: 300000 });
  const d = await page.evaluate(() => window.FSN.dump());
  const { arr, ...meta } = d;
  fs.writeFileSync(path.join(assets, 'native.json'), JSON.stringify(meta));
  const keep = ['BM', 'GRID', 'PA', 'DEL', 'FAT', 'ACD', 'X', 'XN', 'DYN'];
  fs.writeFileSync(path.join(assets, 'rest.bin'), fsnb(Object.fromEntries(keep.map((k) => [k, arr[k]]))));
  console.log('native.json', JSON.stringify(meta).length, 'rest.bin', fs.statSync(path.join(assets, 'rest.bin')).size, 'rows', meta.NR, 'bones', meta.NB);
  const scenes = process.argv[2] ? JSON.parse(fs.readFileSync(process.argv[2], 'utf8')) : {};
  fs.mkdirSync(tests, { recursive: true });
  for (const [name, sc] of Object.entries(scenes)) {
    const s = await page.evaluate((o) => window.FSN.dump(o), { ...sc, shaders: false });
    const { arr: a, ...m } = s;
    fs.writeFileSync(path.join(tests, name + '.json'), JSON.stringify(m));
    fs.writeFileSync(path.join(tests, name + '.bin'), fsnb(a));
    console.log(name, 'written');
  }
  await browser.close();
}
main().catch((e) => { console.error(e); process.exit(1); });
