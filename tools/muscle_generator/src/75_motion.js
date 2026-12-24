/* ---------- movements from the app ----------
   The app plans each exercise on its own (the same skeleton, joint by joint) and sends, frame by frame: the joint angles, where the
   pelvis is in the room (lying on a bench, hanging from a bar, kneeling...), the equipment, what the body rests on, the weights and
   the muscles the exercise works. Here the figure takes those angles and is placed the same way, then everything else is its own:
   fibers, flexing, gravity, collisions, fat and skin. Its proportions can differ from the app's average body, so it is moved to touch
   what it rests on (the floor, the bench, the bar) and the equipment in its hands follows its hands.
   FSN.set({motion}) with
     key, fps, frames, bones: joint bone names, A: angles per frame and bone (x, y, z degrees), P: pelvis per frame (3 rows of 4),
     grip: [left, right] 0..1, support, anchor: {y: 'sole' | kinds, xz | xyz: point}, ref: per frame [x, y, z],
     pts: {point: per frame [x, y, z]} where the app's body had those points, pieces: [{s: 0 cylinder | 1 box, c: ARGB, a: attached to}],
     R: per frame and piece 3 rows of 4, hold: {L, R} kg drawn in each hand, loads: [{at, kg, pulley | dir}], work: {id: per frame 0..1},
     view: [x, y, z, radius, yaw], frame: move the camera to it, clock: {t, run}, speed,
     touch, clear, rest: what the planning body touched and rested on (see 76_fit.js) */
let MOT=null;
// points of the body (as in the app): bone, rest position, radius, kind (1 trunk, 2 seat, 4 foot, 8 limb)
const PT=[['pelvis',[0,.93,-.03],.12,1],['l3',[0,1.12,-.03],.12,1],['t2',[0,1.28,-.03],.13,1],['t3',[0,1.38,-.04],.12,1],['neck',[0,1.63,.02],.11,1]];
for(const S of['L','R']){const x=S=='L'?1:-1;PT.push(['pelvis',[.09*x,.80,-.03],.075,2],['girdle'+S,[.17*x,1.42,-.03],.07,1],['hip'+S,[.10*x,.68,0],.085,10],['hip'+S,[.105*x,.49,.01],.06,8],['knee'+S,[.11*x,.28,0],.055,8],
  ['knee'+S,[.117*x,.075,-.01],.075,4],['ankle'+S,[.13*x,.02,.15],.02,4],['ankle'+S,[.117*x,.03,-.06],.03,4],['shoulder'+S,[.22*x,1.27,-.02],.05,8],['shoulder'+S,[.255*x,1.13,-.03],.045,8],['elbow'+S,[.285*x,1.0,-.015],.04,8],['elbow'+S,[.315*x,.88,0],.035,8],['wrist'+S,[.34*x,.74,0],.03,8])}
for(const p of PT)p[0]=BI[p[0]];
const SHIN=PT.filter(p=>/^(knee|ankle)/.test(BONES[p[0]].k));
// how much rounder the figure is than the app's average body, for the radii above
const roundK=()=>build.fr.height/180*(1+.18*(build.mass-50)/50)+fatMax()*4;
const ptW=p=>ptB(p[0],p[1]);
function lowestOf(kinds,list=PT){let y=1e9;const k=roundK();for(const p of list)if(p[3]&kinds)y=Math.min(y,ptW(p)[1]-p[2]*k);return y}
const soleY=()=>{let y=1e9;for(const S of['L','R'])for(const q of SOLE)y=Math.min(y,ptB(BI[(q[3]?'toes':'ankle')+S],[S=='L'?q[0]:-q[0],q[1],q[2]])[1]);return y};
// named points the app and the figure share: the hands where they hold, the balls of the feet, the shins, the front of the hips, the upper back
const ANCH={gripL:()=>JP[BI.gripL],gripR:()=>JP[BI.gripR],grips:()=>mix3(JP[BI.gripL],JP[BI.gripR],.5),feet:()=>mix3(ptB(BI.ankleL,[.125,.025,.09]),ptB(BI.ankleR,[-.125,.025,.09]),.5),
  shinL:()=>ptB(BI.kneeL,[.117,.14,-.01]),shinR:()=>ptB(BI.kneeR,[-.117,.14,-.01]),shins:()=>mix3(ptB(BI.kneeL,[.117,.14,-.01]),ptB(BI.kneeR,[-.117,.14,-.01]),.5),
  hips:()=>ptB(BI.pelvis,[0,.86,.15]),footL:()=>ptB(BI.ankleL,[.125,.025,.09]),footR:()=>ptB(BI.ankleR,[-.125,.025,.09]),back:()=>ptB(BI.t3,[0,1.46,-.12]),ankles:()=>mix3(JP[BI.ankleL],JP[BI.ankleR],.5),knees:()=>mix3(JP[BI.kneeL],JP[BI.kneeR],.5)};
