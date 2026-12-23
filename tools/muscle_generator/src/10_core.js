const $=s=>document.querySelector(s);
const prog=t=>{$('#prog').textContent=t};
const tick=()=>new Promise(r=>setTimeout(r,0));

/* ---------- vector helpers ---------- */
const add=(a,b)=>[a[0]+b[0],a[1]+b[1],a[2]+b[2]],sub=(a,b)=>[a[0]-b[0],a[1]-b[1],a[2]-b[2]],sc=(a,s)=>[a[0]*s,a[1]*s,a[2]*s];
const dot=(a,b)=>a[0]*b[0]+a[1]*b[1]+a[2]*b[2],cross=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];
const len=a=>Math.hypot(a[0],a[1],a[2]),nrm=a=>{const l=len(a)||1;return[a[0]/l,a[1]/l,a[2]/l]};
const mix=(a,b,t)=>a+(b-a)*t,mix3=(a,b,t)=>[a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t,a[2]+(b[2]-a[2])*t];
const clamp=(x,a,b)=>Math.min(b,Math.max(a,x)),RAD=Math.PI/180;
const sst=(a,b,x)=>{const t=clamp((x-a)/(b-a),0,1);return t*t*(3-2*t)};
const mx=p=>[-p[0],p[1],p[2]];

/* ---------- skeleton ----------
   Rest pose: standing, arms slightly out, palms forward. x is the figure's left, y up, z front. Metres. */
const S0=[.19,1.415,-.012],E0=[.255,1.13,-.03],W0=[.315,.88,0],H0=[.09,.88,0],K0=[.105,.49,.01],A0=[.117,.075,-.01];
const JT={
 waist:{d:[['x','Bend forward',-25,60,1],['z','Side bend',-20,20,1],['y','Twist',-12,12,1]],drag:['x','z']},
 chest:{d:[['x','Bend forward',-20,35,1],['z','Side bend',-25,25,1],['y','Twist',-33,33,1]],drag:['x','z']},
 neck:{d:[['x','Nod',-55,50,1],['y','Turn',-75,75,1],['z','Tilt',-40,40,1]],drag:['x','y']},
 girdle:{d:[['z','Shrug',-10,26,'s'],['y','Forward / back',-14,25,'-s']],drag:['z','y']},
 shoulder:{d:[['x','Raise forward',-60,180,-1],['z','Raise sideways',-50,180,'s'],['y','Rotate',-90,90,'s']],drag:['x','z']},
 elbow:{d:[['x','Bend',0,145,-1],['y','Turn palm',-10,150,'s']],drag:['x']},
 wrist:{d:[['x','Flex',-70,80,-1],['z','Tilt',-35,20,'s'],['g','Close hand',0,100,1]],drag:['x','z']},
 hip:{d:[['x','Raise forward',-20,125,-1],['z','Raise sideways',-25,60,'s'],['y','Rotate',-45,45,'s']],drag:['x','z']},
 knee:{d:[['x','Bend',0,150,1]],drag:['x']},
 ankle:{d:[['x','Point toes',-30,50,1]],drag:['x']}};
// hand frame: a along the fingers, b towards the thumb, c out of the palm
const HU=nrm([.13,-1,.03]),HN=nrm(sub([0,0,1],sc(HU,HU[2]))),HL=nrm(cross(HN,HU)),HW=[.317,.872,.002];
const HP=(a,b,c)=>add(HW,add(sc(HU,a),add(sc(HL,b),sc(HN,c))));
const GRIP=HP(.076,.002,.030); // where a bar sits in the closed hand
// digits: base, first direction, segment lengths, radii, relaxed curl per joint, curl per joint when the hand closes
const DG=[
 {k:'th',base:HP(.024,.028,.012),dir:nrm(sub(HP(.06,.043,.03),HP(.024,.028,.012))),L:[.043,.031,.026],r:[.0135,.012,.011,.0092],rest:[0,6,12],grip:[16,34,40],ax:nrm(add(sc(HL,-.55),add(sc(HU,.55),sc(HN,-.62))))},
 {k:'d2',base:HP(.086,.0255,0),dir:nrm(add(sc(HU,1),sc(HL,.035))),L:[.055,.026,.021],r:[.0118,.0104,.0092,.0076],rest:[10,18,9],grip:[78,92,58]},
 {k:'d3',base:HP(.088,.0085,0),dir:HU,L:[.06,.031,.023],r:[.012,.0107,.0095,.0079],rest:[14,23,11],grip:[80,94,58]},
 {k:'d4',base:HP(.085,-.0085,0),dir:nrm(add(sc(HU,1),sc(HL,-.035))),L:[.057,.029,.022],r:[.0115,.0102,.009,.0075],rest:[17,26,13],grip:[82,94,58]},
 {k:'d5',base:HP(.078,-.0245,0),dir:nrm(add(sc(HU,1),sc(HL,-.1))),L:[.047,.021,.019],r:[.0102,.009,.008,.0067],rest:[21,28,14],grip:[82,92,56]}];
for(const g of DG){let p=g.base,th=0;const ax=g.ax||nrm(cross(g.dir,HN));g.ax=ax;g.pts=[p];g.segd=[];
  const rot=(v,a)=>{const c=Math.cos(a),s=Math.sin(a);return add(add(sc(v,c),sc(cross(ax,v),s)),sc(ax,dot(ax,v)*(1-c)))};
  g.L.forEach((L,i)=>{th+=g.rest[i]*RAD;const d=rot(g.dir,th);g.segd.push(d);p=add(p,sc(d,L));g.pts.push(p)})}

