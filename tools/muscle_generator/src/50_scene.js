/* ---------- scene ---------- */
const cam={az:.5,el:.05,dist:3.75,tx:0,ty:.93,tz:0},goal={...cam},light={az:-38,el:40};
const opt={fib:true,sh:true,iso:false,pose:false,mir:true,eff:false,tense:0,layer:'muscle',tone:.3,line:false,half:false,hair:false,breast:true,hairC:.28}; // layer: muscle, fat or skin
const sel=new Set(),hidden=new Set();let hover=null,dirty=true,shDirty=true,simDirty=true,ready=false;
const VIEWS={front:[0,.05],back:[Math.PI,.05],left:[Math.PI/2,.05],right:[-Math.PI/2,.05],q:[.6,.1]};
const TRUNKB=new Set(SPN.map(q=>q[0]));
// skin weights and colour of a point on the bone body
function coreInfo(p,o,i,LL){let m=1e9;const near=[];for(const q of LL){if(q.neg)continue;const c=q.bc,lb=Math.hypot(p[0]-c[0],p[1]-c[1],p[2]-c[2])-q.bR;if(lb>.05)continue;const d=dPrim(q,p[0],p[1],p[2]);if(d<m)m=d;near.push(q,d)}
  const w=new Map(),col=[0,0,0];let t=0,tc=0,soft=0;for(let k=0;k<near.length;k+=2){const q=near[k],d=near[k+1]-m;if(d>.05)continue;const v=Math.exp(-d/.0055),b=q.bone;w.set(b,(w.get(b)||0)+v);t+=v;const c=Math.exp(-d/.0016),T=TAGC[q.tag];for(let a=0;a<3;a++)col[a]+=T[a]*c;tc+=c;if(q.tag==0)soft+=c}
  let tor=0;for(const[b,v]of w)if(TRUNKB.has(b)){tor+=v;w.delete(b)}
  if(tor>0){const y=p[1];let k=0;while(k<SPN.length-2&&y>SPN[k+1][1])k++;const u=sst(SPN[k][1],SPN[k+1][1],y);w.set(SPN[k][0],tor*(1-u));w.set(SPN[k+1][0],tor*u)}
  const L=[...w].sort((a,b)=>b[1]-a[1]).slice(0,4),s=L.reduce((a,b)=>a+b[1],0)||1;L.forEach(([b,v],k)=>{o.J[i*4+k]=b;o.W[i*4+k]=v/s});
  for(let a=0;a<3;a++)o.C[i*4+a]=col[a]/(tc||1);o.C[i*4+3]=soft/(tc||1)}