const ANCH_BONE={gripL:'gripL',gripR:'gripR',feet:'ankleL',shinL:'kneeL',shinR:'kneeR',hips:'pelvis',back:'t3'};
// a value of the current frame: [frame a, frame b, how far between]
const lerpF=(arr,n,o=0)=>{const m=MOT,a=arr,i0=m.f0*n+o,i1=m.f1*n+o;return a[i0]+(a[i1]-a[i0])*m.u};
const lerp3=(arr,o=0)=>[lerpF(arr,3,o),lerpF(arr,3,o+1),lerpF(arr,3,o+2)];

// where the figure has to move so that it rests on the same thing as the app's body: called by solveFK
function anchorShift(){const m=MOT;if(!m||!m.anchor||!m.ref)return[0,0,0];const a=m.anchor,ref=lerp3(m.ref),d=[0,0,0];
  const at=a.xyz||a.xz;if(at&&ANCH[at]){const p=ANCH[at]();d[0]=ref[0]-p[0];d[2]=ref[2]-p[2];if(a.xyz)d[1]=ref[1]-p[1]}
  if(a.y=='sole')d[1]=-soleY();else if(a.y=='shin')d[1]=ref[1]-lowestOf(15,SHIN);else if(a.y)d[1]=ref[1]-lowestOf(a.y);d[1]+=FIT.lift;return d}

// what the weights in the hands (and on the back, hips, feet or shins) pull with, in newtons, and where
function loadsNow(){const list=[];let down=0;
  if(!MOT){if(handKg)for(const S of['L','R']){list.push({b:BI['wrist'+S],p:ptB(BI['wrist'+S],S=='L'?HAND:mx(HAND)),f:[0,-handKg*GR,0]});down+=handKg*GR}return{list,down}}
  for(const L of MOT.loads||[]){const split={grips:['gripL','gripR'],feet:['feetL','feetR'],shins:['shinL','shinR']}[L.at]||[L.at];
    for(const k of split){const p=k=='feetL'?ptB(BI.ankleL,[.125,.025,.09]):k=='feetR'?ptB(BI.ankleR,[-.125,.025,.09]):ANCH[k]?ANCH[k]():null;if(!p)continue;
      const b=BI[k=='feetL'?'ankleL':k=='feetR'?'ankleR':ANCH_BONE[k]||'pelvis'],kg=L.kg/split.length;let dir=L.pulley?sub(L.pulley,p):L.dir?sc(L.dir,-1):[0,-1,0];const l=len(dir)||1;dir=sc(dir,kg*GR/l);list.push({b,p,f:dir});down-=Math.min(0,dir[1])}}
  return{list,down}}