const BONES=[{k:'pelvis',n:'Pelvis',p:[0,.93,0],par:null},{k:'waist',n:'Lower back',t:'waist',p:[0,.99,-.05],par:'pelvis',end:[0,1.20,-.05],eb:'l3'},
 {k:'l2',src:'waist',p:[0,1.06,-.05],par:'waist'},{k:'l3',src:'waist',p:[0,1.13,-.05],par:'l2'},
 {k:'chest',n:'Upper back',t:'chest',p:[0,1.20,-.05],par:'l3',end:[0,1.45,-.03],eb:'t3'},
 {k:'t2',src:'chest',p:[0,1.28,-.05],par:'chest'},{k:'t3',src:'chest',p:[0,1.36,-.05],par:'t2'},
 {k:'neck',n:'Neck',t:'neck',p:[0,1.47,-.025],par:'t3',end:[0,1.75,.01],eb:'head'},{k:'head',src:'neck',p:[0,1.585,-.012],par:'neck'}];
for(const[sx,S,nm]of[[1,'L','Left'],[-1,'R','Right']]){const m=p=>[sx*p[0],p[1],p[2]];
  BONES.push({k:'girdle'+S,n:nm+' shoulder blade',t:'girdle',sx,p:m([.03,1.45,0]),par:'t3',end:m(S0)},
   {k:'scap'+S,scap:1,sx,p:m([.176,1.462,-.034]),par:'girdle'+S},
   {k:'shoulder'+S,n:nm+' shoulder',t:'shoulder',sx,p:m(S0),par:'scap'+S,end:m(E0)},
   {k:'swing'+S,swing:'shoulder'+S,turn:0,sx,p:m(S0),par:'scap'+S},{k:'swinh'+S,swing:'shoulder'+S,turn:.5,sx,p:m(S0),par:'scap'+S}, // the upper arm without its own turning, for the skin near the shoulder
   {k:'elbowH'+S,half:'elbow'+S,sx,p:m(E0),par:'shoulder'+S},
   {k:'elbow'+S,n:nm+' elbow',t:'elbow',sx,p:m(E0),par:'shoulder'+S,end:m(W0)},
   {k:'tw1'+S,twist:'elbow'+S,f:.34,sx,p:m(E0),par:'elbow'+S},{k:'tw2'+S,twist:'elbow'+S,f:.67,sx,p:m(E0),par:'elbow'+S},{k:'tw3'+S,twist:'elbow'+S,f:1,sx,p:m(E0),par:'elbow'+S},
   {k:'wrist'+S,n:nm+' wrist',t:'wrist',sx,p:m(W0),par:'tw3'+S,end:m([.34,.74,0])});
  for(const g of DG)for(let i=0;i<3;i++)BONES.push({k:g.k+i+S,dig:g,i,sx,p:m(g.pts[i]),par:i?g.k+(i-1)+S:'wrist'+S,ax:sx>0?g.ax:[g.ax[0],-g.ax[1],-g.ax[2]]});
  BONES.push({k:'hip'+S,n:nm+' hip',t:'hip',sx,p:m(H0),par:'pelvis',end:m(K0)},
   {k:'kneeH'+S,half:'knee'+S,sx,p:m(K0),par:'hip'+S},
   {k:'knee'+S,n:nm+' knee',t:'knee',sx,p:m(K0),par:'hip'+S,end:m(A0)},
   {k:'ankle'+S,n:nm+' ankle',t:'ankle',sx,p:m(A0),par:'knee'+S,end:m([.13,.02,.15])},
   {k:'toes'+S,toe:1,sx,p:m([.128,.016,.128]),par:'ankle'+S},{k:'grip'+S,sx,p:m(GRIP),par:'wrist'+S})}
const BI={};BONES.forEach((b,i)=>BI[b.k]=i);const NB=BONES.length;
BONES.forEach(b=>{b.par=b.par===null?-1:BI[b.par];b.a={x:0,y:0,z:0};b.s=[1,1,1]});
// parents must come before children
for(let i=0;i<NB;i++)if(BONES[i].par>=i)throw new Error('bone order '+BONES[i].k);
const mirB=i=>{const k=BONES[i].k;return k.endsWith('L')?BI[k.slice(0,-1)+'R']:k.endsWith('R')?BI[k.slice(0,-1)+'L']:-1};

let handKg=0; // weight held in each hand
const kgIn=S=>HANDS.side?HANDS.side[S]:handKg,kgAny=()=>kgIn('L')>0||kgIn('R')>0;
/* ---------- forward kinematics ---------- */
const m3=()=>new Float64Array(9);
function mul3(a,b,o){for(let i=0;i<3;i++)for(let j=0;j<3;j++)o[i*3+j]=a[i*3]*b[j]+a[i*3+1]*b[3+j]+a[i*3+2]*b[6+j];return o}
function axis3(k,a,o){const c=Math.cos(a),s=Math.sin(a),t=1-c,x=k[0],y=k[1],z=k[2];o[0]=t*x*x+c;o[1]=t*x*y-s*z;o[2]=t*x*z+s*y;o[3]=t*x*y+s*z;o[4]=t*y*y+c;o[5]=t*y*z-s*x;o[6]=t*x*z-s*y;o[7]=t*y*z+s*x;o[8]=t*z*z+c;return o}
const RM=BONES.map(m3),JP=BONES.map(()=>[0,0,0]),BM=new Float32Array(NB*12); // rotation, joint position, skinning matrix (rows, with bone scale)
const _a=m3(),_b=m3(),_c=m3(),_d=m3();const X3=[1,0,0],Y3=[0,1,0],Z3=[0,0,1];
// anatomical range of motion for ball joints: total raise is capped and backward reach shrinks as the limb rises
const ROM={shoulder:{G:180,ext:60,ext2:2,zr:180},hip:{G:125,ext:20,ext2:8,zr:60}};
function romFix(t,a,keep){const R=ROM[t];if(!R)return;let x=a.x||0,z=a.z||0;
  const xmin=-R.ext+(R.ext-R.ext2)*clamp(z,0,R.zr)/R.zr;if(x<xmin){if(keep=='x'){z=Math.min(z,R.zr*(x+R.ext)/(R.ext-R.ext2));x=Math.max(x,-R.ext)}else x=xmin}
  if(x>0&&z>0&&Math.hypot(x,z)>R.G){if(keep=='z')x=Math.sqrt(Math.max(R.G*R.G-z*z,0));else if(keep=='x')z=Math.sqrt(Math.max(R.G*R.G-x*x,0));else{const f=R.G/Math.hypot(x,z);x*=f;z*=f}}
  if(t=='shoulder')z=Math.max(z,armIn(x));
  a.x=x;a.z=z}
