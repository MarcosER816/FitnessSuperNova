// Renders app/src/main/assets/body.glb with the app's own shaders (assets/shaders) in headless
// Chromium, to check the model without a phone.  Usage: node tools/preview_body.js <outdir>
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const assets = path.join(root, 'app/src/main/assets');
const out = process.argv[2] || 'preview';
fs.mkdirSync(out, { recursive: true });

const catalog = fs.readFileSync(path.join(root, 'app/src/main/java/com/fitnesssupernova/data/MuscleCatalog.kt'), 'utf8');
const muscles = [...catalog.matchAll(/Muscle\("(\w+)", "[^"]*", MuscleGroup\.(\w+)[\s\S]*?color = 0x([0-9A-F]+), shade = (\d)/g)]
  .map(m => ({ id: m[1], group: m[2], color: parseInt(m[3], 16) & 0xFFFFFF, shade: +m[4] }));

const page_src = `<!doctype html><body style="margin:0;background:#0D0F14"><canvas id=c width=540 height=960></canvas><script>
function parseGlb(buf){const dv=new DataView(buf);let o=12,json,bin;while(o<buf.byteLength){const len=dv.getUint32(o,true),t=dv.getUint32(o+4,true);
 if(t==0x4E4F534A)json=JSON.parse(new TextDecoder().decode(new Uint8Array(buf,o+8,len)));else bin=o+8;o+=8+len;}
 const acc=i=>{const a=json.accessors[i],v=json.bufferViews[a.bufferView],n={SCALAR:1,VEC2:2,VEC3:3,VEC4:4}[a.type];
  const off=bin+(v.byteOffset||0)+(a.byteOffset||0);const T={5126:Float32Array,5121:Uint8Array,5123:Uint16Array,5122:Int16Array}[a.componentType];
  return {data:new T(buf.slice(off,off+a.count*n*T.BYTES_PER_ELEMENT)),n,type:a.componentType,norm:!!a.normalized};};
 return json.meshes.map(m=>{const p=m.primitives[0];const at={};for(const k in p.attributes)at[k]=acc(p.attributes[k]);return {at,idx:acc(p.indices).data};});}
function persp(f,a,n,fa){const t=1/Math.tan(f/2);return [t/a,0,0,0,0,t,0,0,0,0,(fa+n)/(n-fa),-1,0,0,2*fa*n/(n-fa),0];}
function look(e,c){let z=[e[0]-c[0],e[1]-c[1],e[2]-c[2]];let l=Math.hypot(...z);z=z.map(v=>v/l);let x=[z[2],0,-z[0]];l=Math.hypot(...x);x=x.map(v=>v/l);
 const y=[z[1]*x[2]-z[2]*x[1],z[2]*x[0]-z[0]*x[2],z[0]*x[1]-z[1]*x[0]];const d=(a)=>-(a[0]*e[0]+a[1]*e[1]+a[2]*e[2]);
 return [x[0],y[0],z[0],0,x[1],y[1],z[1],0,x[2],y[2],z[2],0,d(x),d(y),d(z),1];}
function mul(a,b){const r=new Array(16).fill(0);for(let i=0;i<4;i++)for(let j=0;j<4;j++)for(let k=0;k<4;k++)r[j*4+i]+=a[k*4+i]*b[j*4+k];return r;}
window.render=(glbB64,vs,fs,NK,mus,view,motion)=>{
 const buf=Uint8Array.from(atob(glbB64),c=>c.charCodeAt(0)).buffer;const meshes=window._m||(window._m=parseGlb(buf));
 const gl=document.getElementById('c').getContext('webgl',{antialias:true});
 const sh=(t,s)=>{const o=gl.createShader(t);gl.shaderSource(o,'#define NK '+NK+'\\n#define NB 22\\n#define NMS '+Math.ceil(NK*2/4)+'\\n#define BULGE_SCALE 0.04\\n#define BULGE_N_SCALE 4.0\\n'+(motion?'#define SKIN\\n':'')+s);gl.compileShader(o);if(!gl.getShaderParameter(o,gl.COMPILE_STATUS))throw gl.getShaderInfoLog(o);return o;};
 const p=gl.createProgram();gl.attachShader(p,sh(gl.VERTEX_SHADER,vs));gl.attachShader(p,sh(gl.FRAGMENT_SHADER,fs));gl.bindAttribLocation(p,0,'aPos');gl.linkProgram(p);gl.useProgram(p);
 gl.enable(gl.DEPTH_TEST);gl.enable(gl.CULL_FACE);gl.viewport(0,0,540,960);gl.clearColor(13/255,15/255,20/255,1);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
 const e=[view.tx+view.dist*Math.cos(view.pitch)*Math.sin(view.yaw),view.ty+view.dist*Math.sin(view.pitch),view.tz+view.dist*Math.cos(view.pitch)*Math.cos(view.yaw)];
 const vp=mul(persp(32*Math.PI/180,540/960,0.05,20),look(e,[view.tx,view.ty,view.tz]));
 gl.uniformMatrix4fv(gl.getUniformLocation(p,'uVP'),false,vp);gl.uniform3fv(gl.getUniformLocation(p,'uEye'),e);
 gl.uniform3f(gl.getUniformLocation(p,'uTissue'),view.tissue,view.tissue,view.tissue);gl.uniform4fv(gl.getUniformLocation(p,'uMus'),new Float32Array(mus));gl.uniform1f(gl.getUniformLocation(p,'uDesat'),view.deep?0.75:0);if(motion){gl.uniform4fv(gl.getUniformLocation(p,'uB'),new Float32Array(motion.rows));const ms=new Float32Array(Math.ceil(NK*2/4)*4);ms.set(motion.bulge);gl.uniform4fv(gl.getUniformLocation(p,'uMs'),ms);gl.uniform2f(gl.getUniformLocation(p,'uGrip'),motion.grip[0],motion.grip[1]);}
 const keys=view.deep?['_POSITION_DEEP','_NORMAL_DEEP','_COLOR_DEEP','_MUSC_DEEP','JOINTS_0','WEIGHTS_0','_BULGE_DEEP','_BULGE_N_DEEP']:['POSITION','NORMAL','COLOR_0','_MUSC','JOINTS_0','WEIGHTS_0','_BULGE','_BULGE_N'];
 for(const m of meshes){['aPos','aNor','aCol','aMus','aJ','aW','aBl','aBn'].forEach((n,i)=>{const a=m.at[keys[i]],loc=gl.getAttribLocation(p,n);if(loc<0)return;const b=gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER,b);gl.bufferData(gl.ARRAY_BUFFER,a.data,gl.STATIC_DRAW);gl.enableVertexAttribArray(loc);gl.vertexAttribPointer(loc,a.n,a.type,a.norm,0,0);});
  const ib=gl.createBuffer();gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,ib);gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,m.idx,gl.STATIC_DRAW);gl.drawElements(gl.TRIANGLES,m.idx.length,gl.UNSIGNED_SHORT,0);}
 if(motion&&motion.pieces)drawProps(gl,vp,e,motion);
 return gl.getError();};
function cylinder(seg){const v=[];const put=(...a)=>v.push(...a);for(let i=0;i<seg;i++){const a0=2*Math.PI*i/seg,a1=2*Math.PI*(i+1)/seg;
 const x0=Math.sin(a0),z0=Math.cos(a0),x1=Math.sin(a1),z1=Math.cos(a1);
 put(x0,-.5,z0,x0,0,z0,x1,-.5,z1,x1,0,z1,x1,.5,z1,x1,0,z1, x0,-.5,z0,x0,0,z0,x1,.5,z1,x1,0,z1,x0,.5,z0,x0,0,z0,
 0,.5,0,0,1,0,x0,.5,z0,0,1,0,x1,.5,z1,0,1,0, 0,-.5,0,0,-1,0,x1,-.5,z1,0,-1,0,x0,-.5,z0,0,-1,0);}return new Float32Array(v);}
function box(){const v=[];const F=[[1,0,0,0,1,0,0,0,1],[-1,0,0,0,0,1,0,1,0],[0,1,0,0,0,1,1,0,0],[0,-1,0,1,0,0,0,0,1],[0,0,1,1,0,0,0,1,0],[0,0,-1,0,1,0,1,0,0]];
 for(const f of F){const c=(a,b)=>[0,1,2].map(i=>f[i]*.5+f[3+i]*a+f[6+i]*b);const q=[c(-.5,-.5),c(.5,-.5),c(.5,.5),c(-.5,.5)];for(const k of [0,1,2,0,2,3])v.push(...q[k],f[0],f[1],f[2]);}return new Float32Array(v);}
function drawProps(gl,vp,e,m){const sh=(t,s)=>{const o=gl.createShader(t);gl.shaderSource(o,s);gl.compileShader(o);if(!gl.getShaderParameter(o,gl.COMPILE_STATUS))throw gl.getShaderInfoLog(o);return o;};
 const p=gl.createProgram();gl.attachShader(p,sh(gl.VERTEX_SHADER,window._pvs));gl.attachShader(p,sh(gl.FRAGMENT_SHADER,window._pfs));gl.bindAttribLocation(p,0,'aPos');gl.linkProgram(p);gl.useProgram(p);
 for(let i=0;i<8;i++)gl.disableVertexAttribArray(i);
 gl.uniformMatrix4fv(gl.getUniformLocation(p,'uVP'),false,vp);gl.uniform3fv(gl.getUniformLocation(p,'uEye'),e);
 const meshes=[cylinder(24),box()].map(d=>{const b=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,b);gl.bufferData(gl.ARRAY_BUFFER,d,gl.STATIC_DRAW);return {b,n:d.length/6};});
 const aP=gl.getAttribLocation(p,'aPos'),aN=gl.getAttribLocation(p,'aNor');
 const draw=(shape,rows,color)=>{const mm=meshes[shape];gl.bindBuffer(gl.ARRAY_BUFFER,mm.b);gl.enableVertexAttribArray(aP);gl.vertexAttribPointer(aP,3,gl.FLOAT,false,24,0);gl.enableVertexAttribArray(aN);gl.vertexAttribPointer(aN,3,gl.FLOAT,false,24,12);
  gl.uniform4fv(gl.getUniformLocation(p,'uR'),new Float32Array(rows));gl.uniform3f(gl.getUniformLocation(p,'uColor'),(color>>16&255)/255,(color>>8&255)/255,(color&255)/255);gl.drawArrays(gl.TRIANGLES,0,mm.n);};
 const v=m.view,r=Math.max(1.1,v[3]*1.25);draw(0,[r,0,0,v[0],0,.01,0,-.006,0,0,r,v[2]],0x1F232B);
 m.pieces.forEach((pc,i)=>draw(pc[0],m.props.slice(i*12,i*12+12),pc[1]));}
</script>`;

const hex = c => [(c >> 16 & 255) / 255, (c >> 8 & 255) / 255, (c & 255) / 255, 1];
const lerp = (a, b, k) => { const ch = s => Math.round(((a >> s) & 255) * (1 - k) + ((b >> s) & 255) * k) << s; return ch(16) | ch(8) | ch(0); };
const LEVELS = [0x6B7280, 0xEF4444, 0xEAB308, 0x22C55E, 0x3B82F6, 0xA855F7];
const DARK = 0x15171D;
const SHADE_K = [0, 0.16, -0.16, 0.3, -0.28];  // BodyRenderer.shade
const shade = (c, s) => { const k = SHADE_K[s]; return k >= 0 ? lerp(c, 0xFFFFFF, k) : lerp(c, 0, -k); };
function colors(focus, selected) {
  return muscles.flatMap((m, i) => {
    // ANATOMY=1: every muscle its own colour (the app's "Anatomy colours"); else a mix of status colours, shaded
    let c = process.env.ANATOMY ? m.color : shade(LEVELS[(i * 7) % 6], m.shade);
    if (focus && m.group !== focus) c = lerp(c, DARK, 0.78);
    if (selected) c = m.id === selected ? lerp(c, 0xFFFFFF, 0.25) : lerp(c, DARK, 0.4);
    return hex(c);
  });
}
(async () => {
  const b = await chromium.launch({ args: ['--use-gl=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const page = await b.newPage({ viewport: { width: 540, height: 960 } });
  page.on('console', m => console.log('page:', m.text()));
  await page.setContent(page_src);
  const glb = fs.readFileSync(path.join(assets, 'body.glb')).toString('base64');
  const vs = fs.readFileSync(path.join(assets, 'shaders/body.vert'), 'utf8');
  const fs_ = fs.readFileSync(path.join(assets, 'shaders/body.frag'), 'utf8');
  await page.evaluate(([a, b]) => { window._pvs = a; window._pfs = b; }, [fs.readFileSync(path.join(assets, 'shaders/prop.vert'), 'utf8'), fs.readFileSync(path.join(assets, 'shaders/body.frag'), 'utf8')]);
  // same framing as BodyRenderer.frameView (portrait 540 × 960)
  const framing = v => { const half = Math.min(16, Math.atan(Math.tan(16 * Math.PI / 180) * 540 / 960) * 180 / Math.PI);
    return { tx: v[0], ty: v[1], tz: v[2], dist: Math.min(7, v[3] * .92 / Math.sin(half * Math.PI / 180)), pitch: .12,
      yaw: process.env.YAW ? Number(process.env.YAW) : v[4], tissue: process.env.DEEP ? 0.6 : 0.85, deep: !!process.env.DEEP }; };
  const whole = { tx: 0, ty: 0.92, tz: 0, dist: 3.2, pitch: 0.08, yaw: 0, tissue: 0.85, deep: false };
  const motionDir = process.argv[3];
  if (motionDir) {
    const names = (process.argv[4] || 'Squat,Biceps_curl').split(',');
    const readMotion = f => { const b = fs.readFileSync(f); const dv = new DataView(b.buffer, b.byteOffset, b.byteLength);
      if (dv.getInt32(4, true) !== 3) throw new Error(f + ': not a v3 motion file');
      const nb = dv.getInt32(12, true), nm = dv.getInt32(16, true), frames = dv.getInt32(20, true), np = dv.getInt32(28, true);
      const view = [0, 1, 2, 3, 4].map(i => dv.getFloat32(32 + i * 4, true));
      const grip = [dv.getFloat32(52, true), dv.getFloat32(56, true)];
      const pieces = []; for (let i = 0; i < np; i++) pieces.push([dv.getInt32(60 + i * 8, true), dv.getInt32(64 + i * 8, true) & 0xFFFFFF]);
      const off = 60 + np * 8;
      const fl = new Float32Array(b.buffer.slice(b.byteOffset + off, b.byteOffset + b.byteLength));
      const R = frames * nb * 12, M = frames * nm;
      return { frames, view, frame: f => ({ rows: Array.from(fl.subarray(f * nb * 12, (f + 1) * nb * 12)), bulge: Array.from(fl.subarray(R + f * nm, R + (f + 1) * nm)),
        pieces, view, grip, props: Array.from(fl.subarray(R + M + f * np * 12, R + M + (f + 1) * np * 12)) }) }; };
    for (const name of names) {
      const m = readMotion(path.join(motionDir, name + '.bin'));
      for (const ph of (process.env.PHASES ? process.env.PHASES.split(',').map(Number) : [0, 0.25, 0.5])) {
        const f = Math.floor(ph * m.frames);
        const fr = m.frame(f);
        let cam = framing(m.view);
        // HAND=L or R: close-up of that hand (mid-hand of the wrist bone, posed)
        // FOCUS=bone,x,y,z: close-up of that (rest-pose) point of a bone instead
        if (process.env.HAND || process.env.FOCUS) {
          const fo = process.env.FOCUS ? process.env.FOCUS.split(',').map(Number) : null;
          const bi = fo ? fo[0] : process.env.HAND === 'L' ? 7 : 14, q = fo ? fo.slice(1) : process.env.HAND === 'L' ? [0.3275, 0.81, 0.03] : [-0.3275, 0.81, 0.03];
          const r = fr.rows.slice(bi * 12, bi * 12 + 12), at = k => r[k * 4] * q[0] + r[k * 4 + 1] * q[1] + r[k * 4 + 2] * q[2] + r[k * 4 + 3];
          cam = { ...cam, tx: at(0), ty: at(1), tz: at(2), dist: Number(process.env.HANDDIST || 0.55), pitch: Number(process.env.PITCH || 0.15) };
        }
        const err = await page.evaluate(([g, v, f2, n, mu, w, mo]) => window.render(g, v, f2, n, mu, w, mo),
          [glb, vs, fs_, muscles.length, colors(process.env.GROUP), cam, fr]);
        if (err) console.log(name, 'GL error', err);
        await page.screenshot({ path: path.join(out, `${name}_${String(Math.round(ph * 100)).padStart(3, '0')}.png`) });
      }
    }
    await b.close(); console.log('motion frames written'); return;
  }
  const shots = {
    front: [whole, colors()],
    back: [{ ...whole, yaw: Math.PI }, colors()],
    side: [{ ...whole, yaw: Math.PI / 2 }, colors()],
    deep_front: [{ ...whole, deep: true, tissue: 0.6 }, colors()],
    deep_back: [{ ...whole, deep: true, tissue: 0.6, yaw: Math.PI }, colors()],
    chest: [{ ...whole, ty: 1.36, tz: 0.06, dist: 1.0, pitch: 0.1, tissue: 0.45 }, colors('CHEST')],
    legs_selected: [{ ...whole, ty: 0.6, dist: 2.2, tissue: 0.45 }, colors('LEGS', 'vl')],
  };
  for (const [name, [view, mus]] of Object.entries(shots)) {
    const err = await page.evaluate(([g, v, f, n, m, w]) => window.render(g, v, f, n, m, w), [glb, vs, fs_, muscles.length, mus, view]);
    if (err) console.log(name, 'GL error', err);
    await page.screenshot({ path: path.join(out, name + '.png') });
  }
  await b.close();
  console.log('wrote', Object.keys(shots).length, 'images to', out, '(' + muscles.length + ' muscles)');
})();
