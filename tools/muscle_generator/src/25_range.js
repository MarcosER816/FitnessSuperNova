/* ---------- what the joints can do ----------
   The ends of each slider (JT) are the reach of a healthy adult: CDC and AAOS reference values. On top of that, joints depend
   on each other: moveJoint stops a movement that another joint blocks, or lets the neighbour give way as a body does,
   and says why. */
const angOf=k=>BONES[BI[k]].a,n0=v=>v||0;
const bulkOf=(...r)=>clamp((build.mass-60)/40+r.reduce((s,k)=>s+(build.reg[k]||0),0)/r.length/130,0,1); // soft tissue that gets in the way of a full bend
const softFat=()=>clamp((build.fat-28)/17,0,1);
const hipBend=S=>{const w=n0(angOf('waist').x);return n0(angOf('hip'+S).x)+w*(w>0?.4:.2)}; // as the muscles feel it: the pelvis tips over the thighs in a forward bend
// how far an arm may cross the middle: only in front of the chest, hardly at the side or behind the back
const armIn=x=>-6-44*sst(5,70,x)+22*sst(110,170,x);
// how far the upper arm may turn in: freely at the side, little overhead, least when it went up sideways
const turnIn=(x,z)=>{const e=Math.hypot(Math.max(x,0),Math.max(z,0)),sd=clamp(z/(e||1),0,1);return-80+10*sst(40,90,e)+mix(25,50,sd)*sst(90,160,e)};
const kneeLo=S=>clamp((hipBend(S)-85)*2,0,90),kneeHi=S=>Math.round(150-.75*clamp(20-hipBend(S),0,40)-14*bulkOf('thighs','calves')-10*softFat());
const hipHi=()=>Math.round(125-22*softFat()-6*bulkOf('thighs')),elbHi=()=>Math.round(145-16*bulkOf('arms','fore')-5*softFat());
const footUp=S=>-17-13*clamp(n0(angOf('knee'+S).x)/45,0,1);
const legIn2=S=>-6-19*sst(5,30,Math.abs(n0(angOf('hipL').x)-n0(angOf('hipR').x)));
// joints that bend in several directions reach less in each when they are combined
const COMBO={waist:1.3,chest:1.3,neck:1.35,wrist:1.05};
function combo(b,keep){const S=COMBO[b.t];if(!S)return false;const f=(k)=>{const d=JT[b.t].d.find(q=>q[0]==k),v=n0(b.a[k]);return d&&k!='g'?v/(v<0?-d[2]:d[3]):0},ks=['x','y','z'];
  const own=keep&&keep!='g'?f(keep)**2:0,rest=ks.filter(k=>k!=keep).reduce((s,k)=>s+f(k)**2,0);if(own+rest<=S||!rest)return false;const q=Math.sqrt(Math.max(S-own,0)/rest);for(const k of ks)if(k!=keep&&b.a[k])b.a[k]*=q;return true}
// bring everything that hangs on joint i back within reach, leaving the axis just moved alone
function settleJoint(i,keep){const b=BONES[i],A=b.a,S=b.k.slice(-1);let why='';combo(b,keep);romFix(b.t,A,keep);
  if(b.t=='shoulder'){const lo=turnIn(n0(A.x),n0(A.z));if(n0(A.y)<lo){A.y=lo;why='The arm turns outward along the way: it cannot go up while turned in.'}}
  if(b.t=='hip'){const x=n0(A.x),z=n0(A.z);if(z>45&&n0(A.y)<(z-45)*1.8){A.y=(z-45)*1.8;why='The leg turns outward along the way: this far out it cannot stay straight.'}
    const lo=-45+15*sst(70,120,x);if(n0(A.y)<lo)A.y=lo}
  if(b.t=='wrist'&&n0(A.x)>80-25*n0(A.g)/100)A.x=80-25*n0(A.g)/100;
  if(b.t=='hip'||b.t=='waist'||b.t=='knee')for(const s of b.t=='waist'?['L','R']:[S]){const k=angOf('knee'+s),lo=kneeLo(s),hi=kneeHi(s);
    if(n0(k.x)<lo){k.x=lo;why='The knee bends along: with a straight leg the back of the thigh is at full stretch.'}else if(n0(k.x)>hi){k.x=hi;why='The knee opens a little: the front of the thigh is at full stretch.'}
    const a=angOf('ankle'+s),f=footUp(s);if(n0(a.x)<f)a.x=f}
  return why}
