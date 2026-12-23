/* ---------- muscles as bundles of fibers ----------
   A belly is one fiber line with a cross-section; a sheet is five lines side by side. Every line has NU nodes tied to bones.
   Each pose: carry the nodes with the bones, pull the line taut, keep it off the bones it wraps around, then give the belly
   the thickness that keeps its volume. Tendons do not stretch, so the belly takes up all the change in length. */
const NU=14,NV=5;
const crv=P=>{const n=P.length,cr=(a,b,c,d,u)=>.5*(2*b+(-a+c)*u+(2*a-5*b+4*c-d)*u*u+(-a+3*b-3*c+d)*u*u*u);
  return t=>{const f=clamp(t,0,1)*(n-1),i=Math.min(Math.floor(f),n-2),u=f-i,p1=P[i],p2=P[i+1],p0=i?P[i-1]:p1.map((x,k)=>2*x-p2[k]),p3=i+2<n?P[i+2]:p2.map((x,k)=>2*x-p1[k]);return p1.map((_,k)=>cr(p0[k],p1[k],p2[k],p3[k],u))}};
const lerpA=(A,t)=>{if(typeof A=='number')return A;const f=clamp(t,0,1)*(A.length-1),i=Math.min(Math.floor(f),A.length-2);return A[i]+(A[i+1]-A[i])*(f-i)};
const smA=A=>{const c=crv(A.map(x=>[x]));return t=>Math.max(0,c(t)[0])}; // smooth list lookup
function arcs(P,n){const c=crv(P),K=90,L=[0],Q=[c(0)];for(let i=1;i<=K;i++){Q.push(c(i/K));L.push(L[i-1]+len(sub(Q[i],Q[i-1])))}
  const T=[];for(let j=0,i=0;j<n;j++){const s=L[K]*j/(n-1);while(i<K-1&&L[i+1]<s)i++;T.push((i+clamp((s-L[i])/(L[i+1]-L[i]||1),0,1))/K)}return{T,P:T.map(c),L:L[K]}}
const SPN=[['pelvis',.90],['waist',1.025],['l2',1.095],['l3',1.165],['chest',1.24],['t2',1.32],['t3',1.42]].map(([k,y])=>[BI[k],y]);
const aW=nrm(add(AR.ax,FA.ax)),segS=(A,B,p)=>{const d=sub(B,A);return dot(sub(p,A),d)/dot(d,d)};
// which bones carry a point (left side), by region
function autoW(type,p){const w={},a=(k,v)=>{if(v>1e-3)w[k]=(w[k]||0)+v};
  if(type=='arm'||type=='fore'){const e=sst(-.024,.024,dot(sub(p,E0),aW)),h=sst(-.014,.016,dot(sub(p,W0),FA.ax));a('shoulder',1-e);a('wrist',e*h);
    const s=clamp(segS(E0,W0,p),0,1)*3,i=Math.min(Math.floor(s),2),f=s-i,B=['elbow','tw1','tw2','tw3'];a(B[i],e*(1-h)*(1-f));a(B[i+1],e*(1-h)*f)}
  else if(type=='hand')a('wrist',1);
  else if(type=='girdle')a('scap',1);
  else if(type=='leg'){const k=sst(-.028,.028,K0[1]-p[1]),n=sst(-.014,.022,A0[1]-p[1]);a('hip',1-k);a('knee',k*(1-n));a('ankle',k*n)}
  else if(type=='foot')a('ankle',1);
  else if(type=='neck'){const y=p[1],n=sst(1.455,1.50,y),h=sst(1.55,1.60,y);a('t3',1-n);a('neck',n*(1-h));a('head',n*h)}
  else{const y=p[1];let k=0;while(k<SPN.length-2&&y>SPN[k+1][1])k++;const u=sst(SPN[k][1],SPN[k+1][1],y);a(BONES[SPN[k][0]].k,1-u);a(BONES[SPN[k+1][0]].k,u)}
  return w}
const axisPt=(type,p)=>{const near=(A,B)=>{const t=clamp(segS(A,B,p),-.05,1.02);return mix3(A,B,t)};
  if(type=='arm'||type=='fore'){const a=near(S0,E0),b=near(E0,W0);return mix3(a,b,sst(-.02,.02,dot(sub(p,E0),aW)))}
  if(type=='leg'){if(p[1]<.08)return[.118,.055,.0+clamp(p[2],-.03,.1)];const a=near(H0,K0),b=near(K0,A0);return mix3(a,b,sst(-.02,.02,K0[1]-p[1]))}
  if(type=='neck')return[0,p[1]-.01,-.014];if(type=='foot')return[.12,.022,p[2]];return null};
function restN(type,p){const a=axisPt(type,p);if(a)return nrm(sub(p,a));
  if(type=='hand'){const d=sub(p,HW);return nrm(add(sc(HL,dot(d,HL)*.55),sc(HN,dot(d,HN)-.002)))}return gradL(TRK,p[0],p[1],p[2])}
// things muscles wrap around, in rest coordinates (left side)
const OBS={rib:{b:'chest',c:[0,1.285,-.008],r:[.140,.180,.100]},top:{b:'t3',c:[0,1.40,-.012],r:[.105,.085,.075]},bel:{b:'l2',c:[0,1.085,0],r:[.118,.14,.078]},pel:{b:'pelvis',c:[0,.945,-.012],r:[.132,.082,.082]},
  hh:{b:'shoulder',p:S0,q:add(S0,[.004,-.02,0]),R:.032},hum:{b:'shoulder',p:S0,q:E0,R:.017},elb:{b:'elbowH',p:add(E0,[-.02,0,0]),q:add(E0,[.02,0,0]),R:.019},fore:{b:'elbow',p:E0,q:W0,R:.015},
  tro:{b:'hip',p:[.093,.882,0],q:[.152,.87,-.012],R:.026},fem:{b:'hip',p:[.13,.80,-.004],q:K0,R:.022},kne:{b:'kneeH',p:add(K0,[-.022,0,0]),q:add(K0,[.022,0,0]),R:.034},shk:{b:'knee',p:K0,q:A0,R:.021},ank:{b:'knee',p:[.095,.085,-.006],q:[.143,.085,-.012],R:.017},
  nek:{b:'neck',p:[0,1.45,-.022],q:[0,1.6,-.008],R:.042}};