const twAx=sx=>nrm([sx*(W0[0]-E0[0]),W0[1]-E0[1],W0[2]-E0[2]]);
function localRot(b,o,ang){ // rotation of one bone relative to its parent
  if(b.half){const s=BONES[BI[b.half]];return axis3(X3,-(s.t=='knee'?-1:1)*(s.a.x||0)*.5*RAD,o)}
  if(b.twist){return axis3(twAx(b.sx),b.sx*(BONES[BI[b.twist]].a.y||0)*b.f*RAD,o)}
  if(b.dig){const g=clamp((BONES[BI['wrist'+(b.sx>0?'L':'R')]].a.g||0)/100,kgIn(b.sx>0?'L':'R')>0?.86:0,1);return axis3(b.ax,b.dig.grip[b.i]*g*RAD,o)}
  if(b.toe)return axis3(X3,(b.bend||0),o);
  if(b.scap){mul3(axis3(Z3,b.up||0,_a),axis3(X3,-(b.tip||0),_b),_c);return mul3(_c,axis3(Y3,b.yaw||0,_d),o)}
  const src=b.src||b.swing?BONES[BI[b.src||b.swing]]:b;if(!src.t)return axis3(X3,0,o);
  const dv={waist:3,chest:3,neck:2}[src.t]||1,sg=k=>{const d=JT[src.t].d.find(q=>q[0]==k);return!d?0:d[4]=='s'?src.sx:d[4]=='-s'?-src.sx:d[4]};
  const A=ang||src.a,rx=(A.x||0)*sg('x')*RAD/dv*(src.k=='waist'?1-SHARE:1),rz=(A.z||0)*sg('z')*RAD/dv,ry=src.t=='elbow'?0:(A.y||0)*sg('y')*RAD/dv;
  if(src.t=='shoulder'||src.t=='hip'){const g=Math.hypot(rx,rz);if(g>1e-6)axis3([rx/g,0,rz/g],g,_a);else axis3(X3,0,_a);
    return mul3(_a,axis3(src.t=='shoulder'?nrm([src.sx*(S0[0]-E0[0]),S0[1]-E0[1],S0[2]-E0[2]]):Y3,ry,_b),o)}
  mul3(axis3(Z3,rz,_a),axis3(X3,rx,_b),_c);return mul3(_c,axis3(Y3,ry,_d),o)}
// her standing posture: the pelvis tips forward a little more and the lower back curves back over it, in degrees per joint
const LORD={waist:-2.3,l2:-2.3,l3:-1.4,chest:.3,t2:.6,t3:.9,neck:-.3,head:-.5};
let SHARE=.2,armOut=0,legIn=0,posture=0; // armOut: degrees the arms hang away from a wide torso
// raised sideways, an arm only gets past about 135 degrees by turning outwards a quarter turn, which carries the head of the bone clear of the roof of the shoulder
const outTurn=(e,sd)=>90*sst(95,148,e)*sst(.35,.95,sd);
const _L=m3(),IDN=axis3(X3,0,m3());
// the shoulder blade glides on the ribs: after the arm has turned it, it is tilted until it lies as close to them as it does at rest
const BLADE=[[.097,1.292,-.119],[.078,1.424,-.106],[.140,1.345,-.092]],SR=[m3(),m3()];let BLC=null;
const toRest=(i,p)=>{const o=i*12,s=BONES[i].s,q=BONES[i].p,R=RM[i],J=JP[i],x=p[0]-J[0],y=p[1]-J[1],z=p[2]-J[2];return[(R[0]*x+R[3]*y+R[6]*z)/s[0]+q[0],(R[1]*x+R[4]*y+R[7]*z)/s[1]+q[1],(R[2]*x+R[5]*y+R[8]*z)/s[2]+q[2]]};
function seatBlade(i,b){const R=RM[i],R0=SR[b.sx>0?0:1];R0.set(R);if(!BLC)BLC=BLADE.map(q=>sdfL(TRK,...q));
  const T3=BI.t3,at=(t,w)=>{mul3(axis3(X3,t,_a),axis3(Y3,w*b.sx,_b),_c);mul3(R0,_c,R);setBM(i);return BLADE.map((q,k)=>sdfL(TRK,...toRest(T3,ptB(i,[b.sx*q[0],q[1],q[2]])))-BLC[k])};
  let t=0,w=0;for(let n=0;n<5;n++){const f=at(t,w),h=.01,A=at(t+h,w),B=at(t,w+h);let aa=6e-3,ab=0,bb=6e-3,ga=6e-3*t,gb=6e-3*w;for(let k=0;k<3;k++){const m=f[k]<0?6:1,u=(A[k]-f[k])/h,v=(B[k]-f[k])/h;aa+=m*u*u;ab+=m*u*v;bb+=m*v*v;ga+=m*u*f[k];gb+=m*v*f[k]}const D=aa*bb-ab*ab;t=clamp(t-(ga*bb-gb*ab)/D,-.5,.5);w=clamp(w-(gb*aa-ga*ab)/D,-.5,.5)}
  at(t,w);b.fit=[t,w]}