function moveJoint(i,ax,v){const b=BONES[i],A=b.a,S=b.k.slice(-1),d=JT[b.t].d.find(q=>q[0]==ax);let lo=d[2],hi=d[3],why='';
  const cap=(h,w)=>{if(h<hi){hi=h;if(v>h)why=w}},base=(l,w)=>{if(l>lo){lo=l;if(v<l)why=w}};v=clamp(v,lo,hi);
  if(b.t=='elbow'&&ax=='x')cap(elbHi(),'Upper arm and forearm already press against each other.');
  if(b.t=='shoulder'){
    if(ax=='z')base(armIn(n0(A.x)),'The body is in the way. Raise the arm forward first, then it can cross.');
    if(ax=='y')base(turnIn(n0(A.x),n0(A.z)),'This high up the arm has to stay turned out. Lower it to turn it in.');
    if(ax=='x')base(-60+58*clamp(n0(A.z),0,180)/180,'The higher the arm, the less it goes back.')}
  if(b.t=='hip'){
    if(ax=='x')cap(hipHi(),'Thigh and belly already press against each other.');
    if(ax=='z'){base(legIn2(S),'The other leg is in the way. Move one leg forward or back first.');cap(45+15*sst(15,70,n0(A.x)),'Further out only works with the thigh raised.')}
    if(ax=='y'){base(-45+15*sst(70,120,n0(A.x)),'With the thigh this high it turns in less.');base(clamp((n0(A.z)-45)*1.8,-45,45),'This far out the leg has to stay turned out.')}}
  if(b.t=='knee'){base(kneeLo(S),'The back of the thigh is at full stretch. Lower the leg to straighten the knee.');
    const h=kneeHi(S);cap(h,hipBend(S)<20?'The front of the thigh is at full stretch. Bring the leg forward to bend the knee more.':'Calf and thigh already press against each other.')}
  if(b.t=='ankle')base(footUp(S),'The calf is at full stretch. Bend the knee to lift the foot more.');
  if(b.t=='wrist'&&ax=='x')cap(80-25*n0(A.g)/100,'With a closed hand the wrist bends less.');
  if(COMBO[b.t]&&ax!='g'){const o=['x','y','z'].filter(k=>k!=ax).reduce((s,k)=>{const q=JT[b.t].d.find(q=>q[0]==k),w=n0(A[k]);return s+(q?(w/(w<0?-q[2]:q[3]))**2:0)},0),r=Math.sqrt(clamp(COMBO[b.t]-o,.02,1)),w=b.t=='wrist'?'Bent this far one way, the wrist gives less the other way.':b.t=='neck'?'Bent this far one way, the neck gives less the other way.':'Bent this far one way, the back gives less the other way.';cap(d[3]*r,w);base(d[2]*r,w)}
  A[ax]=clamp(v,lo,hi);return settleJoint(i,ax)||why}
// a whole pose at once, for ready-made poses: true if anything had to give
function settlePose(){const s=()=>JSON.stringify(BONES.map(b=>[b.a.x,b.a.y,b.a.z].map(v=>Math.round(n0(v)*10))));const a=s();BONES.forEach((b,i)=>{if(!b.t)return;for(const d of JT[b.t].d)b.a[d[0]]=clamp(n0(b.a[d[0]]),d[2],d[3]);
    if(b.t=='elbow')b.a.x=Math.min(b.a.x,elbHi());if(b.t=='hip')b.a.x=Math.min(b.a.x,hipHi());if(b.t=='hip')b.a.z=clamp(b.a.z,legIn2(b.k.slice(-1)),60);settleJoint(i)});return a!=s()}

/* ---------- arms stay outside the body ----------
   points along the arm against the trunk, head, thighs and the other arm; the drawn arm gives way, the pose keeps its numbers */
const ARMB={L:[],R:[]};const HANDP=HP(.085,0,.004);
const TRKB=TRK.map(o=>({o,b:o.b}));
function armBones(S){const L=ARMB[S];if(!L.length)for(const k of['shoulder','elbowH','elbow','tw1','tw2','tw3','wrist'])L.push(BI[k+S]);return L}
let restGap=null,gapKey='';const WAY={L:{k:null,d:[0,0,0,0]},R:{k:null,d:[0,0,0,0]}};
function armObs(S){const O=S=='L'?'R':'L',h=build.fr.height/180,m=build.mass/50-1,c=k=>ptB(BI[k+S],BONES[BI[k+S]].p),thk=(.060+.012*m)*h+legFatR(),L=[];
  L.push([ptB(BI.neck,[0,1.50,-.015]),ptB(BI.neck,[0,1.57,-.01]),.056*h]);L.push([ptB(BI.head,[0,1.655,.008]),ptB(BI.head,[0,1.712,-.004]),.093*h]);
  for(const s of['L','R']){const a=JP[BI['hip'+s]],k=JP[BI['knee'+s]];L.push([mix3(a,k,.25),k,thk])}
  const w=JP[BI['wrist'+O]],e=JP[BI['elbow'+O]],q=O=='L'?HANDP:mx(HANDP);L.push([mix3(e,w,.15),ptB(BI['wrist'+O],q),.031*h,1]);
  if(build.fem>.5){const r=bustC()[0];for(const s of[1,-1]){const p=ptB(BI.t2,[s*.084,1.305,.075+r*.35]);L.push([p,p,.040+r*.62])}}return L}