async function coreData(){
  const V=[],I=[],X=[],rg=[0,0,0],PS=[PR.filter(o=>!o.sx),prOf(1),prOf(2)];const near=(lo,hi,sx)=>PS[sx].filter(q=>{const c=q.bc,d=k=>Math.max(lo[k]-c[k],0,c[k]-hi[k]);return Math.hypot(d(0),d(1),d(2))<q.bR+.05});
  const handA=(x,y,z)=>dot(sub([Math.abs(x),y,z],HW),HU);
  const hc=(x,y,z)=>1.555-y+Math.max(0,-z)*.5-Math.max(0,z)*.2,fw=(x,y,z)=>Math.max(Math.abs(x)-.054,1.588-y,y-1.699,.046-z); // fw: the window of her face that gets a finer mesh
  for(const[sx,t,lo,hi,h,cut]of[[1,'shaping the head',[-.10,1.52,-.13],[.10,1.81,.135],.0031,hc],[0,'shaping the bones',[-.40,.05,-.18],[.40,1.62,.16],.0058,(x,y,z)=>Math.max(Math.abs(x)>.25&&y<.95?handA(x,y,z)-.012:-1,Math.abs(x)<.25&&y<.2?.062-y:-1,y>1.5?y-1.60:-1)],
    [0,'shaping the hands',[.25,.60,-.06],[.44,.90,.10],.0024,(x,y,z)=>-handA(x,y,z)-.006],[0,'shaping the hands',[-.44,.60,-.06],[-.25,.90,.10],.0024,(x,y,z)=>-handA(x,y,z)-.006],
    [0,'shaping the feet',[.06,-.012,-.09],[.20,.09,.225],.0027,(x,y,z)=>y-.075],[0,'shaping the feet',[-.20,-.012,-.09],[-.06,.09,.225],.0027,(x,y,z)=>y-.075],
    [2,'shaping the face',[-.10,1.52,-.13],[.10,1.81,.135],.0036,(x,y,z)=>Math.max(hc(x,y,z),-fw(x,y,z)-.011)],[2,'shaping the face',[-.058,1.584,.042],[.058,1.703,.125],.0015,fw]]){
    prog(t);await tick();const r=meshSDF(near(lo,hi,sx),lo,hi,h,cut),b=V.length/3;for(const v of r.V)V.push(v);for(let i=0;i<r.V.length/3;i++)X.push(sx);rg[sx?sx==1?0:2:1]+=r.I.length;for(const k of r.I)I.push(k+b)}
  prog('attaching everything');await tick();
  const cells=new Map(),n=V.length/3,o={J:new Float32Array(n*4),W:new Float32Array(n*4),C:new Float32Array(n*4)},P=new Float32Array(V),N=new Float32Array(n*3);
  for(let i=0;i<n;i++){const p=[P[i*3],P[i*3+1],P[i*3+2]],I=p.map(v=>Math.floor(v/.02)),K=(I[0]+99)*1e6+(I[1]+99)*1e3+I[2]+99+X[i]*1e9;let L=cells.get(K);if(!L)cells.set(K,L=PS[X[i]].filter(q=>{const c=q.bc;return Math.hypot((I[0]+.5)*.02-c[0],(I[1]+.5)*.02-c[1],(I[2]+.5)*.02-c[2])<q.bR+.068}));N.set(gradL(L,p[0],p[1],p[2],X[i]==2&&p[2]>.046?.0005:.0012),i*3);coreInfo(p,o,i,L);if(i%30000==0)await tick()}
  return{n,aP:P,aN:N,aJ:o.J,aW:o.W,aC:o.C,I:new Uint32Array(I),rg}}
const corePart=d=>Object.assign(part(pCore,[['aP',d.aP,3],['aN',d.aN,3],['aJ',d.aJ,4],['aW',d.aW,4]],new Float32Array(d.n).fill(-1),d.aC,d.I),{rg:d.rg});
let CORE,MUS,GRP,SKIN,floorVA,skinFor='';
async function buildAll(){
  prog('building the skeleton');await tick();rebase();restWidths();
  // the bones and the skin take a while to shape: a saved copy is loaded when there is one (see 65_cache.js)
  const kept=await loadKept(),core=kept?kept.core:await coreData();CORE=corePart(core);prog('weaving '+KEYS.length+' muscles');await tick();MUS=musclePart();PARTS.push(CORE,MUS);GRP=gripPart();
  const skin=kept?kept.skin:await skinData(core);SKIN=skinPart(skin);if(!kept)keptBuilt(core,skin);
  {const a=new Float32Array([-2,0,-2,1, 2,0,-2,1, 2,0,2,1, -2,0,2,1]),b=vbo(a),n=vbo(new Float32Array([0,1,0,0,0,1,0,0,0,1,0,0,0,1,0,0])),ib=gl.createBuffer();floorVA=gl.createVertexArray();gl.bindVertexArray(floorVA);attr(pMain,'a0',b,4);attr(pMain,'a1',n,4);attr(pMain,'a2',n,4);
    const r=gl.getAttribLocation(pMain.p,'aRow');if(r>=0){gl.disableVertexAttribArray(r);gl.vertexAttrib1f(r,-1)}gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,ib);gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,new Uint32Array([0,2,1,0,3,2]),gl.STATIC_DRAW);gl.bindVertexArray(null)}
  $('#load').style.display='none';ready=true;dirty=shDirty=simDirty=true}