function solveFK(){
  // part of a forward bend happens at the hips: the pelvis tips and the legs stay put
  const wx=BONES[BI.waist].a.x||0;SHARE=wx>0?.4:.2;const pf=(wx*SHARE+posture*4.6)*RAD;
  PF=pf;for(let i=0;i<NB;i++)solveBone(i);
  if(ROOT.on){const d=anchorShift();for(let i=0;i<NB;i++)for(let k=0;k<3;k++){JP[i][k]+=d[k];BM[i*12+k*4+3]+=d[k]}return} // placed by the app's movement
  // stand on whichever part of the feet is lowest
  let y=1e9;for(const S of['L','R'])for(const q of SOLE)y=Math.min(y,ptB(BI[(q[3]?'toes':'ankle')+S],[S=='L'?q[0]:-q[0],q[1],q[2]])[1]);
  for(let i=0;i<NB;i++){JP[i][1]-=y;BM[i*12+7]-=y}}
let PF=0;const solveArm=S=>{for(const i of armBones(S))solveBone(i)}; // one arm again, on the shoulder blade where it is
function solveBone(i){const pf=PF;{const b=BONES[i],R=RM[i],J=JP[i];let ang=null;
    if(b.t=='girdle'||b.t=='shoulder'||b.scap||b.swing){ // raising the arm: the collarbone lifts and swings back, the blade turns on it, the arm does the rest
      const S=b.sx>0?'L':'R',sh={...BONES[BI['shoulder'+S]].a};romFix('shoulder',sh);const e=Math.hypot(Math.max(sh.x||0,0),Math.max(sh.z||0,0)),up=Math.max(0,e-20)*.25,sd=clamp((sh.z||0)/(e||1),0,1),f=e>1?(e-up*mix(.8,.72,sd))/e:1;
      if(b.t=='girdle'){ang={...b.a};ang.z=clamp((ang.z||0)+up*.5+posture*4,-10,38);ang.y=clamp((ang.y||0)-up*.2*sd+up*.12*(1-sd),-17,27)}else if(b.scap){const g=BONES[BI['girdle'+S]].a;b.up=(up*mix(.12,.22,sd)-(g.z||0)*.25)*b.sx*RAD;b.hang=(g.z||0)*.5*b.sx*RAD;b.tip=0;b.yaw=-(g.y||0)*.2*b.sx*RAD}else{ang=sh;ang.z=(ang.z||0)+armOut*clamp(1-e/45,0,1)-posture*4;if(ang.x>0)ang.x*=f;if(ang.z>0)ang.z*=f;const y0=ang.y||0,q=b.swing?b.turn:1;ang.y=y0*q+outTurn(e,sd)*(1-clamp(y0/90,0,1))*mix(.55,1,q)}}
    else if(b.t=='hip'){ang={...b.a};ang.z=(ang.z||0)-legIn*clamp(1-Math.abs(ang.x||0)/60,0,1);romFix('hip',ang)}
    if(b.par<0){if(ROOT.on){mul3(ROOT.R,axis3(X3,posture*4.6*RAD,_d),R);J[0]=ROOT.J[0];J[1]=ROOT.J[1];J[2]=ROOT.J[2]}else{axis3(X3,pf,R);J[0]=0;J[1]=b.p[1];J[2]=0}}
    else{localRot(b,_L,ang);if(posture&&LORD[b.k]){mul3(axis3(X3,LORD[b.k]*posture*RAD,_d),_L,_c);for(let q=0;q<9;q++)_L[q]=_c[q]}if(b.t=='hip'){mul3(axis3(X3,-pf,_d),_L,_c);for(let q=0;q<9;q++)_L[q]=_c[q]}mul3(b.t=='shoulder'||b.swing?SR[b.sx>0?0:1]:RM[b.par],_L,R);const p=ptB(b.par,b.p);J[0]=p[0];J[1]=p[1];J[2]=p[2]}
    setBM(i);if(b.scap){seatBlade(i,b);if(b.hang){b.up-=b.hang;localRot(b,_L,null);mul3(RM[b.par],_L,SR[b.sx>0?0:1])}}}} // a shrug turns the blade, but the arm keeps hanging
const SOLE=[[.115,0,-.06,0],[.1,0,.12,0],[.16,0,.1,0],[.1,.002,.2,1],[.15,.002,.16,1]];
function setBM(i){const R=RM[i],J=JP[i],s=BONES[i].s,p=BONES[i].p,o=i*12;for(let r=0;r<3;r++){const a=R[r*3]*s[0],b=R[r*3+1]*s[1],c=R[r*3+2]*s[2];BM[o+r*4]=a;BM[o+r*4+1]=b;BM[o+r*4+2]=c;BM[o+r*4+3]=J[r]-a*p[0]-b*p[1]-c*p[2]}}
const ptB=(i,p)=>{const o=i*12;return[BM[o]*p[0]+BM[o+1]*p[1]+BM[o+2]*p[2]+BM[o+3],BM[o+4]*p[0]+BM[o+5]*p[1]+BM[o+6]*p[2]+BM[o+7],BM[o+8]*p[0]+BM[o+9]*p[1]+BM[o+10]*p[2]+BM[o+11]]};
// when the heel lifts off a standing foot, the toes stay flat
function plantToes(){let moved=false;for(const S of['L','R']){const t=BONES[BI['toes'+S]],R=RM[BI['ankle'+S]],down=Math.asin(clamp(-R[5],-1,1)),low=ptB(BI['toes'+S],[t.sx*.1,.002,.2])[1];const o=t.bend||0;t.bend=low<.03&&down>.02?-Math.min(down,1):0;if(Math.abs(o-t.bend)>1e-4)moved=true}
  if(moved)solveFK()}

/* ---------- bones and deep tissue as a signed distance field ----------
   tags: 0 deep muscle and fascia, 1 bone, 2 mannequin head, 3 nail, 4 pale fascia, 5 eye, 6 cartilage and ligament */