const legFatR=()=>mix(fatMax()*(.24+.30*fatPl()[1]),.0105*femC()[0],build.fem);
const segPt=(a,b,p)=>{const d=sub(b,a),l=dot(d,d),t=l>1e-9?clamp(dot(sub(p,a),d)/l,0,1):0;return len(sub(p,add(a,sc(d,t))))};
function armGaps(S,obs){const h=build.fr.height/180,m=1+.22*(build.mass/50-1),s=JP[BI['shoulder'+S]],e=JP[BI['elbow'+S]],w=JP[BI['wrist'+S]],hp=ptB(BI['wrist'+S],S=='L'?HANDP:mx(HANDP));
  const P=[[mix3(s,e,.72),.040*m],[e,.036*m],[mix3(e,w,.35),.037*m],[mix3(e,w,.72),.029*m],[w,.026],[hp,.026]],skin=.016+.010*m+(build.fem>.5?.0075*femC()[1]:fatMax()*.7),G=[];
  P.forEach(([p,r],j)=>{let g=1;for(const{o,b}of TRKB){const q=toRest(b,p);g=Math.min(g,dPrim(o,q[0],q[1],q[2])*h)}g-=r*h+skin*h;for(const[a,c,R,arm]of obs)if(!(arm&&j<2))g=Math.min(g,segPt(a,c,p)-R-r*h);G.push(g)});return G}
function resolveArms(){const key=JSON.stringify([build.fem,build.mass,build.fat,build.place,build.bust,build.reg,build.fr]);
  if(gapKey!=key){gapKey=key;const keep=BONES.map(b=>b.a);BONES.forEach(b=>b.a={x:0,y:0,z:0});solveFK();restGap={L:armGaps('L',armObs('L')),R:armGaps('R',armObs('R'))};BONES.forEach((b,i)=>b.a=keep[i]);solveFK()}
  const undo=[];let any=false;
  for(const S of['L','R']){const sh=angOf('shoulder'+S),el=angOf('elbow'+S),K=[[sh,'x'],[sh,'z'],[sh,'y'],[el,'x']],k0=K.map(([o,k])=>n0(o[k])),W=WAY[S];
    // start from where the arm gave way last time, so it stays on the same side of the body while the pose changes little
    const near=W.k&&k0.every((v,q)=>Math.abs(v-W.k[q])<22);W.k=k0;const had=near&&W.d.some(v=>Math.abs(v)>.05);if(!near)W.d=[0,0,0,0];
    const obs=armObs(S),RG=restGap[S],bad=()=>armGaps(S,obs).map((g,j)=>Math.min(0,g-Math.min(0,RG[j]-.002)));let f=bad();if(!had&&!f.some(v=>v<-.0005)){W.d=[0,0,0,0];if(GLIDE.on&&W.w&&W.w.some(v=>Math.abs(v)>4)){W.w=W.w.map(v=>v*.7);undo.push(()=>K.forEach(([o,k],q)=>o[k]=k0[q]));any=true;GLIDE.more=true;K.forEach(([o,k],q)=>o[k]=k0[q]+W.w[q]);solveArm(S)}else W.w=null;continue}
    undo.push(()=>K.forEach(([o,k],q)=>o[k]=k0[q]));any=true;
    const mu=[1.1e-4,1.0e-4,.7e-4,1.3e-4],lo=[-60,-50,-90,0],hi=[180,180,90,elbHi()],cur=k0.map((v,q)=>clamp(v+W.d[q],lo[q],hi[q])),set=()=>{K.forEach(([o,k],q)=>o[k]=cur[q]);solveArm(S)};
    set();f=bad();if(!had&&Math.min(...f)<-.03){let bst=Math.min(...f),b0=cur.slice();for(const[dx,dz,dy]of[[0,35,0],[35,0,0],[-35,0,0],[25,25,25],[0,0,40]]){cur[0]=clamp(k0[0]+dx,lo[0],hi[0]);cur[1]=clamp(k0[1]+dz,lo[1],hi[1]);cur[2]=clamp(k0[2]+dy,lo[2],hi[2]);set();const g=Math.min(...bad());if(g>bst+.012){bst=g;b0=cur.slice()}}for(let q=0;q<4;q++)cur[q]=b0[q];set();f=bad()}const cost=()=>f.reduce((s,v)=>s+v*v,0)+cur.reduce((s,v,q)=>s+(mu[q]*(v-k0[q]))**2,0);let c0=cost(),lam=3e-8;
    for(let it=0;it<10;it++){const J=[];for(let q=0;q<4;q++){const h=cur[q]+2>hi[q]?-2:2;cur[q]+=h;set();const g=bad();cur[q]-=h;J.push(g.map((v,j)=>(v-f[j])/h))}
      const M=[0,1,2,3].map(a=>[0,1,2,3].map(b=>J[a].reduce((s,v,j)=>s+v*J[b][j],0)+(a==b?mu[a]*mu[a]+lam:0)).concat(-J[a].reduce((s,v,j)=>s+v*f[j],0)-mu[a]*mu[a]*(cur[a]-k0[a])));
      for(let c=0;c<4;c++){let p=c;for(let r=c+1;r<4;r++)if(Math.abs(M[r][c])>Math.abs(M[p][c]))p=r;[M[c],M[p]]=[M[p],M[c]];for(let r=0;r<4;r++)if(r!=c){const q=M[r][c]/M[c][c];for(let k=c;k<5;k++)M[r][k]-=q*M[c][k]}}
      const old=cur.slice(),fo=f;let st=0;for(let q=0;q<4;q++){const d=clamp(M[q][4]/M[q][q],-9,9);cur[q]=clamp(cur[q]+d,lo[q],hi[q]);st=Math.max(st,Math.abs(cur[q]-old[q]))}set();f=bad();const c1=cost();
      if(c1>c0){for(let q=0;q<4;q++)cur[q]=old[q];f=fo;lam*=8;if(lam>1e-3)break}else{c0=c1;lam=Math.max(lam/3,1e-9);if(st<.04)break}}
    W.d=cur.map((v,q)=>v-k0[q]);if(GLIDE.on){const w0=W.w||[0,0,0,0],big=Math.max(...W.d.map((v,q)=>Math.abs(v-w0[q])));if(big>9){const t=Math.max(9/big,.25);W.w=w0.map((v,q)=>mix(v,W.d[q],t));for(let q=0;q<4;q++)cur[q]=clamp(k0[q]+W.w[q],lo[q],hi[q]);GLIDE.more=true}else W.w=W.d.slice()}else W.w=W.d.slice();set()}
  if(any)solveFK();return any?()=>undo.forEach(u=>u()):null}

