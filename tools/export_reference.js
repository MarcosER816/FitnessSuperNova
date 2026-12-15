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
  // muscles sculpted above layer 1 that stay in the deep layer anyway (the plantaris lies on the soleus,
  // under the calves: hidden with them it would never show)
  const SHOW_DEEP = ['plant'];
  html = html.replace(hook, hook + `const SHOW_DEEP=${JSON.stringify(SHOW_DEEP)};{const b=BODY,cp=a=>a.slice();const S={P:cp(b.P),N:cp(b.N),C:cp(b.C),D:cp(b.D),Id:cp(b.Id),G4:cp(b.G4),Gr:cp(b.Gr)};
    for(const d of DEF)if(d[1]>=2&&!SHOW_DEEP.includes(d[0]))hidden.add(d[0]);const HID=[...hidden];surface();const Dp={P:cp(b.P),N:cp(b.N),C:cp(b.C),D:cp(b.D),Id:cp(b.Id),G4:cp(b.G4),Gr:cp(b.Gr)};
    hidden.clear();surface();window.__EXP={BODY,S,Dp,HID,KEYS,INFO,GROUPS,DEF,SKEL:{bones:BONES.map(b=>({k:b.k,n:b.n||'',t:b.t||'',sx:b.sx||0,p:b.p,par:b.par,end:b.end||null,src:b.src||'',div:b.div||1})),joints:JT}};window.__FK=(d,act)=>{ACT=new Set(act||[]);const T=target(d);BONES.forEach((b,i)=>{b.a={x:0,y:0,z:0};Object.assign(b.a,T[i])});poseChanged();const r={bm:Array.from(BM),msf:Array.from(MSF.slice(0,KEYS.length*2)),a:BONES.map(b=>({...b.a}))};ACT=new Set();BONES.forEach(b=>b.a={x:0,y:0,z:0});poseChanged();return r};}`);
  // also keep each muscle's own thickness (its mass at that spot) next to its stacked height: the borders follow it
  for (const [from, to] of [
    ['B.push(v.sp[0],v.sp[1],v.sp[2],v.tot,ki,v.u,v.t,v.ten,v.ca,f[0],f[1],f[2])', 'B.push(v.sp[0],v.sp[1],v.sp[2],v.tot,ki,v.u,v.t,v.ten,v.ca,f[0],f[1],f[2],v.h)'],
    ['for(let e=0;e<B.length;e+=12)', 'for(let e=0;e<B.length;e+=13)'],
    ['const cK=new Int16Array(nv*3).fill(-1),', 'const cO=window.__cO=new Float32Array(nv*3),OWN=new Float64Array(NK),cK=new Int16Array(nv*3).fill(-1),'],
    ['W[k]+=w;const q=k*8;', 'W[k]+=w;OWN[k]+=w*B[e+12];const q=k*8;'],
    ['cK[c]=k;cH[c]=A[q]/w;', 'cK[c]=k;cH[c]=A[q]/w;cO[c]=OWN[k]/w;'],
    ['for(const k of touched){W[k]=0;', 'for(const k of touched){W[k]=0;OWN[k]=0;'],
  ]) {
    if (html.split(from).length !== 2) throw new Error('patch not found: ' + from);
    html = html.replace(from, to);
  }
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
    return { keys: e.KEYS, info: e.INFO, groups: e.GROUPS, nv: b.nv, ni: b.I.length, fs: b.FS, deepHidden: e.HID,
      defs: e.DEF.map(d => [d[0], d[1], !!d[2].tendon]) };
  });
  fs.writeFileSync(path.join(out, 'meta.json'), JSON.stringify(meta));
  // skeleton: bone pivots, parents and joint axes, for posing in the app
  const skel = await page.evaluate(() => window.__EXP.SKEL);
  fs.writeFileSync(path.join(out, 'skeleton.json'), JSON.stringify(skel));
  // reference results of the posing code, to test the app's port against
  const cases = [
    [{}, []],
    [{ hip: { x: 100 }, knee: { x: 115 }, ankle: { x: -28 }, waist: { x: 28 }, shoulder: { x: 85 } }, ['vl', 'vm', 'rf', 'gmax', 'addm', 'erec']],
    [{ elbow: { x: 130 }, shoulder: { x: 12 }, wrist: { x: 15 } }, ['bic', 'brach', 'brad', 'fcr', 'fds']],
    [{ shoulder: { x: 122, z: 15 }, elbow: { x: 67 } }, ['dela', 'dell']],
    [{ shoulder: { z: 90 }, elbow: { x: 15 } }, []],
    [{ hipL: { x: 24 }, hipR: { x: -24 }, kneeL: { x: 6 }, kneeR: { x: 44 }, shoulderL: { x: -20 }, shoulderR: { x: 20 }, elbow: { x: 20 }, waist: { y: -6 } }, []],
    [{ waist: { x: 45 }, chest: { x: 30 }, neck: { x: 25, y: 30 } }, ['rect']],
    [{ hip: { z: -30, y: 20 } }, []],
    [{ shoulder: { x: 170, z: 170, y: 40 }, girdle: { z: 20, y: -10 } }, []],
    [{ waist: { x: -20, z: 20, y: 30 }, chest: { y: 28 }, wristL: { z: 30 }, ankleR: { x: 40 } }, []],
  ];
  const fk = [];
  for (const [d, act] of cases) fk.push({ pose: d, act, ...(await page.evaluate(([d, a]) => window.__FK(d, a), [d, act])) });
  fs.writeFileSync(path.join(out, 'fk_cases.json'), JSON.stringify(fk));
  // how the muscles are built: per vertex the three highest muscles (cK), their heights over the body (cH) and
  // their own thickness there (cO),
  // with the bare body (P0) and its push direction (Gn), so the borders can be cut where two muscles have the same mass
  const arrays = [['I', 'e.BODY.I'], ['BJ', 'e.BODY.BJ'], ['BW', 'e.BODY.BW'], ['cK', 'e.BODY.cK'], ['cH', 'e.BODY.cH'], ['cO', 'window.__cO'],
    ['P0', 'Float32Array.from(e.BODY.P0)'], ['Gn', 'e.BODY.Gn']];
  for (const v of ['S', 'Dp']) for (const k of ['P', 'N', 'C', 'D', 'Id', 'G4', 'Gr']) arrays.push([v + '_' + k, 'e.' + v + '.' + k]);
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