const OBT={arm:['hh','hum','elb','fore'],fore:['hum','elb','fore'],leg:['pel','tro','fem','kne','shk','ank'],trunk:['rib','top','bel','hh'],girdle:['rib','top','hh'],neck:['nek','top'],hand:[],foot:[]};

const ROWS=[],KEYS=Object.keys(INFO),KI={};KEYS.forEach((k,i)=>KI[k]=i);const NK=KEYS.length;
const mirV=(p,s)=>s>0?p:[-p[0],p[1],p[2]];
for(const m of M)for(const part of m.multi||[m]){const d={...m,...part},sheet=!!d.f;
  let F,W=null,H,L0;
  if(sheet){const fs=d.f.map(P=>arcs(P,NU));L0=fs.reduce((s,q)=>s+q.L,0)/fs.length;F=[];for(let v=0;v<NV;v++){const row=[];for(let j=0;j<NU;j++)row.push(crv(fs.map(q=>q.P[j]))(v/(NV-1)));F.push(row)}
    const h=smA(d.h);H=Array.from({length:NU},(_,j)=>h(j/(NU-1)))}
  else{const q=arcs(d.c,NU),w=smA(d.w),h=smA(d.h);L0=q.L;F=[q.P];W=q.T.map(w);H=q.T.map(h)}
  const wm=sheet?[.25,.5,.75].map(t=>{const j=Math.round(t*(NU-1));return len(sub(F[4][j],F[0][j]))/2}).reduce((a,b)=>a+b)/3:Math.max(...W);
  for(const sx of d.mid?[1]:[1,-1]){const S=sx>0?'L':'R';
    ROWS.push({id:d.id,k:KI[d.id],d,sx,S,sheet,F:F.map(f=>f.map(p=>mirV(p,sx))),W,H,wm,L0,ten:!!d.ten,type:d.type,sw:H.map((h,j)=>h*(sheet?len(sub(F[4][j],F[0][j])):2*W[j]))})}}
const NR=ROWS.length;
// node storage
let NN=0;const FIB=[];ROWS.forEach((r,i)=>{r.i=i;r.f0=FIB.length;r.F.forEach((f,v)=>{FIB.push({r,v,n0:NN});NN+=NU})});
const RP=new Float32Array(NN*3),RN=new Float32Array(NN*3),RB=new Float32Array(NN*3),RR=new Float32Array(NN),WI=new Uint8Array(NN*4),WW=new Float32Array(NN*4),KS=new Float32Array(NN),X=new Float32Array(NN*3),XS=new Float32Array(NN*3),XN=new Float32Array(NN*3);
const SPINE=new Set(['pelvis','waist','l2','l3','chest','t2','t3']);
for(const f of FIB){const{r,v,n0}=f,d=r.d,P=r.F[v],m=p=>mirV(p,r.sx);
  for(let j=0;j<NU;j++){const n=n0+j,p=P[j],pl=m(p),u=j/(NU-1);RP.set(p,n*3);
    const rn=restN(d.type,pl),tg=nrm(sub(m(P[Math.min(j+1,NU-1)]),m(P[Math.max(j-1,0)])));RN.set(m(nrm(sub(rn,sc(tg,dot(rn,tg))))),n*3);
    const ax=axisPt(d.type,pl);RR[n]=ax?Math.max(.018,len(sub(pl,ax))):d.type=='hand'?.03:.11;
    if(j&&j<NU-1)RB.set(sub(p,sc(add(P[j-1],P[j+1]),.5)),n*3);
    let w=autoW(d.type,pl);const over=(o,t)=>{if(t<=0)return;for(const k in w)w[k]*=1-t;w[o]=(w[o]||0)+t};
    if(d.o)over(d.o[0],(1-sst(0,d.o[1],u))*(d.o[2]||1));if(d.i)over(d.i[0],sst(1-d.i[1],1,u)*(d.i[2]||1));
    const L=Object.entries(w).sort((a,b)=>b[1]-a[1]).slice(0,4),t=L.reduce((s,q)=>s+q[1],0);L.forEach(([k,x],q)=>{WI[n*4+q]=BI[k]!==undefined?BI[k]:BI[k+r.S];WW[n*4+q]=x/t});
    {const sp=L.reduce((q,[k,x])=>q+(SPINE.has(k)?x:0),0);KS[n]=mix(.10,.5,clamp((Math.max(L[0][1],sp)/t-.5)*2,0,1))} // the joints of the spine count as one hold, or neighbouring strands would part
    if(d.bow)KS[n]*=mix(1,.04,sst(d.bow-.1,d.bow+.06,u))} // taut tendons bowstring away from a bent joint
  // how far each node stands off the straight line between the ends, for poses that turn the two ends far apart
  {const A=P[0],D=sub(P[NU-1],A),L2=dot(D,D);f.ch=new Float32Array(NU);f.cs=new Float32Array(NU);for(let j=0;j<NU;j++){const s=dot(sub(P[j],A),D)/L2,e=sub(P[j],add(A,sc(D,s)));f.cs[j]=s;f.ch[j]=dot(e,[RN[(n0+j)*3],RN[(n0+j)*3+1],RN[(n0+j)*3+2]])}f.bA=WI[n0*4];f.bB=WI[(n0+NU-1)*4]}
  f.ob=OBT[d.type].map(k=>{const o=OBS[k],b=BI[o.b]!==undefined?BI[o.b]:BI[o.b+r.S];return{b,sx:r.sx,...o,b,cl:new Float32Array(NU)}})}