const PR=[];
function pushP(o){
  if(o.ty==2){o.bc=o.c;o.bR=len(o.hs)+o.rr}
  else if(o.ty==0){o.bc=o.c;o.bR=Math.max(...o.r)}
  else{o.bc=sc(add(o.a,o.b),.5);o.bR=len(sub(o.b,o.a))/2+Math.max(o.r1,o.r2);
    const ba=sub(o.b,o.a);o.ba=ba;o.l2=dot(ba,ba);o.rr=o.r1-o.r2;o.a2=o.l2-o.rr*o.rr;o.il2=1/o.l2}
  PR.push(o)}
// bone name without a side: the mirrored copy gets the other side by itself
const bn=(b,s)=>BI[b]!==undefined?BI[b]:BI[b+s];
function BX(b,c,u,l,n,hs,rr,tag,k,sym=1){pushP({ty:2,c,u,l,n,hs,rr,tag,k,b:bn(b,'L')});if(sym)pushP({ty:2,c:mx(c),u:mx(u),l:mx(l),n:mx(n),hs,rr,tag,k,b:bn(b,'R')})}
function E(b,c,r,tag,k,sym=1,neg){pushP({ty:0,c,r,tag,k,neg,b:bn(b,'L')});if(sym)pushP({ty:0,c:mx(c),r,tag,k,neg,b:bn(b,'R')})}
function R(b,p,q,r1,r2,tag,k,sym=1){pushP({ty:1,a:p,b:q,r1,r2,tag,k});PR[PR.length-1].bone=bn(b,'L');if(sym){pushP({ty:1,a:mx(p),b:mx(q),r1,r2,tag,k});PR[PR.length-1].bone=bn(b,'R')}}
// trunk: rib cage, belly, pelvis
E('chest',[0,1.285,-.008],[.140,.180,.100],0,.05,0);E('t3',[0,1.40,-.012],[.105,.085,.075],0,.05,0);
E('l2',[0,1.085,0],[.118,.14,.078],4,.06,0);E('waist',[0,1.02,-.003],[.1295,.082,.079],4,.05,0);E('pelvis',[0,.945,-.012],[.132,.082,.082],0,.05,0);
for(let i=0;i<7;i++){const y=1.375-i*.034,a=1.55,q=[];for(let j=0;j<=4;j++){const t=.35+j/4*2.1,rr=Math.sqrt(Math.max(.05,1-((y-1.285)/.18)**2));q.push([Math.sin(t)*.1375*rr,y-.02+.05*(1-Math.cos(t))*.5+.0,-.008+Math.cos(t)*.0975*rr])}
  for(let j=0;j<4;j++)R(i<3?'t2':'chest',q[j],q[j+1],.0052,.0052,1,.008)}