/* ---------- drawing ---------- */
const SM=2048;const depthTex=(w,h)=>{const t=gl.createTexture();gl.activeTexture(gl.TEXTURE7);gl.bindTexture(gl.TEXTURE_2D,t);gl.texImage2D(gl.TEXTURE_2D,0,gl.DEPTH_COMPONENT24,w,h,0,gl.DEPTH_COMPONENT,gl.UNSIGNED_INT,null);texP(gl.NEAREST);return t};
function texP(f){for(const[k,v]of[[gl.TEXTURE_MIN_FILTER,f],[gl.TEXTURE_MAG_FILTER,f],[gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE],[gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE]])gl.texParameteri(gl.TEXTURE_2D,k,v)}
const depthFB=t=>{const f=gl.createFramebuffer();gl.bindFramebuffer(gl.FRAMEBUFFER,f);gl.framebufferTexture2D(gl.FRAMEBUFFER,gl.DEPTH_ATTACHMENT,gl.TEXTURE_2D,t,0);gl.drawBuffers([gl.NONE]);gl.readBuffer(gl.NONE);gl.bindFramebuffer(gl.FRAMEBUFFER,null);return f};
const shT=depthTex(SM,SM),shF=depthFB(shT);let SC=null;
function screenBuffers(){const w=cv.width,h=cv.height,aw=Math.ceil(w/AOS),ah=Math.ceil(h/AOS);if(SC&&SC.w==w&&SC.h==h&&SC.aw==aw)return;if(SC){gl.deleteTexture(SC.z);gl.deleteFramebuffer(SC.zf);for(const q of SC.a){gl.deleteTexture(q.t);gl.deleteFramebuffer(q.f)}}
  const col=()=>{const t=gl.createTexture();gl.activeTexture(gl.TEXTURE7);gl.bindTexture(gl.TEXTURE_2D,t);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA8,aw,ah,0,gl.RGBA,gl.UNSIGNED_BYTE,null);texP(gl.LINEAR);const f=gl.createFramebuffer();gl.bindFramebuffer(gl.FRAMEBUFFER,f);gl.framebufferTexture2D(gl.FRAMEBUFFER,gl.COLOR_ATTACHMENT0,gl.TEXTURE_2D,t,0);return{t,f}};
  const z=depthTex(aw,ah);SC={w,h,aw,ah,z,zf:depthFB(z),a:[col(),col()]};gl.bindFramebuffer(gl.FRAMEBUFFER,null)}
const TONES=[[.46,.285,.215],[.36,.20,.135],[.235,.118,.070],[.125,.058,.034],[.052,.025,.017]];
const HAIRS=[[.006,.005,.005],[.020,.010,.006],[.050,.022,.011],[.125,.045,.018],[.30,.075,.022],[.36,.20,.085],[.56,.41,.23],[.42,.41,.40]];
const ramp=(T,t)=>{const x=clamp(t,0,1)*(T.length-1),i=Math.min(Math.floor(x),T.length-2);return mix3(T[i],T[i+1],x-i)},tone=t=>ramp(TONES,t);
// the breast's own tissue, lying on the chest muscle
const tissue=()=>opt.breast&&build.fem>.5&&!opt.line&&(opt.layer=='muscle'||opt.half);
function drawSkin(VP,LVP,kind,veil,tis){const u=pSkin.u;gl.useProgram(pSkin.p);bind(5,shT);bind(6,SC.a[0].t);gl.uniformMatrix4fv(u.uVP,false,VP);gl.uniformMatrix4fv(u.uLVP,false,LVP);gl.uniform1i(u.uSh,5);gl.uniform1i(u.uAO,6);gl.uniform1i(u.uMode,{line:0,skin:1,fat:2}[kind]);gl.uniform2f(u.uRes,cv.width,cv.height);gl.uniform3fv(u.uCam,eye());gl.uniform3fv(u.uL,lightDir());gl.uniform3fv(u.uTone,tone(opt.tone));gl.uniform3fv(u.uHair,ramp(HAIRS,opt.hairC));gl.uniform1f(u.uShOn,opt.sh?1:0);gl.uniform1f(u.uA,veil?.4:1);gl.uniform1f(u.uCut,tis?(opt.half?0:-9):opt.half?0:9);gl.uniform1i(u.uTis,tis?1:0);
  const solid=tis||kind=='skin'&&!veil;if(!solid){ // see-through: settle first which part is in front
    gl.colorMask(false,false,false,false);drawPart(SKIN,pSkin);gl.colorMask(true,true,true,true);gl.depthFunc(gl.LEQUAL)}
  gl.enable(gl.BLEND);gl.blendFunc(gl.ONE,gl.ONE_MINUS_SRC_ALPHA);drawPart(SKIN,pSkin);gl.disable(gl.BLEND);gl.depthFunc(gl.LESS);gl.bindVertexArray(null)}