const _q=[0,0,0];
function obDist(o,x,y,z,out){ // signed distance in the bone's rest frame, with the way out
  if(o.R){const p=o.p,q=o.q,sx=o.sx,ax=p[0]*sx,dx=q[0]*sx-ax,dy=q[1]-p[1],dz=q[2]-p[2],t=clamp(((x-ax)*dx+(y-p[1])*dy+(z-p[2])*dz)/(dx*dx+dy*dy+dz*dz),0,1),a=x-ax-dx*t,b=y-p[1]-dy*t,c=z-p[2]-dz*t,l=Math.sqrt(a*a+b*b+c*c)||1e-6;out[0]=a/l;out[1]=b/l;out[2]=c/l;return l-o.R}
  const a=(x-o.c[0])/o.r[0],b=(y-o.c[1])/o.r[1],c=(z-o.c[2])/o.r[2],k0=Math.sqrt(a*a+b*b+c*c)||1e-6,ga=a/o.r[0],gb=b/o.r[1],gc=c/o.r[2],k1=Math.sqrt(ga*ga+gb*gb+gc*gc)||1e-6;out[0]=ga/k1;out[1]=gb/k1;out[2]=gc/k1;return k0*(k0-1)/k1}
for(const f of FIB)for(const o of f.ob)for(let j=0;j<NU;j++){const n=(f.n0+j)*3,d=obDist(o,RP[n],RP[n+1],RP[n+2],_q);o.cl[j]=d<.06?d*.96:.036}
// a strand never doubles back on itself: where it bends sharper than it does at rest, the bend is spread over its neighbours
const bendAt=p=>{const ax=X[p]-X[p-3],ay=X[p+1]-X[p-2],az=X[p+2]-X[p-1],bx=X[p+3]-X[p],by=X[p+4]-X[p+1],bz=X[p+5]-X[p+2];return(ax*bx+ay*by+az*bz)/(Math.sqrt((ax*ax+ay*ay+az*az)*(bx*bx+by*by+bz*bz))||1e-9)};
// where a strand slips over to the other side of a bone it glides there within a few frames instead of jumping
const GLIDE={on:false,more:false},DV=new Float32Array(NN*3);
function glideStrands(){const lim=.006;for(let p=0;p<NN*3;p+=3){let dx=X[p]-XS[p],dy=X[p+1]-XS[p+1],dz=X[p+2]-XS[p+2];
    if(GLIDE.on){const ex=dx-DV[p],ey=dy-DV[p+1],ez=dz-DV[p+2],l=Math.sqrt(ex*ex+ey*ey+ez*ez);if(l>lim){const k=Math.max(lim/l,.3);dx=DV[p]+ex*k;dy=DV[p+1]+ey*k;dz=DV[p+2]+ez*k;X[p]=XS[p]+dx;X[p+1]=XS[p+1]+dy;X[p+2]=XS[p+2]+dz;GLIDE.more=true}}
    DV[p]=dx;DV[p+1]=dy;DV[p+2]=dz}}
// a sheet whose ends come closer takes the short way over the bones instead of keeping its old detour
function tauten(f){const n0=f.n0*3;let L=0;for(let j=1;j<NU;j++){const a=n0+j*3;L+=Math.hypot(X[a]-X[a-3],X[a+1]-X[a-2],X[a+2]-X[a-1])}const s=clamp((.99-L/f.L0)/.16,0,1);if(!s)return;
  for(let it=0;it<14;it++){for(let j=1;j<NU-1;j++){const p=n0+j*3;for(let c=0;c<3;c++)X[p+c]+=((X[p+c-3]+X[p+c+3])*.5-X[p+c])*.8*s}if(it%2)for(const o of f.ob)pushOut(f,o)}}
function unfold(f,late){const n0=f.n0;if(!f.L0){let c=1;for(let j=1;j<NU-1;j++)c=Math.min(c,bendAt((n0+j)*3));f.cb=Math.cos(clamp(Math.acos(clamp(c,-1,1))+.30,.62,1.3));return}
  const w=_w;for(let it=0;it<90;it++){let any=false;w.fill(0);for(let j=1;j<NU-1;j++)if(bendAt((n0+j)*3)<f.cb){any=true;for(let q=Math.max(1,j-3);q<=Math.min(NU-2,j+3);q++)w[q]=Math.max(w[q],1-Math.abs(q-j)*.2)}
    if(!any)return;for(let r=0;r<(it<24?1:3);r++)for(let j=1;j<NU-1;j++)if(w[j]){const q=(n0+j)*3;for(let c=0;c<3;c++)X[q+c]+=((X[q+c-3]+X[q+c+3])*.5-X[q+c])*.7*w[j]}
    if(!late&&it<20&&it%4==3)for(const o of f.ob)pushOut(f,o)}} // a strand that bone keeps pressing into a fold may cut the corner instead
const _w=new Float32Array(NU);
// the strands of a sheet keep their order: where a strip turns over that lies flat at rest, the inner strands go back between their neighbours
// (not for the two sheets whose strands part on their way to the bone: outer belly wall and great adductor)
const _m0=[0,0,0],_bad=new Float32Array(NU);
function unflip(r){const N0=v=>(FIB[r.f0+v].n0)*3,bad=_bad,first=!FIB[r.f0].L0;let hit=false;if(first)r.fd=new Float32Array(NU*NV).fill(1);
  for(let it=0;it<4;it++){let any=false;bad.fill(0);for(let j=0;j<NU-1;j++){let has=false;for(let v=0;v<NV-1;v++){const a=N0(v)+j*3,b=N0(v+1)+j*3,ux=X[a+3]-X[a],uy=X[a+4]-X[a+1],uz=X[a+5]-X[a+2],wx=X[b]-X[a],wy=X[b+1]-X[a+1],wz=X[b+2]-X[a+2],mx_=uy*wz-uz*wy,my=uz*wx-ux*wz,mz=ux*wy-uy*wx,l=Math.hypot(mx_,my,mz);
        const wd=Math.hypot(wx,wy,wz);if(l<1e-9)continue;const d=has?(mx_*_m0[0]+my*_m0[1]+mz*_m0[2])/l:1;if(first)r.fd[j*NV+v]=d;else if(d<.15&&d<r.fd[j*NV+v]-.75&&l/(Math.hypot(ux,uy,uz)*wd+1e-9)>.2){bad[j]=1;any=true}if(l/(Math.hypot(ux,uy,uz)*wd+1e-9)>.12){_m0[0]=mx_/l;_m0[1]=my/l;_m0[2]=mz/l;has=true}}}
    if(!any||first)return hit;hit=true;for(let j=1;j<NU-1;j++){const k=Math.min(1,j/3,(NU-1-j)/3)*Math.max(bad[j],.7*Math.max(j?bad[j-1]:0,j<NU-1?bad[j+1]:0),.35*Math.max(j>1?bad[j-2]:0,j<NU-2?bad[j+2]:0))*.8;if(!k)continue;for(let q=0;q<3;q++)for(let v=1;v<NV-1;v++){const p=N0(v)+j*3,a=N0(v-1)+j*3,b=N0(v+1)+j*3;for(let c=0;c<3;c++)X[p+c]=mix(X[p+c],(X[a+c]+X[b+c])*.5,k)}}}return hit}