R('t3',[0,1.447,.070],[0,1.40,.083],.013,.011,1,.01,0);R('t2',[0,1.40,.083],[0,1.262,.094],.010,.009,1,.012,0);
for(const[y,b,z]of[[1.47,'neck',-.072],[1.43,'t3',-.088],[1.385,'t3',-.1],[1.34,'t2',-.107],[1.295,'t2',-.109],[1.25,'chest',-.107],[1.205,'chest',-.1],[1.16,'l3',-.092],[1.115,'l2',-.085],[1.07,'l2',-.082],[1.025,'waist',-.083]])E(b,[0,y,z],[.006,.012,.009],1,.012,0);
E('pelvis',[0,.955,-.082],[.036,.052,.018],1,.02,0);E('pelvis',[0,.885,-.075],[.013,.024,.012],1,.015,0);
E('pelvis',[.098,.975,-.006],[.042,.045,.052],0,.03);E('pelvis',[.098,.868,.026],[.044,.055,.034],0,.03);E('pelvis',[.122,.962,-.014],[.034,.058,.050],0,.03);E('t3',[.072,1.462,.002],[.046,.020,.036],0,.02);{const cr=[[.119,.982,.052],[.137,1.004,.030],[.142,1.015,-.006],[.113,1.018,-.050],[.05,1.002,-.080]];for(let i=0;i<4;i++)R('pelvis',cr[i],cr[i+1],i?.007:.006,.007,1,.02)}
E('pelvis',[.058,.838,-.045],[.018,.024,.02],1,.02);E('pelvis',[.016,.884,.044],[.018,.011,.011],1,.02);
R('neck',[0,1.475,-.077],[0,1.545,-.063],.0055,.0045,6,.012,0);R('neck',[0,1.545,-.063],[0,1.635,-.071],.0045,.005,6,.012,0);
{const z=[[1.475,-.077],[1.42,-.104],[1.35,-.119],[1.28,-.121],[1.2,-.113],[1.12,-.099],[1.04,-.092],[.97,-.096]];for(let i=0;i<7;i++)R('chest',[0,z[i][0],z[i][1]],[0,z[i+1][0],z[i+1][1]],.0052,.0052,6,.012,0)}
// neck
R('neck',[0,1.45,-.022],[0,1.60,-.010],.038,.037,0,.03,0);R('neck',[.016,1.47,-.022],[.022,1.61,-.026],.023,.023,0,.02);E('head',[.025,1.634,-.040],[.025,.024,.026],0,.012);R('neck',[0,1.462,.045],[0,1.535,.034],.0115,.0125,6,.01,0);E('neck',[0,1.538,.042],[.0125,.014,.012],6,.008,0);R('neck',[-.016,1.557,.035],[.016,1.557,.035],.0045,.0045,1,.006,0);
// shoulder girdle
{const cl=[[.016,1.451,.064],[.06,1.458,.066],[.105,1.466,.046],[.15,1.474,.012],[.18,1.470,-.022]];for(let i=0;i<4;i++)R('girdle',cl[i],cl[i+1],.0082,.0078,1,.006)}
BX('scap',[.112,1.365,-.104],nrm([-.22,1,.12]),nrm([1,.18,.32]),nrm([-.35,-.05,1]),[.062,.030,.0],.0055,0,.012);R('scap',[.078,1.424,-.106],[.097,1.292,-.119],.005,.0055,1,.008);
R('scap',[.078,1.424,-.104],[.135,1.452,-.088],.006,.007,1,.008);R('scap',[.135,1.452,-.088],[.182,1.472,-.042],.0075,.0085,1,.008);E('scap',[.186,1.470,-.026],[.012,.007,.02],1,.008);
R('scap',[.14,1.435,-.02],[.146,1.432,.022],.008,.007,1,.01);
// arm
E('shoulder',[.186,1.418,-.012],[.027,.028,.027],1,.02);R('shoulder',S0,E0,.016,.0115,1,.02);R('shoulder',[.196,1.36,-.016],[.247,1.16,-.028],.026,.024,0,.02);
E('shoulder',[.226,1.128,-.034],[.011,.013,.012],1,.012);E('shoulder',[.281,1.133,-.03],[.0105,.013,.012],1,.012);R('shoulder',[.232,1.126,-.026],[.276,1.128,-.026],.0135,.0135,1,.01);
E('elbow',[.250,1.128,-.056],[.0125,.018,.011],1,.01);R('elbow',[.249,1.12,-.05],[.294,.885,-.012],.0105,.0075,1,.012);R('elbow',[.271,1.108,-.024],[.325,.885,0],.0095,.0115,1,.012);
R('elbow',[.262,1.09,-.028],[.30,.95,-.008],.021,.015,0,.02);R('elbow',[.30,.95,-.006],[.312,.905,.002],.015,.0165,0,.015);E('elbow',[.291,.89,-.018],[.0085,.012,.0085],1,.006);
// hand
R('wrist',[.311,.893,-.002],HP(.018,0,-.001),.0205,.021,6,.014);
// the fat pad between shin and Achilles tendon
R('knee',[.1165,.180,-.029],[.1175,.098,-.034],.012,.0135,4,.014);R('ankle',[.1175,.096,-.035],[.1175,.062,-.046],.0135,.0145,4,.014);
for(const[a,b,r]of[[.0255,.022,.0085],[.0085,.007,.0085],[-.0085,-.0075,.0082],[-.0245,-.021,.008]])R('wrist',HP(.018,b,-.002),HP(a>0?.087:a>-.01?.085:.078,a,-.001),r,r+.0018,1,.007);
BX('wrist',HP(.05,.001,.0025),HU,HL,HN,[.028,.02,0],.0125,6,.012);
for(const g of DG){if(g.k=='th')R('th0',g.pts[0],g.pts[1],g.r[0]*.9,g.r[1],1,.008);
  for(let i=g.k=='th'?1:0;i<3;i++)R(g.k+i,g.pts[i],g.pts[i+1],g.r[i],g.r[i+1],i<1?6:6,i?.0025:.006);
  const d=g.segd[2],dors=nrm(cross(d,g.ax)),D=dot(dors,HN)>0&&g.k!='th'?sc(dors,-1):g.k=='th'?sc(nrm(cross(g.ax,d)),-1):dors,q=g.pts[3];
  R(g.k+'2',add(add(q,sc(d,-.0125)),sc(D,g.r[2]*.6)),add(add(q,sc(d,-.003)),sc(D,g.r[3]*.55)),.0052,.0044,3,.0012)}
// leg
E('hip',[.093,.882,0],[.026,.026,.026],0,.02);E('hip',[.155,.872,-.012],[.016,.026,.02],1,.02);R('hip',[.15,.865,-.01],[.108,.51,.006],.0175,.0165,1,.03);
R('hip',[.100,.83,-.002],[.106,.56,.0],.052,.034,0,.04);
E('hip',[.128,.497,-.002],[.020,.027,.034],1,.02);E('hip',[.082,.497,-.004],[.020,.027,.034],1,.02);
E('kneeH',[.105,.494,.050],[.0215,.0245,.0125],1,.007);E('kneeH',[.105,.485,.022],[.043,.036,.030],6,.02);
E('knee',[.106,.462,.004],[.040,.018,.031],1,.015);E('knee',[.107,.437,.036],[.0115,.016,.011],1,.014);
R('knee',[.104,.455,.018],[.111,.30,.012],.017,.0125,1,.02);R('knee',[.111,.30,.012],[.112,.095,-.004],.0125,.0125,1,.02);
R('knee',[.146,.458,-.012],[.146,.10,-.016],.0085,.0075,1,.012);R('knee',[.112,.40,-.014],[.115,.18,-.012],.025,.0155,0,.03);
E('knee',[.0935,.092,-.004],[.0125,.017,.0145],1,.012);E('knee',[.1455,.083,-.014],[.0115,.018,.0125],1,.012);
R('knee',[.120,.215,-.012],[.121,.095,-.011],.0125,.0105,0,.018);
// foot: heel, arch, ball, five toes with nails
const FU=nrm([.12,0,1]),FL=nrm(cross([0,1,0],FU));
E('ankle',[.116,.055,-.012],[.024,.026,.032],1,.02);E('ankle',[.118,.029,-.047],[.0235,.029,.028],1,.02);
BX('ankle',[.121,.027,.045],FU,FL,[0,1,0],[.05,.018,.006],.0195,6,.025);R('ankle',[.113,.066,.012],[.122,.044,.09],.0235,.0155,1,.025);
R('ankle',[.095,.02,.128],[.158,.017,.112],.019,.0155,6,.016);
for(const[a,b,r]of[[[.103,.05,.05],[.097,.024,.135],.0095],[[.115,.052,.05],[.118,.021,.134],.007],[[.126,.05,.046],[.133,.02,.128],.0068],[[.136,.046,.04],[.147,.019,.12],.0066],[[.146,.04,.03],[.16,.018,.11],.0068]])R('ankle',a,b,r,r,1,.006);
[[[.097,.021,.14],[.099,.019,.176],[.1,.016,.202],.0162,.0146,.0118],[[.119,.017,.138],[.123,.015,.168],[.125,.0115,.189],.0102,.0094,.0076],[[.134,.016,.133],[.139,.014,.16],[.141,.0105,.178],.0097,.0089,.0072],
 [[.148,.015,.126],[.153,.013,.15],[.155,.0095,.166],.0091,.0083,.0067],[[.161,.014,.116],[.165,.012,.136],[.167,.0085,.15],.0084,.0077,.0062]].forEach(([a,b,c,r0,r1,r2])=>{
  R('toes',a,b,r0,r1,6,.004);R('toes',b,c,r1,r2,6,.0025);const d=nrm(sub(c,b));R('toes',add(add(c,sc(d,-r2*1.5)),[0,r2*.62,0]),add(add(c,sc(d,-r2*.35)),[0,r2*.55,0]),r2*.68,r2*.6,3,.001)});