/* legs as capsules, kept from passing through each other */
function segDist(p1,q1,p2,q2){const d1=sub(q1,p1),d2=sub(q2,p2),r=sub(p1,p2),a=dot(d1,d1),e=dot(d2,d2),f=dot(d2,r),c=dot(d1,r),b=dot(d1,d2),den=a*e-b*b;let s=den>1e-9?clamp((b*f-c*e)/den,0,1):0,t=(b*s+f)/e;if(t<0){t=0;s=clamp(-c/a,0,1)}else if(t>1){t=1;s=clamp((b-c)/a,0,1)}return len(sub(add(p1,sc(d1,s)),add(p2,sc(d2,t))))}
function legClear(){const h=build.fr.height/180,m=build.mass/50-1,th=1+Math.max(-.2,(m+build.reg.thighs/110)*.30),ca=1+Math.max(-.2,(m+build.reg.calves/110)*.2),fem=build.fem,fat=mix(fatMax()*(.24+.30*fatPl()[1]),.0105*femC()[0],fem)+.003,lt=1-.17*fem;
  const caps=S=>{const h_=JP[BI['hip'+S]],k=JP[BI['knee'+S]],a=JP[BI['ankle'+S]],t=ptB(BI['ankle'+S],BONES[BI['ankle'+S]].end);return[[mix3(h_,k,.36),mix3(h_,k,.62),(.0775*th*lt+fat)*h],[mix3(h_,k,.62),k,(.060*th*lt+fat*.75)*h],[k,a,(.046*ca*lt+fat*.4)*h],[a,t,.036*h]]};
  const L=caps('L'),R=caps('R');let c=1e9;for(const s of L)for(const r of R)c=Math.min(c,segDist(s[0],s[1],r[0],r[1])-s[2]-r[2]);return c}
function resolveLegs(){let c=legClear();if(c>=0)return;const l=BONES[BI.hipL].a,r=BONES[BI.hipR].a,keep=[l.z||0,l.y||0,r.z||0,r.y||0];
  for(let i=0;i<90&&c<0;i++){l.z=Math.min((l.z||0)+.7,60);r.z=Math.min((r.z||0)+.7,60);if(i>45){l.y*=.92;r.y*=.92}solveFK();c=legClear()}
  return()=>{[l.z,l.y,r.z,r.y]=keep}} // the pose keeps its own numbers; only the drawn legs move apart