// a turn between the two ends is shared by the whole length instead of wringing one spot
const TW=new Float32Array(NU),TA=new Float32Array(NU*3),TB=new Float32Array(NU*3);
function untwist(f){const n0=f.n0*3;let ux=0,uy=0,uz=0,mxs=0;
  for(let j=0;j<NU;j++){const p=n0+j*3,a=j?p-3:p,b=j<NU-1?p+3:p;let tx=X[b]-X[a],ty=X[b+1]-X[a+1],tz=X[b+2]-X[a+2],l=Math.hypot(tx,ty,tz)||1e-9;tx/=l;ty/=l;tz/=l;
    if(!j){const d=XN[p]*tx+XN[p+1]*ty+XN[p+2]*tz;ux=XN[p]-d*tx;uy=XN[p+1]-d*ty;uz=XN[p+2]-d*tz}else{const d=ux*tx+uy*ty+uz*tz;ux-=d*tx;uy-=d*ty;uz-=d*tz}
    l=Math.hypot(ux,uy,uz);if(l<1e-6){ux=ty;uy=-tx;uz=0;l=Math.hypot(ux,uy)||1}ux/=l;uy/=l;uz/=l;const vx=ty*uz-tz*uy,vy=tz*ux-tx*uz,vz=tx*uy-ty*ux;TA[j*3]=ux;TA[j*3+1]=uy;TA[j*3+2]=uz;TB[j*3]=vx;TB[j*3+1]=vy;TB[j*3+2]=vz;
    let w=Math.atan2(XN[p]*vx+XN[p+1]*vy+XN[p+2]*vz,XN[p]*ux+XN[p+1]*uy+XN[p+2]*uz);if(j){while(w-TW[j-1]>Math.PI)w-=2*Math.PI;while(w-TW[j-1]<-Math.PI)w+=2*Math.PI;mxs=Math.max(mxs,Math.abs(w-TW[j-1]))}TW[j]=w}
  if(!f.L0){f.tw0=mxs;return}const lim=Math.max(.40,f.tw0+.12);if(mxs<=lim)return;
  // the shorter way round between the ends
  let e=TW[NU-1]-TW[0];while(e>Math.PI)e-=2*Math.PI;while(e<-Math.PI)e+=2*Math.PI;const k=e-(TW[NU-1]-TW[0]);for(let j=0;j<NU;j++)TW[j]+=k*j/(NU-1);
  for(let it=0;it<60;it++){let m=0;for(let j=1;j<NU;j++)m=Math.max(m,Math.abs(TW[j]-TW[j-1]));if(m<=lim)break;for(let j=1;j<NU-1;j++)TW[j]=mix(TW[j],(TW[j-1]+TW[j+1])*.5,.8)}
  for(let j=0;j<NU;j++){const c=Math.cos(TW[j]),q=Math.sin(TW[j]);for(let k=0;k<3;k++)XN[n0+j*3+k]=TA[j*3+k]*c+TB[j*3+k]*q}}
function pushOut(f,o){const n0=f.n0;let gap=1;const s=BONES[o.b].s,R=RM[o.b],J=JP[o.b],bp=BONES[o.b].p;
        for(let j=1;j<NU-1;j++){const cl=o.cl[j],p=(n0+j)*3,dx=X[p]-J[0],dy=X[p+1]-J[1],dz=X[p+2]-J[2];
          const lx=(R[0]*dx+R[3]*dy+R[6]*dz)/s[0]+bp[0],ly=(R[1]*dx+R[4]*dy+R[7]*dz)/s[1]+bp[1],lz=(R[2]*dx+R[5]*dy+R[8]*dz)/s[2]+bp[2],d=obDist(o,lx,ly,lz,_q);if(d-cl<gap)gap=d-cl;
          if(d<cl){const e=(cl-d)*.6,a=_q[0]*e,b=_q[1]*e,c=_q[2]*e;X[p]+=R[0]*a+R[1]*b+R[2]*c;X[p+1]+=R[3]*a+R[4]*b+R[5]*c;X[p+2]+=R[6]*a+R[7]*b+R[8]*c}}
  o.far=gap>.012}