E('ankle',[.082,-.006,.05],[.026,.021,.052],6,.016,1,1);
// head: a plain sculptor's mannequin with the main planes of the face
const HM0=PR.length;E('head',[0,1.712,-.018],[.0735,.079,.0925],2,.02,0);E('head',[0,1.70,.032],[.060,.060,.055],2,.03,0);E('head',[0,1.638,.028],[.052,.062,.052],2,.03,0);
R('head',[.0465,1.638,-.006],[.0395,1.605,.006],.0120,.0120,2,.028);R('head',[.0395,1.605,.006],[.0005,1.578,.065],.0115,.0113,2,.030);E('head',[.024,1.620,.042],[.0275,.034,.033],2,.025);E('head',[0,1.601,.032],[.031,.018,.039],2,.03,0);E('head',[0,1.5784,.0732],[.0104,.0108,.0126],2,.017,0);
R('head',[.034,1.647,.064],[.060,1.654,.020],.0125,.009,2,.018);R('head',[.006,1.683,.081],[.044,1.686,.061],.0088,.0078,2,.014);
E('head',[.0315,1.6655,.0885],[.0195,.0125,.0165],2,.010,1,1);E('head',[.0315,1.6645,.0645],[.0142,.0132,.0132],2,.003);R('head',[.019,1.6655,.0765],[.044,1.664,.0705],.0016,.0014,2,.0022);
R('head',[0,1.676,.084],[0,1.640,.1035],.0062,.0083,2,.010,0);E('head',[0,1.6355,.1035],[.0086,.0075,.0088],2,.006,0);E('head',[.0105,1.634,.0925],[.0066,.0062,.0088],2,.005);E('head',[.0060,1.6282,.0985],[.0030,.0022,.0045],2,.003,1,1);
E('head',[0,1.609,.070],[.029,.0225,.0205],2,.018,0);
R('head',[0,1.6112,.0893],[.0165,1.6078,.0800],.0046,.0024,2,.0045);R('head',[0,1.6010,.0885],[.0145,1.6034,.0800],.0054,.0028,2,.0045);E('head',[0,1.6063,.0945],[.0215,.0011,.0065],2,.0035,0,1);
E('head',[0,1.5885,.0905],[.014,.0045,.0045],2,.010,0,1);E('head',[0,1.6215,.0945],[.0028,.0065,.003],2,.004,0,1);
{const q=[[.0725,1.664,.0005],[.0795,1.6745,-.006],[.0855,1.6745,-.0165],[.0875,1.664,-.0225],[.0845,1.650,-.0185],[.0765,1.6385,-.007],[.0735,1.6375,-.001]];for(let i=0;i<6;i++)R('head',q[i],q[i+1],.0033,.0033,2,.003);BX('head',[.0795,1.655,-.011],nrm([.08,1,-.2]),nrm([.55,.1,-1]),nrm([1,-.05,.55]),[.0125,.0065,0],.0026,2,.005);E('head',[.0785,1.655,-.001],[.0035,.0065,.0035],2,.003)}

for(let i=HM0;i<PR.length;i++)PR[i].sx=1;
for(const o of PR)if(o.bone===undefined)o.bone=typeof o.b=='number'?o.b:0;
function dPrim(o,x,y,z){
  if(o.ty==3)return o.f(x,y,z);
  if(o.ty==2){const q0=x-o.c[0],q1=y-o.c[1],q2=z-o.c[2],u=o.u,l=o.l,n=o.n;const a=Math.abs(q0*u[0]+q1*u[1]+q2*u[2])-o.hs[0],b=Math.abs(q0*l[0]+q1*l[1]+q2*l[2])-o.hs[1],c=Math.abs(q0*n[0]+q1*n[1]+q2*n[2])-o.hs[2];
    const A=Math.max(a,0),B=Math.max(b,0),C=Math.max(c,0);return Math.sqrt(A*A+B*B+C*C)+Math.min(Math.max(a,b,c),0)-o.rr}
  if(o.ty==0){const r=o.r,px=(x-o.c[0])/r[0],py=(y-o.c[1])/r[1],pz=(z-o.c[2])/r[2],k0=Math.sqrt(px*px+py*py+pz*pz),a=px/r[0],b=py/r[1],c=pz/r[2],k1=Math.sqrt(a*a+b*b+c*c);return k1>1e-9?k0*(k0-1)/k1:-Math.min(r[0],r[1],r[2])}
  const pa0=x-o.a[0],pa1=y-o.a[1],pa2=z-o.a[2],ba=o.ba,l2=o.l2,yv=pa0*ba[0]+pa1*ba[1]+pa2*ba[2],zv=yv-l2;
  const q0=pa0*l2-ba[0]*yv,q1=pa1*l2-ba[1]*yv,q2=pa2*l2-ba[2]*yv,x2=q0*q0+q1*q1+q2*q2,y2=yv*yv*l2,z2=zv*zv*l2,k=Math.sign(o.rr)*o.rr*o.rr*x2;
  if(Math.sign(zv)*o.a2*z2>k)return Math.sqrt(x2+z2)*o.il2-o.r2;
  if(Math.sign(yv)*o.a2*y2<k)return Math.sqrt(x2+y2)*o.il2-o.r1;
  return(Math.sqrt(x2*o.a2*o.il2)+yv*o.rr)*o.il2-o.r1}