let AOS=1.5,eco=false,shSkip=0; // eco: shadows refresh every third frame while a slow device is moving
const bind=(u,t)=>{gl.activeTexture(gl.TEXTURE0+u);gl.bindTexture(gl.TEXTURE_2D,t)};
function lightDir(){const a=light.az*RAD+cam.az,e=light.el*RAD;return[Math.sin(a)*Math.cos(e),Math.sin(e),Math.cos(a)*Math.cos(e)]}
function lightVP(){const L=lightDir(),H=build.fr.height/180,c=[0,.95*H,0],r=1.28*H;return mul4(ortho(-r,r,-r,r,.5,6.5),look(add(c,sc(L,3.2)),c,Math.abs(L[1])>.95?[0,0,1]:[0,1,0]))}
const eye=()=>[cam.tx+cam.dist*Math.sin(cam.az)*Math.cos(cam.el),cam.ty+cam.dist*Math.sin(cam.el),cam.tz+cam.dist*Math.cos(cam.az)*Math.cos(cam.el)];
const FOV=30*RAD,NEAR=.1,FARZ=14,viewProj=()=>mul4(persp(FOV,cv.width/cv.height,NEAR,FARZ),look(eye(),[cam.tx,cam.ty,cam.tz],[0,1,0]));
// meshes with two heads hold his first, then what is shared, then hers and her hair
const hairOn=()=>false; // the app's avatars have no hair (the mesh is still built, never drawn)
const drawPart=(o,p)=>{gl.bindVertexArray(o.va.get(p));let a=0,c=p==pDepth?o.nLow:o.n;if(o.rg){const[m,k,f,h]=o.rg;if(build.fem>.5){a=m;c=k+f+(h&&hairOn()?h:0)}else c=m+k}gl.drawElements(gl.TRIANGLES,c,gl.UNSIGNED_INT,a*4)};
// a selected muscle shows through the skin, until it is flexed: then the skin closes, to show what the flex does to it
const seeIn=()=>sel.size>0&&!ROWS.some(r=>sel.has(r.id)&&HOLD[r.i]>0);
function pushRows(){for(const r of ROWS){const o=r.i*4*2;DYN[o]=ACTV[r.i];DYN[o+1]=STR[r.i];DYN[o+2]=hidden.has(r.id)||embHidden(r)||r.sx<0&&opt.half&&opt.layer!='muscle'&&!seeIn()?9:sel.has(r.id)?2:hover==r.id?1:0;DYN[o+3]=r.k%23}
  // two texels per row: pack as [row][texel]
  const a=pushRows.a||(pushRows.a=new Float32Array(NR*8));for(let i=0;i<NR;i++)for(let k=0;k<4;k++){a[i*8+k]=DYN[i*8+k];a[i*8+4+k]=0}embTint(a);fillTex(tD,a)}