function solveFibers(){
  for(let n=0;n<NN;n++){let x=0,y=0,z=0,a=0,b=0,c=0;const p=n*3,px=RP[p],py=RP[p+1],pz=RP[p+2],nx=RN[p],ny=RN[p+1],nz=RN[p+2];
    for(let q=0;q<4;q++){const w=WW[n*4+q];if(!w)continue;const o=WI[n*4+q]*12;x+=w*(BM[o]*px+BM[o+1]*py+BM[o+2]*pz+BM[o+3]);y+=w*(BM[o+4]*px+BM[o+5]*py+BM[o+6]*pz+BM[o+7]);z+=w*(BM[o+8]*px+BM[o+9]*py+BM[o+10]*pz+BM[o+11]);
      a+=w*(BM[o]*nx+BM[o+1]*ny+BM[o+2]*nz);b+=w*(BM[o+4]*nx+BM[o+5]*ny+BM[o+6]*nz);c+=w*(BM[o+8]*nx+BM[o+9]*ny+BM[o+10]*nz)}
    X[p]=XS[p]=x;X[p+1]=XS[p+1]=y;X[p+2]=XS[p+2]=z;const l=Math.sqrt(a*a+b*b+c*c)||1;XN[p]=a/l;XN[p+1]=b/l;XN[p+2]=c/l}
  // the calf slides up its tendon as the toes point
  for(const f of FIB)if(f.r.d.sl){const S=f.r.S,R=RM[BI['knee'+S]],th=(BONES[BI['ankle'+S]].a.x||0)*RAD*.048;if(th)for(let j=0;j<NU;j++){const u=j/(NU-1),k=th*(f.r.d.sl>0?u*u:1-u),p=(f.n0+j)*3;for(let c=0;c<3;c++){const d=R[c*3+1]*k;X[p+c]+=d;XS[p+c]+=d}}}
  for(const f of FIB){const n0=f.n0;let Ls=0;
    const A=RM[f.bA],B_=RM[f.bB];let tr=0;for(let q=0;q<9;q++)tr+=A[q]*B_[q];const lam=sst(.55,-.35,-(-(tr-1)/2));const turn=lam>0&&f.bA!=f.bB?lam:0;
    if(turn>0){const a=n0*3,z=(n0+NU-1)*3;for(let j=1;j<NU-1;j++){const p=(n0+j)*3,t=turn*(1-clamp((KS[n0+j]-.1)/.4,0,1)),s=f.cs[j],h=f.ch[j];if(t>0)for(let c=0;c<3;c++){const g=X[a+c]*(1-s)+X[z+c]*s+XN[p+c]*h;X[p+c]=mix(X[p+c],g,t);XS[p+c]=mix(XS[p+c],g,t)}}}for(let j=1;j<NU;j++){const a=(n0+j)*3;Ls+=Math.hypot(X[a]-X[a-3],X[a+1]-X[a-2],X[a+2]-X[a-1])}
    const ta=clamp((Ls/(f.L0||f.r.L0)-1)*3,0,.75),B=f.B||(f.B=new Float32Array(NU*3));
    for(let j=1;j<NU-1;j++){const n=n0+j,p=n*3;let a=0,b=0,c=0;for(let q=0;q<4;q++){const w=WW[n*4+q];if(!w)continue;const o=WI[n*4+q]*12;a+=w*(BM[o]*RB[p]+BM[o+1]*RB[p+1]+BM[o+2]*RB[p+2]);b+=w*(BM[o+4]*RB[p]+BM[o+5]*RB[p+1]+BM[o+6]*RB[p+2]);c+=w*(BM[o+8]*RB[p]+BM[o+9]*RB[p+1]+BM[o+10]*RB[p+2])}B[j*3]=a*(1-ta);B[j*3+1]=b*(1-ta);B[j*3+2]=c*(1-ta)}
    for(let it=0,nI=turn>0?18:10;it<nI;it++){
      for(let j=1;j<NU-1;j++){const p=(n0+j)*3,k=KS[n0+j]*.5;for(let c=0;c<3;c++){const t=(X[p+c-3]+X[p+c+3])*.5+B[j*3+c];X[p+c]=X[p+c]*.3+.7*(t*(1-k)+XS[p+c]*k)}}
      for(const o of f.ob){if(it==0)o.far=false;else if(o.far&&it%4)continue;pushOut(f,o)}}
    if(f.r.sheet&&f.L0)tauten(f);unfold(f)}
  for(const r of ROWS){if(r.sheet&&r.id!='eobl'&&r.id!='addm'&&unflip(r))for(let v=0;v<NV;v++)unfold(FIB[r.f0+v],1);for(let v=0;v<r.F.length;v++)untwist(FIB[r.f0+v])}
  glideStrands();
  for(const f of FIB){let L=0;for(let j=1;j<NU;j++){const a=(f.n0+j)*3;L+=Math.hypot(X[a]-X[a-3],X[a+1]-X[a-2],X[a+2]-X[a-1])}f.L=L}}

/* ---------- build: how big each region is, and the frame ---------- */
const REG={neck:['Neck'],chest:['Chest'],shoulders:['Shoulders'],back:['Back'],arms:['Upper arm'],fore:['Forearm','Hand'],core:['Core'],glutes:['Hips & glutes'],thighs:['Thigh'],calves:['Lower leg','Foot']},REGN={neck:'Neck',chest:'Chest',shoulders:'Shoulders',back:'Back',arms:'Upper arms',fore:'Forearms',core:'Core',glutes:'Glutes',thighs:'Thighs',calves:'Calves'};
const REGOF={};for(const r in REG)for(const g of REG[r])REGOF[g]=r;
const FRAME={height:['Height',150,210,180,'cm'],shoulders:['Shoulder width',-100,100,0],hips:['Hip width',-100,100,0],torso:['Torso length',-100,100,0],legs:['Leg length',-100,100,0],arms:['Arm length',-100,100,0],head:['Head size',-100,100,0]};
// fat is a percentage of body weight; place goes from belly (-100) to hips (100)
// fem: 0 is the male body, 1 the female one; bust only counts for the latter
const build={fem:0,bust:45,mass:50,fat:13,place:0,reg:Object.fromEntries(Object.keys(REG).map(k=>[k,0])),fr:Object.fromEntries(Object.entries(FRAME).map(([k,v])=>[k,v[3]]))};
// how much less muscle the female body carries, region by region
const FEMM={neck:.60,chest:.60,shoulders:.62,back:.50,arms:.58,fore:.45,core:.30,glutes:.34,thighs:.26,calves:.26};
// her bones beside his at the same height: width, length, depth of each
const FEMB={waist:[.93,1,.93],l2:[.89,1,.90],l3:[.88,1,.90],chest:[.94,1,.89],t2:[.92,1,.88],t3:[.92,1,.86],neck:[1.0,.99,.86],pelvis:[.98,1,.93],shoulder:[.68,.975,.68],swing:[.68,.975,.68],swinh:[.68,.975,.68],elbow:[.90,.975,.90],elbowH:[.84,.975,.84],tw1:[.89,.975,.89],tw2:[.91,.975,.91],tw3:[.95,.975,.95],
  wrist:[.93,.94,.93],hip:[.80,1.005,.78],kneeH:[.96,1.005,.94],knee:[.90,1.005,.88],ankle:[.93,.95,.93],toes:[.93,.95,.93]};
