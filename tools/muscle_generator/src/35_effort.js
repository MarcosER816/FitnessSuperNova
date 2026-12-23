/* ---------- effort: who has to work to hold this pose ----------
   1. Gravity pulls on every body segment (and on whatever is in the hands). Standing legs also feel the floor push back.
   2. Each muscle's leverage on a joint is read off its own fiber path: how much shorter it gets as the joint turns.
   3. The muscles that can resist share the load so that the total effort is smallest. */
const GR=9.81;
// segment: bone, centre in rest coordinates, share of body mass
const SEG=[['pelvis',[0,.95,-.01],.12],['l2',[0,1.08,0],.14],['t2',[0,1.31,0],.19],['head',[0,1.68,.01],.08]];
for(const S of['L','R']){const m=p=>S=='L'?p:mx(p);SEG.push(['shoulder'+S,m(mix3(S0,E0,.45)),.028],['tw1'+S,m(mix3(E0,W0,.43)),.016],['wrist'+S,m([.332,.80,.01]),.006],['hip'+S,m(mix3(H0,K0,.42)),.10],['knee'+S,m(mix3(K0,A0,.43)),.0465],['ankle'+S,m([.12,.03,.05]),.0145])}
for(const s of SEG)s[0]=BI[s[0]];
const below=(b,root)=>{while(b>=0){if(b==root)return true;b=BONES[b].par}return false};
// joints that carry load: bone, number of axes (0 = one hinge axis)
const JTS=[['waist',3],['chest',3],['neck',3]];for(const S of['L','R'])JTS.push(['girdle'+S,3],['shoulder'+S,3],['elbow'+S,1],['wrist'+S,3],['hip'+S,3],['knee'+S,1],['ankle'+S,1]);
// what ligaments and joint stiffness hold for free, in newton metres
const PAS={waist:8,chest:6,neck:1.5,girdle:4,shoulder:.8,elbow:.6,wrist:.6,hip:9,knee:6,ankle:5};
// wt: how much each axis counts. Turning a limb about its own length matters less than holding it up
const JX=JTS.map(([k,n])=>({b:BI[k],n,k,leg:/^(hip|knee|ankle)/.test(k),S:k.slice(-1),segs:SEG.filter(s=>below(s[0],BI[k])),arm:['L','R'].filter(S=>below(BI['wrist'+S],BI[k])),dofs:[],wt:n<3?[1]:/^girdle/.test(k)?[.4,.3,.5]:/^shoulder/.test(k)?[1,.12,1]:[1,.35,1],pas:PAS[k.replace(/[LR]$/,'')]||PAS[k]}));
let ND=0;for(const j of JX)for(let a=0;a<j.n;a++)j.dofs.push(ND++);
// which share of each node hangs from beyond each joint
for(const f of FIB){f.jx=[];for(const j of JX){const w=new Float32Array(NU);let lo=1,hi=0;for(let i=0;i<NU;i++){let s=0;for(let q=0;q<4;q++){const x=WW[(f.n0+i)*4+q];if(x&&below(WI[(f.n0+i)*4+q],j.b))s+=x}w[i]=s;lo=Math.min(lo,s);hi=Math.max(hi,s)}if(hi-lo>.5)f.jx.push({j,w})}}
const BOOST={erec:8,trapu:1.7,trapm:1.5,trapl:1.4,serr:1.6,dela:1.5,dell:1.5,delp:1.4,supra:.6,omo:.4,splc:2.5,gmed:1.5,brach:1.3,sol:1.6,ilps:2,levs:.6},COST={iobl:8,eobl:4,rect:5,infra:2,omo:5,supra:3,anc:3,scm:2.5,levs:2,rhomb:1.5,sm:1.3,plant:4},VIA={rf:['knee',-.044],vl:['knee',-.044],vm:['knee',-.044],vi:['knee',-.044],gasm:['ankle',.05],gasl:['ankle',.05],sol:['ankle',.05],plant:['ankle',.05],dela:['shoulder',-.02,0,.006],dell:['shoulder',0,0,.016],delp:['shoulder',.012,0,0],supra:['shoulder',0,0,.008]};
for(const r of ROWS){const nf=r.F.length,fs=nf==1?[0]:[1,2,3];r.ef=fs.map(v=>FIB[r.f0+v]);r.jx=r.ef[0].jx.map(q=>q.j);
  // strength from cross-section (about 35 N per square centimetre)
  const A=r.sheet?1.6*Math.max(...r.sw.slice(3,NU-3)):2.3*Math.max(...r.H)*Math.max(...r.W);r.F0=r.ten?0:A*35e4*(BOOST[r.id]||1);
  // muscles that pull through a tendon drawn as its own piece: the kneecap for the quadriceps, the Achilles for the calf
  r.ex=VIA[r.id]?{j:JX.find(j=>j.k==VIA[r.id][0]+r.S),v:VIA[r.id].slice(1).map((x,a)=>a?x*r.sx:x)}:null;if(r.ex&&!r.jx.includes(r.ex.j))r.jx.push(r.ex.j)}