function updateBody(){skinFor='';buildGrid();fillTex(tB,BM);fillTex(tG,GRID);for(const o of PARTS)runTF(o);if(kgAny())runTF(GRP);propUpdate()}
function draw(){
  screenBuffers();const VP=viewProj(),LVP=lightVP(),w=cv.width,h=cv.height;pushRows();gl.enable(gl.DEPTH_TEST);gl.disable(gl.BLEND);gl.disable(gl.CULL_FACE);gl.depthMask(true);
  const lay=opt.layer,cover=lay!='muscle',veil=cover&&seeIn(),mus=lay!='skin'||veil||opt.half,shell=cover||opt.line,tis=tissue()&&!veil&&!opt.eff,key=lay+(tis?'t':'')+(opt.line?'l':'');
  if((shell||tis)&&skinFor!=key){updateSkin(SKIN);skinFor=key;shDirty=true}
  const dp=(vp,no)=>{gl.useProgram(pDepth.p);gl.uniformMatrix4fv(pDepth.u.uVP,false,vp);gl.uniform1i(pDepth.u.uDyn,4);gl.uniform1f(pDepth.u.uHf,cover&&opt.half&&!veil&&vp==VP?1:0);if(no){gl.vertexAttrib1f(gl.getAttribLocation(pDepth.p,'aRow'),-1);drawPart(SKIN,pDepth)}else for(const o of PARTS)drawPart(o,pDepth);if(kgAny())drawPart(GRP,pDepth);if(PROP.on)drawPart(PROP,pDepth)};
  if(shDirty&&opt.sh&&(!eco||++shSkip%3==0)){gl.bindFramebuffer(gl.FRAMEBUFFER,shF);gl.viewport(0,0,SM,SM);gl.clear(gl.DEPTH_BUFFER_BIT);dp(LVP,cover&&!opt.half);shDirty=false}
  gl.disable(gl.DEPTH_TEST);gl.bindVertexArray(null);const t=Math.tan(FOV/2),pj=[t*w/h,t,-(FARZ+NEAR)/(FARZ-NEAR),-2*FARZ*NEAR/(FARZ-NEAR)];
  gl.enable(gl.DEPTH_TEST);
  gl.bindFramebuffer(gl.FRAMEBUFFER,SC.zf);gl.viewport(0,0,SC.aw,SC.ah);gl.clear(gl.DEPTH_BUFFER_BIT);dp(VP,cover&&!veil&&!opt.half);
  gl.viewport(0,0,SC.aw,SC.ah);gl.disable(gl.DEPTH_TEST);gl.bindVertexArray(null);
  gl.bindFramebuffer(gl.FRAMEBUFFER,SC.a[0].f);gl.useProgram(pAO.p);bind(5,SC.z);gl.uniform1i(pAO.u.uZ,5);gl.uniform2f(pAO.u.uPx,1/SC.aw,1/SC.ah);gl.uniform4fv(pAO.u.uPj,pj);gl.drawArrays(gl.TRIANGLES,0,3);
  gl.useProgram(pBlur.p);gl.uniform1i(pBlur.u.uZ,5);gl.uniform1i(pBlur.u.uA,6);gl.uniform4fv(pBlur.u.uPj,pj);for(let k=0;k<2;k++){gl.bindFramebuffer(gl.FRAMEBUFFER,SC.a[1-k].f);bind(6,SC.a[k].t);gl.uniform2f(pBlur.u.uD,k?0:1/SC.aw,k?1/SC.ah:0);gl.drawArrays(gl.TRIANGLES,0,3)}
  gl.bindFramebuffer(gl.FRAMEBUFFER,null);gl.viewport(0,0,w,h);gl.clearColor(0,0,0,0);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);gl.enable(gl.DEPTH_TEST);
  const u=pMain.u;gl.useProgram(pMain.p);gl.uniformMatrix4fv(u.uVP,false,VP);gl.uniformMatrix4fv(u.uLVP,false,LVP);gl.uniform1i(u.uDyn,4);gl.uniform1i(u.uPar,3);bind(5,shT);gl.uniform1i(u.uSh,5);bind(6,SC.a[0].t);gl.uniform1i(u.uAO,6);
  gl.uniform2f(u.uRes,w,h);gl.uniform3fv(u.uCam,eye());gl.uniform3fv(u.uL,lightDir());gl.uniform3f(u.uSel,.05,.50,.95);gl.uniform1f(u.uFib,opt.fib?1:0);gl.uniform1f(u.uShOn,opt.sh?1:0);gl.uniform1f(u.uEff,opt.eff?1:0);gl.uniform1f(u.uDim,opt.iso&&sel.size?1:0);
  const floor=()=>{gl.useProgram(pMain.p);gl.enable(gl.BLEND);gl.blendFunc(gl.ONE,gl.ONE_MINUS_SRC_ALPHA);gl.depthMask(false);gl.uniform1i(u.uK,2);gl.uniform1f(u.uHf,0);gl.bindVertexArray(floorVA);gl.drawElements(gl.TRIANGLES,6,gl.UNSIGNED_INT,0);gl.depthMask(true);gl.disable(gl.BLEND);gl.bindVertexArray(null)};
  // in the fat view no muscle may show outside the body's outline: open the depth only where the body is, and draw the floor before that
  const inside=lay=='fat'&&!veil&&!opt.half;if(inside){floor();gl.clearDepth(0);gl.clear(gl.DEPTH_BUFFER_BIT);gl.clearDepth(1);gl.colorMask(false,false,false,false);gl.depthRange(1,1);gl.depthFunc(gl.ALWAYS);dp(VP,true);gl.depthFunc(gl.LESS);gl.depthRange(0,1);gl.colorMask(true,true,true,true);gl.useProgram(pMain.p)}
  gl.uniform1f(u.uHf,cover&&opt.half&&!veil?1:0);gl.uniform1i(u.uK,0);if(mus)for(const o of PARTS)drawPart(o,pMain);if(kgAny()){gl.uniform1f(u.uEff,0);drawPart(GRP,pMain)}if(PROP.on){gl.uniform1f(u.uEff,0);gl.uniform1f(u.uHf,0);drawPart(PROP,pMain)}
  if(tis)drawSkin(VP,LVP,'fat',false,true);if(shell)drawSkin(VP,LVP,cover?lay:'line',veil);
  if(!inside)floor()}