for(const g of DG)for(let i=0;i<3;i++)FEMB[g.k+i]=[.89,.95,.89];
const growth=r=>{const m=build.mass/50-1,t=m+(build.reg[REGOF[INFO[r.id][1]]]||0)/100*.9-build.fem*(FEMM[REGOF[INFO[r.id][1]]]||0)*(1+(REGOF[INFO[r.id][1]]=='glutes'?1.2:-.62)*Math.max(0,m)),k=r.ten?.25:r.type=='neck'?.6:1;return t>=0?1+t*.62*k:1+mix(t,-Math.min(-t,.55-t*.3),build.fem)*.52*k}; // thickness factor
function applyFrame(){const f=build.fr,p=k=>(f[k]||0)/100,set=(k,s)=>{BONES[BI[k]].s=s};const H=f.height/180;
  const q=build.fem,T=1+p('torso')*.09,Lg=1+p('legs')*.11,A=1+p('arms')*.11,Sh=(1+p('shoulders')*.17)*(1-.105*q),Hp=(1+p('hips')*.15)*(1+.060*q),hd=(1+p('head')*.13)*(1+.015*q);
  BONES.forEach(b=>{b.s=[H,H,H]});
  for(const k of['waist','l2','l3'])set(k,[H*mix(1,(Sh+Hp)/2,.45),H*T,H]);for(const k of['chest','t2','t3'])set(k,[H*mix(1,Sh,.62),H*T,H*mix(1,Sh,.35)]);set('pelvis',[H*Hp,H*mix(1,T,.4),H]);
  set('neck',[H*mix(1,Sh,.2),H,H]);set('head',[H*hd,H*hd,H*hd]);
  for(const S of['L','R']){set('girdle'+S,[H*Sh,H,H*mix(1,Sh,.3)]);set('scap'+S,[H*mix(1,Sh,.6),H,H]);for(const k of['shoulder','elbow','elbowH','tw1','tw2','tw3'])set(k+S,[H,H*A,H]);for(const k of['hip','kneeH','knee'])set(k+S,[H*mix(1,Hp,.35),H*Lg,H])}
  if(q)for(const b in FEMB)for(const S of(BI[b]===undefined?['L','R']:[''])){const s=BONES[BI[b+S]].s;FEMB[b].forEach((v,k)=>s[k]*=1+(v-1)*q)}
  gripScale();armOut=bulk();legIn=q*3.2;posture=q}
const bulk=()=>Math.max(0,(build.mass-50)/50+(build.reg.back+build.reg.arms*.5)/160)*9+fatMax()*(300-build.place)*.72+Math.max(0,build.fr.hips-build.fr.shoulders)*.03;
// body weight in kilograms: lean tissue from height and muscle, plus the share that is fat
// kilos: the figure's own volume at each build times density, 0.9 kg per litre for fat and 1.1 for everything else; measured once and fitted here
const FATD=.9;const weight=()=>{const h=build.fr.height/100,m=build.mass;return h*h*mix(19.1+.0457*m+.00028*m*m,14.64+.000625*m*m,build.fem)/(1-build.fat/100)};
const gripScale=()=>{for(const S of['L','R']){const kg=kgIn(S),k=kg>0||!HANDS.side?clamp(Math.cbrt(kg/9),.62,1.5):1e-4;BONES[BI['grip'+S]].s=[k,k,k]}}; // an empty hand's dumbbell shrinks to nothing
// lengths and joint positions of the unposed figure, needed whenever the frame changes
function rebase(){const gl=GLIDE.on;GLIDE.on=false;applyFrame();const keep=BONES.map(b=>b.a);BONES.forEach(b=>{b.a={x:0,y:0,z:0};b.bend=0});solveFK();for(const f of FIB)f.L0=0;solveFibers();for(const f of FIB)f.L0=f.L;for(const r of ROWS){let s=0;const n=r.F.length;for(let v=0;v<n;v++)s+=FIB[r.f0+v].L0;r.Lr=s/n}
  BONES.forEach((b,i)=>b.a=keep[i]);GLIDE.on=gl}

/* ---------- from fibers to a surface patch per muscle ---------- */
const GW=NU*NV,GRID=new Float32Array(GW*NR*4),DYN=new Float32Array(NR*4*2); // dyn: activation, strain, state, growth | jiggle
const ACTV=new Float32Array(NR),STR=new Float32Array(NR),taOf=(d,v)=>lerpA(d.ta||0,v),tbOf=(d,v)=>lerpA(d.tb||0,v);
const Pn=new Float32Array(NU*3*NV),Nn=new Float32Array(NU*3),cum=new Float32Array(NU);
/* flexing, after ultrasound and MRI studies: a muscle keeps its volume; its belly gets shorter and thicker, most in the middle, hardly
   wider, and most of that has happened by a third of full effort. FLEX: gain in thickness and loss in length of a full contraction;
   long parallel muscles change most, feathered ones (thigh, calf, shin) less */
const flexed=a=>(1-Math.exp(-a/.17))/(1-Math.exp(-1/.17));
const FLEX={bic:[.62,.10],brach:[.36,.07],brad:[.46,.09],trilong:[.28,.07],trilat:[.24,.06],trimed:[.18,.05],dela:[.70,.11],dell:[.70,.11],delp:[.66,.11],pecs:[.54,.10],pecc:[.54,.10],lat:[.36,.09],erec:[.42,.02,.52],trapu:[.56,.09],trapm:[.42,.08],trapl:[.40,.08],
  rect:[.34,.06],eobl:[.42,.07],iobl:[.42,.07],gmax:[.48,.09],gmed:[.54,.09],vl:[.17,.05],vm:[.20,.05],vi:[.12,.04],rf:[.28,.07],bf:[.32,.07],sm:[.28,.07],st:[.40,.08],sart:[.32,.08],grac:[.30,.08],addl:[.32,.07],addm:[.20,.05],gasm:[.40,.08],gasl:[.36,.08],sol:[.19,.05],ta:[.26,.05,.55],scm:[.34,.08]};
