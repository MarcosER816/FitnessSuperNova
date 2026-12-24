/* ---------- what the app's own renderer needs (tools/export_native.js) ----------
   The app draws the figure itself with OpenGL ES, with these same shaders. FSN.dump() hands over the shaders, the fixed numbers and
   per-muscle data, and everything the page uploads to the GPU for the current build and pose, so the app's port can be checked
   against this page number by number. Big arrays come as base64 of their bytes. */
const b64=a=>{const u=new Uint8Array(a.buffer,a.byteOffset,a.byteLength);let s='';for(let i=0;i<u.length;i+=32768)s+=String.fromCharCode.apply(null,u.subarray(i,i+32768));return btoa(s)};
FSN.dump=(o={})=>{if(!ready)return null;if(o.avatar)applySaved(typeof o.avatar=='string'?JSON.parse(o.avatar):o.avatar);
  if(o.layer)setLayer(o.layer);
  if(o.raw){GLIDE.on=false;BONES.forEach(b=>{b.a={x:0,y:0,z:0};b.bend=0});for(const k in o.angles||{})Object.assign(BONES[BI[k]].a,o.angles[k]); // a pose as it is: no collisions, no effort, no jiggle
    handKg=o.kg||0;gripScale();for(const S of['L','R'])Object.assign(WAY[S],{k:null,d:[0,0,0,0],w:null});solveFK();const uL=o.range?resolveLegs():null,uA=o.range?resolveArms():null;plantToes();solveFibers();EFF.fill(0);for(const r of ROWS)r.g=growth(r);if(o.effort)solveEffort(o.effort);if(uA)uA();if(uL)uL();ACTV.fill(0);sagO.fill(0);for(const r of ROWS){r.jig=null;r.act=undefined;r.fo=undefined;r.ff=undefined}}
  updateBody();pushRows();const U=skinU(SKIN);updateSkin(SKIN);skinFor='';
  const out={GLH,NU,NV,GW,NR,NB,PW,SW,SM,AOS,FOV,NEAR,FARZ,TONES,HAIRS,S0,E0,W0,H0,K0,A0,HU,HN,HL,HW,GRIP,
    build:JSON.parse(JSON.stringify(build)),opt:{...opt},cam:{...cam},light:{...light},skinU:U,tissue:tissue(),
    bones:BONES.map(b=>({k:b.k,p:b.p,s:b.s,a:b.a})),
    rows:ROWS.map(r=>({id:r.id,k:r.k,sx:r.sx,S:r.S,sheet:r.sheet,ten:r.ten,L:r.d.L||0,nu:r.nu,na:r.na,sg:r.sg,f0:r.f0,
      df:r.df||0,fs:r.fs||0,g:r.g,e:r.e})),
    keys:KEYS,info:INFO};
  if(o.shaders!==false){out.shaders={};for(const k of['pMus','pCore','pDepth','pPick','pMain','pAO','pBlur','pS0','pS1','pS3','pSkin'])out.shaders[k]=eval(k).src}
  if(o.arrays!==false)out.arr={BM:b64(BM),GRID:b64(GRID),DYN:b64(pushRows.a),PA:b64(MUS_PA),DEL:b64(DEL),FAT:b64(FAT),ACD:b64(ACD),SWL:b64(SWL),ACTV:b64(ACTV),EFF:b64(EFF),STR:b64(STR),X:b64(X),XN:b64(XN),
    JP:b64(Float32Array.from(JP.flat())),grip:b64(Float32Array.from([...BONES[BI.gripL].s,...BONES[BI.gripR].s]))};
  return out};
// the fixed part of the simulation, for the app's port of it (assets/avatar/sim.json): skeleton, fibers at rest, muscle rows
FSN.statics=()=>{const A=a=>Array.from(a,v=>Math.round(v*1e9)/1e9);
  return{BONES:BONES.map(b=>({k:b.k,p:b.p,par:b.par,t:b.t||null,sx:b.sx||0,src:b.src||null,swing:b.swing||null,turn:b.turn||0,half:b.half||null,twist:b.twist||null,f:b.f||0,
      dig:b.dig?b.dig.grip:null,i:b.i||0,ax:b.ax||null,toe:!!b.toe,scap:!!b.scap,end:b.end||null,n:b.n||null,eb:b.eb||null})),
    JT:Object.fromEntries(Object.entries(JT).map(([k,v])=>[k,v.d.map(q=>[q[0],q[1],q[2],q[3],q[4]])])),
    TRK:TRK.map(o=>({c:o.c,r:o.r,k:o.k,bc:o.bc,bR:o.bR,b:o.b})),
    DG:DG.map(g=>({k:g.k,pts:g.pts,r:g.r})),
    NN,RP:A(RP),RN:A(RN),RB:A(RB),RR:A(RR),WI:Array.from(WI),WW:A(WW),KS:A(KS),
    FIB:FIB.map(f=>({r:f.r.i,v:f.v,n0:f.n0,ch:A(f.ch),cs:A(f.cs),bA:f.bA,bB:f.bB,ob:f.ob.map(o=>o.R?{b:o.b,sx:o.sx,p:o.p,q:o.q,R:o.R,cl:A(o.cl)}:{b:o.b,sx:o.sx,c:o.c,r:o.r,cl:A(o.cl)})})),
    ROWS:ROWS.map(r=>({id:r.id,k:r.k,sx:r.sx,S:r.S,sheet:r.sheet,nf:r.F.length,f0:r.f0,W:r.W,H:r.H,wm:r.wm,L0:r.L0,ten:r.ten,type:r.type,
      ta:r.d.ta===undefined?0:r.d.ta,tb:r.d.tb===undefined?0:r.d.tb,sl:r.d.sl||0,L:r.d.L||1,grp:INFO[r.id][1],F0:r.F0})),
    FLEX,RNG,FIST,FEMB,FEMM,REG,FRAME,HANDP,HW,HU,HL,HN,JTD:Object.fromEntries(Object.entries(JT).map(([k,v])=>[k,v.drag])),REGN,VIEWS,GROUPS,KEYS,INFO,BEST,POSES,BODIES,build:JSON.parse(JSON.stringify(build))}};