// what holds the body up besides the feet on the floor: the bar in the hands, a bench, a seat, the knees, the floor; feet: their share
function contactsNow(tot){const s=MOT&&MOT.support;if(!s||s=='feet')return{feet:1,list:[]};
  if(s=='hang'||s=='dip')return{feet:0,list:['L','R'].map(S=>({b:BI['wrist'+S],p:JP[BI['grip'+S]],f:tot/2}))};
  const kinds={knees:4|8,floor:15,bench:3,seat:2,upper_back:1}[s]||15,list0=s=='knees'?SHIN:PT,k=roundK(),lo=lowestOf(kinds,list0),on=list0.filter(p=>p[3]&kinds&&ptW(p)[1]-p[2]*k<lo+.04);
  const feet=s=='seat'?.25:s=='upper_back'?.5:s=='bench'&&soleY()<.03?.4:0,f=tot*(1-feet)/Math.max(1,on.length);
  return{feet,list:on.map(p=>({b:p[0],p:sub(ptW(p),[0,p[2]*k,0]),f}))}}

/* the equipment: boxes and cylinders, drawn with everything else (shadows, light) */
const PROP={on:false,n:0,nLow:0,nv:0};
const unitCyl=(()=>{const v=[],n=18;for(let i=0;i<n;i++){const a0=2*Math.PI*i/n,a1=2*Math.PI*(i+1)/n,x0=Math.sin(a0),z0=Math.cos(a0),x1=Math.sin(a1),z1=Math.cos(a1);
  v.push([x0,-.5,z0,x0,0,z0],[x1,-.5,z1,x1,0,z1],[x1,.5,z1,x1,0,z1],[x0,-.5,z0,x0,0,z0],[x1,.5,z1,x1,0,z1],[x0,.5,z0,x0,0,z0],[0,.5,0,0,1,0],[x0,.5,z0,0,1,0],[x1,.5,z1,0,1,0],[0,-.5,0,0,-1,0],[x1,-.5,z1,0,-1,0],[x0,-.5,z0,0,-1,0])}return v})();
const unitBox=(()=>{const v=[];for(const f of[[1,0,0,0,1,0,0,0,1],[-1,0,0,0,0,1,0,1,0],[0,1,0,0,0,1,1,0,0],[0,-1,0,1,0,0,0,0,1],[0,0,1,1,0,0,0,1,0],[0,0,-1,0,1,0,1,0,0]]){const c=(a,b)=>[0,1,2].map(i=>f[i]*.5+f[3+i]*a+f[6+i]*b),q=[c(-.5,-.5),c(.5,-.5),c(.5,.5),c(-.5,.5)];for(const k of[0,1,2,0,2,3])v.push([...q[k],f[0],f[1],f[2]])}return v})();
function buildProps(m){PROP.on=false;const ps=m.pieces||[];if(!ps.length)return;const V=[],C=[];PROP.base=[];
  for(const p of ps){const mesh=p.s==1?unitBox:unitCyl,o=V.length,c=[(p.c>>16)&255,(p.c>>8)&255,p.c&255].map(v=>Math.pow(v/255,2.2));PROP.base.push([o,mesh]);for(const q of mesh){V.push(q);C.push(c[0],c[1],c[2],0)}}
  const nv=V.length;if(!PROP.out){PROP.out=gl.createBuffer();PROP.row=gl.createBuffer();PROP.col=gl.createBuffer();PROP.ib=gl.createBuffer();PROP.va=new Map();
    for(const p of[pMain,pDepth,pPick]){const v=gl.createVertexArray();gl.bindVertexArray(v);for(let k=0;k<3;k++)attr(p,'a'+k,PROP.out,4,48,k*16);attr(p,'aRow',PROP.row,1);attr(p,'aC',PROP.col,4);gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,PROP.ib);PROP.va.set(p,v)}gl.bindVertexArray(null)}
  PROP.data=new Float32Array(nv*12);PROP.nv=nv;PROP.n=PROP.nLow=nv;gl.bindBuffer(gl.ARRAY_BUFFER,PROP.out);gl.bufferData(gl.ARRAY_BUFFER,PROP.data,gl.DYNAMIC_DRAW);
  gl.bindBuffer(gl.ARRAY_BUFFER,PROP.row);gl.bufferData(gl.ARRAY_BUFFER,new Float32Array(nv).fill(-1),gl.STATIC_DRAW);gl.bindBuffer(gl.ARRAY_BUFFER,PROP.col);gl.bufferData(gl.ARRAY_BUFFER,new Float32Array(C),gl.STATIC_DRAW);
  gl.bindVertexArray(null);gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,PROP.ib);gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,Uint32Array.from({length:nv},(_,i)=>i),gl.STATIC_DRAW);PROP.on=true}