/* the pose decides how much of that can happen: a muscle that is already short bunches up fully, a stretched one can only harden.
   RNG: belly length at its shortest and longest over 700 poses, as a share of its length standing at rest */
const RNG={scal:[.85,1.16],levs:[.8,1.2],splc:[.83,1.16],sth:[.7,1.38],omo:[.79,1.15],scm:[.79,1.25],trapu:[.83,1.14],pmin:[.81,1.54],pecs:[.84,1.45],pecc:[.84,1.42],serr:[.84,1.18],dela:[.64,1.13],dell:[.58,1.06],delp:[.8,1.25],supra:[.74,1.11],infra:[.81,1.29],termin:[.88,1.5],termaj:[.78,1.6],erec:[.94,1.11],rhomb:[.72,1.6],lat:[.84,1.7],trapm:[.79,1.36],trapl:[.86,1.42],iobl:[.84,1.16],eobl:[.81,1.2],rect:[.7,1.12],
  cbr:[.75,1.2],brach:[.75,1.05],bic:[.68,1.09],trilong:[.96,1.6],trilat:[1,1.25],trimed:[1,1.32],anc:[1,1.6],brad:[.42,1.06],ecrl:[.5,1.06],ecrb:[.83,1.05],extd:[.93,1.05],edm:[.8,1.06],ecu:[.84,1.08],aplb:[.9,1.09],epl:[.83,1.06],fds:[.94,1.05],pron:[.82,1.04],fcr:[.83,1.06],palm:[.74,1.11],fcu:[.89,1.05],
  gmed:[.74,1.42],gmax:[.88,1.45],tfl:[.6,1.2],vi:[1,1.24],addm:[.97,1.5],ilps:[.6,1.15],pect:[.72,1.44],addl:[.7,1.24],grac:[.72,1.14],vl:[1,1.16],vm:[1,1.19],rf:[.68,1.18],sart:[.64,1.03],bf:[.92,1.33],sm:[.86,1.41],st:[.62,1.4],sol:[.83,1.07],plant:[.45,1.16],ta:[.95,1.1],edl:[.97,1.06],ehl:[.93,1.15],pl:[.95,1.02],fbr:[.95,1.02],gasm:[.78,1.07],gasl:[.76,1.08],then:0,hypo:0,fdi:0};
const FIST={fds:.6,palm:.3,fcr:.25,fcu:.25,then:1,hypo:1,fdi:1}; // a closed hand flexes these further
function bellyLen(r){const d=r.d,n=r.sheet?NV:1;let e=0;for(let v=0;v<n;v++){const f=FIB[r.f0+v],t=r.sheet?v/(NV-1):.5,Lt=(taOf(d,t)+tbOf(d,t))*f.L0,B=Math.max(f.L0-Lt,1e-4);e+=Math.max(f.L-Lt,.4*B)/B/n}return e}
function roomOf(r){const q=RNG[r.id];if(q===undefined||r.ten)return 1;let p=q?(q[1]-bellyLen(r))/(q[1]-q[0]):.3;const g=FIST[r.id];if(g)p+=g*(BONES[BI['wrist'+r.S]].a.g||0)/100;return .35+.65*clamp(p,0,1)}
const flexK=r=>r.fk||(r.fk=r.ten?[0,0]:FLEX[r.id]||[.26,.06]);
// where along the muscle it swells: a bell a little nearer to the trunk, brought down at the ends so that the volume stays the same
const bell=(u,e=.93)=>{const b=Math.sin(Math.PI*Math.pow(u,e));return b*b};
function flexShape(r){if(r.fp)return r.fp;const G=flexK(r)[0],W=r.sheet?r.H.map(()=>1):r.W,P=r.H.map((_,j)=>bell(j/(NU-1),flexK(r)[2]));let a=0,b=0;r.H.forEach((h,j)=>{const m=h*(W[j]||1);a+=m;b+=m*(1+G*P[j])*(r.sheet?1:1-.05*P[j])});const k=a/b;return r.fp=P.map(p=>k*(1+G*p)-1)}
const SWL=new Float32Array(NU*NV*ROWS.length); // how much each point of the surface swells in a full contraction, in metres
function resample(f,ta,tb,out,o0,nout,sh=0){ // node positions at fixed shares of tendon and belly
  const n0=f.n0,L=f.L;cum[0]=0;for(let j=1;j<NU;j++){const a=(n0+j)*3;cum[j]=cum[j-1]+Math.hypot(X[a]-X[a-3],X[a+1]-X[a-2],X[a+2]-X[a-1])}
  const L0=f.L0,Lt=(ta+tb)*L0,B0=Math.max(L0-Lt,1e-4),Lb0=Math.max(L-Lt,.4*B0),c0=Lt>1e-5?(L-Lb0)/Lt:1,c=Lt>1e-5?Math.min(c0+Lb0*sh/Lt,c0+.5):1,Lb=Lt>1e-5?L-Lt*c:Lb0;f.ls=Lb/Lb0;const sl=f.sl||(f.sl=new Float32Array(NU));let i=0;
  for(let j=0;j<NU;j++){const u=j/(NU-1);let s=u<ta?u*L0*c:u<=1-tb?ta*L0*c+(u-ta)/(1-ta-tb)*Lb:L-(1-u)*L0*c;s=clamp(s,0,L);sl[j]=c==c0?0:s-clamp(u<ta?u*L0*c0:u<=1-tb?ta*L0*c0+(u-ta)/(1-ta-tb)*Lb0:L-(1-u)*L0*c0,0,L); // sl: how far the shortening pulled this point along the muscle
    while(i<NU-2&&cum[i+1]<s)i++;const t=clamp((s-cum[i])/(cum[i+1]-cum[i]||1),0,1);
    const a=(n0+i)*3,z=i?a-3:a,y=i<NU-2?a+6:a+3,t2=t*t,t3=t2*t;for(let k=0;k<3;k++){const p1=X[a+k],p2=X[a+3+k],m1=i?(p2-X[z+k])*.5:p2-p1,m2=i<NU-2?(X[y+k]-p1)*.5:p2-p1;out[o0+j*3+k]=p1*(2*t3-3*t2+1)+m1*(t3-2*t2+t)+p2*(3*t2-2*t3)+m2*(t3-t2);if(nout)nout[j*3+k]=XN[a+k]*(1-t)+XN[a+3+k]*t}}
  return Lb0/B0}