let pkF=null,pkS='';
function pick(x,y){const w=cv.width,h=cv.height;if(pkS!=w+'x'+h){pkS=w+'x'+h;pkF=gl.createFramebuffer();gl.bindFramebuffer(gl.FRAMEBUFFER,pkF);for(const[f,a]of[[gl.RGBA8,gl.COLOR_ATTACHMENT0],[gl.DEPTH_COMPONENT24,gl.DEPTH_ATTACHMENT]]){const r=gl.createRenderbuffer();gl.bindRenderbuffer(gl.RENDERBUFFER,r);gl.renderbufferStorage(gl.RENDERBUFFER,f,w,h);gl.framebufferRenderbuffer(gl.FRAMEBUFFER,a,gl.RENDERBUFFER,r)}}
  gl.bindFramebuffer(gl.FRAMEBUFFER,pkF);gl.viewport(0,0,w,h);gl.enable(gl.SCISSOR_TEST);gl.scissor(Math.round(x)-1,Math.round(h-y)-1,3,3);gl.clearColor(0,0,0,0);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);gl.enable(gl.DEPTH_TEST);gl.disable(gl.BLEND);gl.useProgram(pPick.p);gl.uniformMatrix4fv(pPick.u.uVP,false,viewProj());gl.uniform1i(pPick.u.uDyn,4);for(const o of PARTS)drawPart(o,pPick);
  const px=new Uint8Array(4);gl.readPixels(Math.round(x),Math.round(h-y),1,1,gl.RGBA,gl.UNSIGNED_BYTE,px);gl.disable(gl.SCISSOR_TEST);gl.bindVertexArray(null);gl.bindFramebuffer(gl.FRAMEBUFFER,null);const id=px[0]+(px[1]<<8);return id>0&&id<=NR?ROWS[id-1].id:null}