const TQ=new Float64Array(ND),RES=new Float64Array(ND),AXS=Array.from({length:ND},()=>[0,0,0]),EFF=new Float32Array(NR);
const com=()=>{let x=0,y=0,z=0,m=0;for(const s of SEG){const p=ptB(s[0],s[1]);x+=p[0]*s[2];y+=p[1]*s[2];z+=p[2]*s[2];m+=s[2]}return[x/m,y/m,z/m]};
const HAND=GRIP;
function solveEffort(sweeps=5){
  // floor: weight shared by the feet that touch it, as close to the balance point as the foot allows
  const c=com(),W=weight(),LD=loadsNow(),tot=W*GR+LD.down,foot={};let near=[];const CT=contactsNow(tot),ft=tot*CT.feet;
  for(const S of['L','R']){const g=S=='L'?1:-1,h=ptB(BI['ankle'+S],[g*.117,0,-.055]),b=ptB(BI['toes'+S],[g*.128,0,.135]),y=Math.min(h[1],b[1]);foot[S]={h,b,on:y<.035,fl:h[1]<.03};if(foot[S].on)near.push(S)}
  if(near.length){let k=.5;if(near.length==2){const a=mix3(foot.L.h,foot.L.b,.5),b=mix3(foot.R.h,foot.R.b,.5),d=sub(b,a),l=d[0]*d[0]+d[2]*d[2];k=l>1e-4?clamp(((c[0]-a[0])*d[0]+(c[2]-a[2])*d[2])/l,.08,.92):.5}
    for(const S of near){const f=foot[S],d=sub(f.b,f.h),l=d[0]*d[0]+d[2]*d[2]||1;let t=((c[0]*.0+(c[2]-f.h[2]))*d[2])/(d[2]*d[2]+1e-5);if(near.length==2&&Math.abs(foot.L.h[2]-foot.R.h[2])>.12)t=.55;t=f.fl?clamp(t,.05,1):1;f.p=add(f.h,sc(d,t));f.q=[f.p[0],0,near.length==1||t<.99?f.p[2]:mix(f.p[2],c[2],.85)];f.f=ft*(near.length==1?1:S=='L'?1-k:k)}}
  for(const j of JX){const J=JP[j.b],Rj=RM[j.b],T=[0,0,0],push=(p,fy,fx=0,fz=0)=>{const x=p[0]-J[0],y=p[1]-J[1],z=p[2]-J[2];T[0]+=y*fz-z*fy;T[1]+=z*fx-x*fz;T[2]+=x*fy-y*fx}; // r x F
    for(const s of j.segs)push(ptB(s[0],s[1]),-s[2]*W*GR);for(const L of LD.list)if(below(L.b,j.b))push(L.p,L.f[1],L.f[0],L.f[2]);for(const q of CT.list)if(below(q.b,j.b))push(q.p,q.f); // weights held, and what holds the body up
    if(j.leg&&foot[j.S].f){const f=foot[j.S],p=/^ankle/.test(j.k)?f.p:f.q,k=(near.length==2?.65:.5)/Math.max(c[1],.4);push(p,f.f,(c[0]-p[0])*k*f.f,(c[2]-p[2])*k*f.f)} // feet push off towards the body, not just straight up

    for(let a=0;a<j.n;a++){const d=j.dofs[a],ax=AXS[d];if(j.n==1){const P=RM[BONES[j.b].par];ax[0]=P[0];ax[1]=P[3];ax[2]=P[6]}else{ax[0]=Rj[a];ax[1]=Rj[3+a];ax[2]=Rj[6+a]}const q=-(ax[0]*T[0]+ax[1]*T[1]+ax[2]*T[2]);TQ[d]=Math.sign(q)*Math.max(0,Math.abs(q)-j.pas)*j.wt[a]}}
  // leverage: -dLength/dAngle, from the solved paths
  for(const r of ROWS){const g=r.g||1;r.G=r.G||new Float64Array(r.jx.length*3);if(!r.F0)continue;const nf=r.ef.length;r.nn=0;
    r.jx.forEach((j,q)=>{const J=JP[j.b];let tx=0,ty=0,tz=0;for(const f of r.ef){const w=f.jx.find(k=>k.j==j);if(!w)continue;const n0=f.n0,W_=w.w;
        for(let i=1;i<NU;i++){const a=(n0+i-1)*3,b=a+3;let dx=X[b]-X[a],dy=X[b+1]-X[a+1],dz=X[b+2]-X[a+2];const l=Math.sqrt(dx*dx+dy*dy+dz*dz)||1;dx/=l;dy/=l;dz/=l;
          for(const[p,s]of[[b,W_[i]],[a,-W_[i-1]]]){if(!s)continue;const rx=X[p]-J[0],ry=X[p+1]-J[1],rz=X[p+2]-J[2];tx+=s*(ry*dz-rz*dy);ty+=s*(rz*dx-rx*dz);tz+=s*(rx*dy-ry*dx)}}}
      for(let a=0;a<3;a++){r.G[q*3+a]=0;if(a<j.n){const ax=AXS[j.dofs[a]];let v=-clamp((ax[0]*tx+ax[1]*ty+ax[2]*tz)/nf,-.09,.09)*r.F0*g;if(r.ex&&r.ex.j==j)v+=(r.ex.v[a]||0)*r.F0*g;v*=j.wt[a];r.G[q*3+a]=v;r.nn+=v*v}}})}
  RES.set(TQ);for(const r of ROWS)if(r.F0&&EFF[r.i])r.jx.forEach((j,q)=>{for(let a=0;a<j.n;a++)RES[j.dofs[a]]-=r.G[q*3+a]*EFF[r.i]});
  // small steps first, so the load spreads over everything that can help instead of landing on the first muscle asked
  for(let s=0;s<sweeps;s++)for(const r of ROWS){if(!r.F0||!r.nn)continue;const lam=150*(COST[r.id]||1);let d=0;r.jx.forEach((j,q)=>{for(let a=0;a<j.n;a++)d+=r.G[q*3+a]*RES[j.dofs[a]]});
    const old=EFF[r.i],nw=clamp(old+(d-lam*old)/(r.nn+lam)*(s<sweeps-1?.2:.6),0,1);if(nw!==old){const e=nw-old;EFF[r.i]=nw;r.jx.forEach((j,q)=>{for(let a=0;a<j.n;a++)RES[j.dofs[a]]-=r.G[q*3+a]*e})}}}