function sdfL(L,x,y,z){let b=1e9;
  for(let i=0;i<L.length;i++){const o=L[i],c=o.bc,dx=x-c[0],dy=y-c[1],dz=z-c[2],lb=Math.sqrt(dx*dx+dy*dy+dz*dz)-o.bR;
    if(o.neg){if(lb>o.k)continue;const d=-dPrim(o,x,y,z),k=o.k,h=Math.max(k-Math.abs(b-d),0)/k;b=Math.max(b,d)+h*h*k*.25;continue}
    if(lb>b+o.k)continue;
    const d=dPrim(o,x,y,z),k=o.k,h=Math.max(k-Math.abs(b-d),0)/k;b=Math.min(b,d)-h*h*k*.25}
  return b}
const gradL=(L,x,y,z,e=.0012)=>nrm([sdfL(L,x+e,y,z)-sdfL(L,x-e,y,z),sdfL(L,x,y+e,z)-sdfL(L,x,y-e,z),sdfL(L,x,y,z+e)-sdfL(L,x,y,z-e)]);
// smooth trunk alone: muscles of the trunk are laid out on it
const TRK=PR.filter(o=>!o.neg&&o.ty==0&&o.r[0]>.1);
const TAGC=[[.070,.013,.011],[.44,.365,.265],[.40,.345,.295],[.40,.31,.28],[.24,.165,.125],[.5,.5,.5],[.36,.29,.22]];

/* ---------- surface nets, only evaluating blocks near the surface ---------- */
function meshSDF(L,lo,hi,h,cut){
  const nx=Math.ceil((hi[0]-lo[0])/h)+1,ny=Math.ceil((hi[1]-lo[1])/h)+1,nz=Math.ceil((hi[2]-lo[2])/h)+1,F=new Float32Array(nx*ny*nz).fill(1),B=5,half=B*h*.5,diag=half*1.7321;
  for(let k0=0;k0<nz;k0+=B)for(let j0=0;j0<ny;j0+=B)for(let i0=0;i0<nx;i0+=B){
    const cx=lo[0]+i0*h+half,cy=lo[1]+j0*h+half,cz=lo[2]+k0*h+half;let near=[],m=1e9;
    for(const o of L){const c=o.bc,lb=Math.hypot(cx-c[0],cy-c[1],cz-c[2])-o.bR-diag;if(lb<o.k+.02)near.push(o)}
    if(!near.length)continue;const d=sdfL(near,cx,cy,cz);if(d>diag*1.25+.004)continue;const deep=d<-diag*1.6-.01;
    for(let k=k0;k<Math.min(k0+B,nz);k++)for(let j=j0;j<Math.min(j0+B,ny);j++)for(let i=i0;i<Math.min(i0+B,nx);i++){const x=lo[0]+i*h,y=lo[1]+j*h,z=lo[2]+k*h;let v=deep?-1:sdfL(near,x,y,z);if(cut)v=Math.max(v,cut(x,y,z));F[i+nx*(j+ny*k)]=v}}
  const sy=nx,sz=nx*ny,cube=new Int32Array(nx*ny*nz).fill(-1),V=[],I=[],off=[0,1,sy,1+sy,sz,1+sz,sy+sz,1+sy+sz],v=new Float32Array(8);
  const ED=[];for(let c=0;c<8;c++)for(const b of[1,2,4])if(!(c&b))ED.push([c,c|b]);
  for(let k=0;k<nz-1;k++)for(let j=0;j<ny-1;j++)for(let i=0;i<nx-1;i++){const b=i+j*sy+k*sz;let m=0;for(let c=0;c<8;c++){v[c]=F[b+off[c]];if(v[c]<0)m|=1<<c}
    if(m==0||m==255)continue;let x=0,y=0,z=0,n=0;
    for(const[a,e]of ED)if((v[a]<0)!=(v[e]<0)){const t=v[a]/(v[a]-v[e]);x+=(a&1)+t*((e&1)-(a&1));y+=(a>>1&1)+t*((e>>1&1)-(a>>1&1));z+=(a>>2&1)+t*((e>>2&1)-(a>>2&1));n++}
    cube[b]=V.length/3;V.push(lo[0]+(i+x/n)*h,lo[1]+(j+y/n)*h,lo[2]+(k+z/n)*h)}
  const q=(a,b,c,d,s)=>{if(a<0||b<0||c<0||d<0)return;s?I.push(a,b,c,a,c,d):I.push(a,c,b,a,d,c)};
  for(let k=1;k<nz-1;k++)for(let j=1;j<ny-1;j++)for(let i=1;i<nx-1;i++){const b=i+j*sy+k*sz,s0=F[b]<0;
    if(s0!=(F[b+1]<0))q(cube[b-sy-sz],cube[b-sz],cube[b],cube[b-sy],s0);
    if(s0!=(F[b+sy]<0))q(cube[b-1-sz],cube[b-sz],cube[b],cube[b-1],!s0);
    if(s0!=(F[b+sz]<0))q(cube[b-1-sy],cube[b-sy],cube[b],cube[b-1],s0)}
  return{V,I}}