// every frame: each piece where the app put it, moved with the part of the figure it is attached to; a cable is stretched to the hand
function propUpdate(){if(!PROP.on||!MOT)return;const m=MOT,np=m.pieces.length,D=PROP.data,delta={};
  const shift=k=>{if(delta[k])return delta[k];const o=m.pts&&m.pts[k],f=ANCH[k];return delta[k]=o&&f?sub(f(),lerp3(o)):[0,0,0]};
  for(let i=0;i<np;i++){const p=m.pieces[i],r=[];for(let k=0;k<12;k++)r.push(lerpF(m.R,np*12,i*12+k));const a=p.a||'';
    if(a.startsWith('~')){const d=shift(a.slice(1)),ay=[r[1],r[5],r[9]],c=[r[3],r[7],r[11]],A=sub(c,sc(ay,.5)),B=add(add(c,sc(ay,.5)),d),n=sub(B,A),l=len(n)||1e-4,u=sc(n,1/l),rad=Math.hypot(r[0],r[4],r[8]),
        w=Math.abs(u[1])<.9?nrm(cross(u,[0,1,0])):nrm(cross(u,[1,0,0])),v=cross(w,u),C=sc(add(A,B),.5);r.splice(0,12,w[0]*rad,n[0],v[0]*rad,C[0],w[1]*rad,n[1],v[1]*rad,C[1],w[2]*rad,n[2],v[2]*rad,C[2])}
    else if(a){const d=shift(a);r[3]+=d[0];r[7]+=d[1];r[11]+=d[2]}else if(FIT.off[i]){const d=FIT.off[i];r[3]+=d[0];r[7]+=d[1];r[11]+=d[2]}
    const c0=[r[0],r[4],r[8]],c1=[r[1],r[5],r[9]],c2=[r[2],r[6],r[10]],q0=dot(c0,c0)||1,q1=dot(c1,c1)||1,q2=dot(c2,c2)||1,[o,mesh]=PROP.base[i];
    for(let j=0;j<mesh.length;j++){const v=mesh[j],x=(o+j)*12,P=[r[0]*v[0]+r[1]*v[1]+r[2]*v[2]+r[3],r[4]*v[0]+r[5]*v[1]+r[6]*v[2]+r[7],r[8]*v[0]+r[9]*v[1]+r[10]*v[2]+r[11]],
        N=nrm(add(add(sc(c0,v[3]/q0),sc(c1,v[4]/q1)),sc(c2,v[5]/q2))),T=nrm(cross(N,Math.abs(N[1])<.9?[0,1,0]:[1,0,0]));
      D[x]=P[0];D[x+1]=P[1];D[x+2]=P[2];D[x+3]=-1;D[x+4]=N[0];D[x+5]=N[1];D[x+6]=N[2];D[x+7]=0;D[x+8]=T[0];D[x+9]=T[1];D[x+10]=T[2];D[x+11]=0}}
  gl.bindBuffer(gl.ARRAY_BUFFER,PROP.out);gl.bufferSubData(gl.ARRAY_BUFFER,0,D)}