/* ---------- time: effort builds and fades, soft flesh lags behind the bones ---------- */
const JG=ROWS.map(()=>({p:null,v:[0,0,0],o:[0,0,0],bv:null}));
const HOLD=new Float32Array(NR); // muscles flexed by hand, 0-1
let squeeze=0; // the whole body flexed on purpose, 0-1
let brace={},braceBy=0; // muscles a movement squeezes on purpose, beyond what gravity asks
const FJ={p:null,b:[0,0,0],v:[0,0,0]};
function liveStep(dt,settle){let moving=false;
  const rate=settle?1:1-Math.exp(-dt/.11);
  for(const r of ROWS){let t=Math.max(EFF[r.i],r.F0?Math.max(opt.tense,squeeze)*.95:0,HOLD[r.i],(brace[r.id]||0)*braceBy);const a=ACTV[r.i],n=a+(t-a)*rate;if(Math.abs(n-a)>.002)moving=true;ACTV[r.i]=n;
    // flexed on purpose, apart from the effort of holding a pose: only this draws the muscle on the skin
    const w=r.F0?Math.max(opt.tense,squeeze,HOLD[r.i]):0,c=r.own||0,m=settle?w:c+(w-c)*rate;if(Math.abs(w-m)>.004)moving=true;r.own=Math.abs(w-m)>.004?m:w}
  for(const r of ROWS){const g=JG[r.i];if(r.ten||settle){r.jig=null;g.p=null;g.o=[0,0,0];g.v=[0,0,0];continue}
    const f=FIB[r.f0+(r.sheet?2:0)],p=(f.n0+(NU>>1))*3,c=[X[p],X[p+1],X[p+2]];if(!g.p){g.p=c;g.bv=[0,0,0];continue}
    const a=ACTV[r.i],soft=clamp((r.g||1)*.9,.5,1.8)*Math.min(1,Math.max(...r.H)/.02),k=mix(420,1700,a)/Math.sqrt(soft),d=mix(9,26,a),st=Math.max(1,Math.ceil(dt/.008)),h=dt/st;let e=0;
    for(let q=0;q<3;q++){const v=(c[q]-g.p[q])/Math.max(dt,.004),acc=clamp((v-g.bv[q])/Math.max(dt,.004),-60,60);g.bv[q]=v;for(let s=0;s<st;s++){g.v[q]+=(-k*g.o[q]-d*g.v[q]-acc*.55)*h;g.o[q]+=g.v[q]*h}g.o[q]=clamp(g.o[q],-.012,.012)*1;e+=Math.abs(g.o[q])+Math.abs(g.v[q])*.02}
    g.p=c;if(e>2e-4)moving=true;r.jig=e>1e-5?g.o:null}
  // fat over a muscle: it is pushed out by the flex a moment later and overshoots a little (ff), and it swings behind every movement (fv)
  const thick=clamp((build.fat-6)/22,0,1);
  for(const r of ROWS){const w=flexed(ACTV[r.i]);if(settle||r.act===undefined||Math.abs(w-r.act)<.003)r.act=w;else{r.act+=(w-r.act)*(1-Math.exp(-dt/.08));moving=true}
    const t=r.act*roomOf(r);if(r.ten||settle||thick<=0){r.ff=t;r.fw=0;r.fo=null;r.fq=null;continue}
    if(r.ff===undefined){r.ff=t;r.fw=0}const st=Math.max(1,Math.ceil(dt/.008)),h=dt/st;for(let s=0;s<st;s++){r.fw+=(mix(420,240,thick)*(t-r.ff)-mix(15,7,thick)*r.fw)*h;r.ff+=r.fw*h}if(Math.abs(t-r.ff)+Math.abs(r.fw)*.05>.004)moving=true;else{r.ff=t;r.fw=0}
    const f=FIB[r.f0+(r.sheet?2:0)],p=(f.n0+(NU>>1))*3,c=[X[p],X[p+1],X[p+2]],q=r.fq||(r.fq={p:c,b:[0,0,0],v:[0,0,0]}),o=r.fo||(r.fo=[0,0,0]);let e=0;
    for(let k=0;k<3;k++){const v=(c[k]-q.p[k])/Math.max(dt,.004),acc=clamp((v-q.b[k])/Math.max(dt,.004),-45,45);q.b[k]=v;for(let s=0;s<st;s++){q.v[k]+=(-230*o[k]-9*q.v[k]-acc*.5)*h;o[k]+=q.v[k]*h}o[k]=clamp(o[k],-.018,.018);e+=Math.abs(o[k])+Math.abs(q.v[k])*.03}q.p=c;if(e>3e-4)moving=true;else o.fill(0)}
  // the fat layer hangs on the trunk like a soft weight
  {const J=JP[BI.l2],c=[J[0],J[1],J[2]];if(settle||!FJ.p){FJ.p=c;FJ.b=[0,0,0];FJ.v=[0,0,0];sagO.fill(0)}else{let e=0;const st=Math.max(1,Math.ceil(dt/.008)),h=dt/st;for(let q=0;q<3;q++){const v=(c[q]-FJ.p[q])/Math.max(dt,.004),a=clamp((v-FJ.b[q])/Math.max(dt,.004),-30,30);FJ.b[q]=v;for(let s=0;s<st;s++){FJ.v[q]+=(-210*sagO[q]-7*FJ.v[q]-a*.55)*h;sagO[q]=clamp(sagO[q]+FJ.v[q]*h,-.02,.02)}e+=Math.abs(sagO[q])+Math.abs(FJ.v[q])*.05}FJ.p=c;if(e>4e-4)moving=true;else sagO.fill(0)}}
  return moving}