function buildGrid(){
  for(const r of ROWS){const d=r.d,g=growth(r),a=(r.act===undefined?flexed(ACTV[r.i]):r.act)*roomOf(r),gi=r.i*GW*4,J=r.jig,H=BONES[0].s[2],FP=flexShape(r),sh=flexK(r)[1]*a;r.g=g;r.fs=a;r.df=r.ten||r.act===undefined?0:Math.max(sst(.30,.95,flexed(r.own||0)),.6*sst(.55,1,ACTV[r.i])*(1-sst(12,19,build.fat)))*(.55+.45*roomOf(r)); // a heavy load shows only on a lean body
    if(!r.sheet){const f=FIB[r.f0],e=resample(f,taOf(d,.5),tbOf(d,.5),Pn,0,Nn,sh);r.e=r.ten?1:e;const ec=clamp(r.e,.55,1.9),ls=r.ten?1:f.ls,ws=H*Math.pow(g,.55)*Math.pow(ec,-.34),hs=H*g*Math.pow(ec,-.66)/ls;
      for(let j=0;j<NU;j++){const p=j*3,q=Math.min(j+1,NU-1)*3,z=Math.max(j-1,0)*3;let tx=Pn[q]-Pn[z],ty=Pn[q+1]-Pn[z+1],tz=Pn[q+2]-Pn[z+2],l=Math.sqrt(tx*tx+ty*ty+tz*tz)||1;tx/=l;ty/=l;tz/=l;
        let nx=Nn[p],ny=Nn[p+1],nz=Nn[p+2],k=nx*tx+ny*ty+nz*tz;nx-=k*tx;ny-=k*ty;nz-=k*tz;l=Math.sqrt(nx*nx+ny*ny+nz*nz)||1;nx/=l;ny/=l;nz/=l;const sx=ty*nz-tz*ny,sy=tz*nx-tx*nz,sz=tx*ny-ty*nx;
        const u=j/(NU-1),b=Math.sin(Math.PI*u),sw=r.H[j]*hs*FP[j],h=r.H[j]*hs+sw*a,w=r.W[j]*ws*(1-.05*a*bell(u)),lift=r.H[j]*(H*(g-1)*.62+(hs*ls-H*g)*.35)+Math.max(0,sw)*a*.35+H*(d.L-1)*.0042*(g-1)*b,R=RR[f.n0+j]*H,jw=J?Math.pow(b,1.4):0;
        for(let v=0;v<NV;v++){const X_=v/2-1,m=X_*w,c=lift-m*m/(2*R),o=gi+(v*NU+j)*4;GRID[o]=Pn[p]+sx*m+nx*c+(J?J[0]*jw:0);GRID[o+1]=Pn[p+1]+sy*m+ny*c+(J?J[1]*jw:0);GRID[o+2]=Pn[p+2]+sz*m+nz*c+(J?J[2]*jw:0);GRID[o+3]=h;SWL[o>>2]=sw*1.35}}}
    else{let e=0;const es=[];for(let v=0;v<NV;v++){const t=v/(NV-1),q=resample(FIB[r.f0+v],taOf(d,t),tbOf(d,t),Pn,v*NU*3,null,sh);es.push(q);e+=q/NV}r.e=r.ten?1:e;
      for(let j=0;j<NU;j++){const u=j/(NU-1),b=Math.sin(Math.PI*u),A=j*3,Z=(4*NU+j)*3,wd=Math.hypot(Pn[Z]-Pn[A],Pn[Z+1]-Pn[A+1],Pn[Z+2]-Pn[A+2]),w0=r.wd0?r.wd0[j]:wd,ws=clamp(wd/(w0||1),.5,1.8);
        for(let v=0;v<NV;v++){const p=(v*NU+j)*3,n=(FIB[r.f0+v].n0+j)*3,ec=clamp(r.ten?1:es[v],.45,1.9),h0=r.H[j]*H*g*clamp(Math.pow(ec*ws,-.75),.45,d.id=='gmax'?1.08:1.75)/(r.ten?1:mix(1,FIB[r.f0+v].ls,.35)),sw=h0*FP[j],h=h0+sw*a,lift=H*((d.L-1)*.0042+.0)*(g-1)*b+Math.max(0,sw)*a*.35,o=gi+(v*NU+j)*4,jw=J?Math.pow(b,1.4):0;
          GRID[o]=Pn[p]+XN[n]*lift+(J?J[0]*jw:0);GRID[o+1]=Pn[p+1]+XN[n+1]*lift+(J?J[1]*jw:0);GRID[o+2]=Pn[p+2]+XN[n+2]*lift+(J?J[2]*jw:0);GRID[o+3]=h;SWL[o>>2]=sw*1.35}}}
    STR[r.i]=r.e}}
function restWidths(){for(const r of ROWS)if(r.sheet){r.wd0=null;for(let v=0;v<NV;v++)resample(FIB[r.f0+v],taOf(r.d,v/4),tbOf(r.d,v/4),Pn,v*NU*3,null);r.wd0=Array.from({length:NU},(_,j)=>{const A=j*3,Z=(4*NU+j)*3;return Math.max(.004,Math.hypot(Pn[Z]-Pn[A],Pn[Z+1]-Pn[A+1],Pn[Z+2]-Pn[A+2]))})}}