// the camera takes in the whole movement from its best side (only when the view really changed)
let framed=null;
function frameView(v,snap){const L=framed,moved=!L||Math.abs(L[0]-v[0])+Math.abs(L[1]-v[1])+Math.abs(L[2]-v[2])>.15||v[3]/L[3]<.83||v[3]/L[3]>1.2,turned=!L||Math.abs(L[4]-v[4])>.01;if(!moved&&!turned&&!snap)return;framed=v;userCam=false;
  const aspect=cv.clientWidth/(cv.clientHeight||1),half=Math.min(FOV/2,Math.atan(Math.tan(FOV/2)*aspect)),H=build.fr.height/180;
  if(moved||snap)Object.assign(goal,{tx:v[0],ty:v[1]*Math.min(1.1,Math.max(.9,H)),tz:v[2],dist:clamp(v[3]*H*.95/Math.sin(half),.8,7),el:.12});if(turned||snap)goal.az=nearAz(v[4]);if(snap)Object.assign(cam,goal);dirty=true}

function setMotion(m){if(!m)return motionOff();if(typeof m=='string')m=JSON.parse(m);if(!ready){FSN.pend=m;return}
  if(MOT&&MOT.key===m.key){if(m.clock)setClock(m.clock);return}
  const first=!MOT;stopAnim();MOT=m;m.t0=performance.now();m.f0=m.f1=0;m.u=0;m.bi=m.bones.map(k=>BI[k]);m.speed=m.speed||1;if(m.clock)setClock(m.clock);
  HANDS.side={L:(m.hold&&m.hold.L)||0,R:(m.hold&&m.hold.R)||0};gripScale();brace={};braceBy=1;ROOT.on=true;
  m.rest=(m.rest||[]).map(Number);buildProps(m);fitPieces();if(m.frame!==false&&m.view)frameView(m.view,!!m.snap);motionPose(performance.now());settle=first;poseChanged();live=true}
function setClock(c){if(MOT)MOT.clock={t:c.t||0,run:!!c.run,at:performance.now()}}
function motionOff(){if(!MOT)return;MOT=null;FIT.off={};FIT.lift=0;framed=null;ROOT.on=false;HANDS.side=null;gripScale();brace={};braceBy=0;PROP.on=false;BONES.forEach(b=>{b.a={x:0,y:0,z:0}});settle=true;poseChanged();live=true;dirty=shDirty=true}
// the pose of this moment
function motionPose(now,at){const m=MOT,F=m.frames,t=m.clock?m.clock.t+(m.clock.run?(now-m.clock.at)/1000:0):(now-m.t0)/1000*m.speed,pos=at!==undefined?at*m.fps%F:F>1?((t*m.fps)%F+F)%F:0;
  m.f0=Math.floor(pos)%F;m.f1=(m.f0+1)%F;m.u=pos-Math.floor(pos);const nj=m.bones.length;
  for(let j=0;j<nj;j++){const b=BONES[m.bi[j]];if(!b)continue;const a={x:lerpF(m.A,nj*3,j*3),y:lerpF(m.A,nj*3,j*3+1),z:lerpF(m.A,nj*3,j*3+2)};if(b.t=='wrist')a.g=100*(m.grip?m.grip[b.sx>0?0:1]:0);b.a=a}
  const r=[];for(let k=0;k<12;k++)r.push(lerpF(m.P,12,k));let x=[r[0],r[4],r[8]],y=[r[1],r[5],r[9]];x=nrm(x);y=nrm(sub(y,sc(x,dot(x,y))));const z=cross(x,y);
  ROOT.R.set([x[0],y[0],z[0],x[1],y[1],z[1],x[2],y[2],z[2]]);ROOT.J=[r[1]*.93+r[3],r[5]*.93+r[7],r[9]*.93+r[11]];
  brace={};for(const id in m.work||{})brace[id]=lerpF(m.work[id],1);fitPose();return F>1}
function motionStep(now){if(MOT.frames<=1&&MOT.still)return false;const moving=motionPose(now);MOT.still=true;poseChanged();return moving}
