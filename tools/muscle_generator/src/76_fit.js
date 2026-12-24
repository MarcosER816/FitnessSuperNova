/* ---------- a movement fitted to this figure (the same as the app's avatar/MotionFit.kt) ----------
   The app plans every movement on its average body; with other proportions the hands and feet would miss what that body touched
   and the body could pass through the equipment. Every frame the legs (hip, knee, ankle) bend or stretch so the toes and heels
   touch the floor or the platform where the app's did and nothing of a leg goes through the floor; the arms (shoulder, elbow)
   reach the bar, the handles or the bench the app's hands held, anywhere along them. Once per movement the equipment that stays
   put moves back where this body is bigger (a backrest, a pad, a column), a seat goes down for feet that can't reach the floor,
   and the body goes up off what it rests on. MOT.touch: per end, per frame kind (1 floor, 2 + i piece i), x, y, z;
   MOT.clear: per piece how deep the planning body went into it; MOT.rest: the pieces its trunk rests on. */
const FIT={on:true,off:{},lift:0,chains:{}};
function touchNow(k){const m=MOT,v=m.touch&&m.touch[k];if(!v)return null;const k0=v[m.f0*4],k1=v[m.f1*4];if(!k0&&!k1)return null;
  const w=(k0?1-m.u:0)+(k1?m.u:0),p=!k0?v.slice(m.f1*4+1,m.f1*4+4):!k1?v.slice(m.f0*4+1,m.f0*4+4):[0,1,2].map(i=>v[m.f0*4+1+i]+(v[m.f1*4+1+i]-v[m.f0*4+1+i])*m.u);
  return[k0||k1,w,p]}
// piece i now: 3 rows of 4 (axes scaled by its sizes, then the centre), moved by its offset
function pieceRows(i){const m=MOT,np=m.pieces.length,r=[];for(let k=0;k<12;k++)r.push(lerpF(m.R,np*12,i*12+k));const d=FIT.off[i];if(d){r[3]+=d[0];r[7]+=d[1];r[11]+=d[2]}return r}
// from p to the nearest point of a box or cylinder: [distance (negative inside), that point]
function pieceNear(box,r,p){const M=[[r[0],r[1],r[2]],[r[4],r[5],r[6]],[r[8],r[9],r[10]]],d=[p[0]-r[3],p[1]-r[7],p[2]-r[11]];
  const d3=m=>m[0][0]*(m[1][1]*m[2][2]-m[1][2]*m[2][1])-m[0][1]*(m[1][0]*m[2][2]-m[1][2]*m[2][0])+m[0][2]*(m[1][0]*m[2][1]-m[1][1]*m[2][0]),det=d3(M);if(Math.abs(det)<1e-12)return[1e9,p];
  const l=[0,1,2].map(c=>d3(M.map((row,ri)=>row.map((v,k)=>k==c?d[ri]:v)))/det),ax=[0,1,2].map(k=>Math.hypot(M[0][k],M[1][k],M[2][k])),c=l.slice();
  const inside=box?l.every(v=>Math.abs(v)<=.5):Math.abs(l[1])<=.5&&Math.hypot(l[0],l[2])<=1;let depth=0;
  if(inside){if(box){let k=0;for(let j=1;j<3;j++)if((.5-Math.abs(l[j]))*ax[j]<(.5-Math.abs(l[k]))*ax[k])k=j;depth=(.5-Math.abs(l[k]))*ax[k];c[k]=l[k]>=0?.5:-.5}
    else{const q=Math.hypot(l[0],l[2]),side=(1-q)*Math.min(ax[0],ax[2]),cap=(.5-Math.abs(l[1]))*ax[1];if(cap<side){depth=cap;c[1]=l[1]>=0?.5:-.5}else{depth=side;if(q>1e-9){c[0]=l[0]/q;c[2]=l[2]/q}else c[0]=1}}}
  else if(box)for(let k=0;k<3;k++)c[k]=clamp(c[k],-.5,.5);else{c[1]=clamp(c[1],-.5,.5);const q=Math.hypot(c[0],c[2]);if(q>1){c[0]/=q;c[2]/=q}}
  const w=[0,1,2].map(i=>M[i][0]*c[0]+M[i][1]*c[1]+M[i][2]*c[2]+r[i*4+3]);return[inside?-depth:Math.hypot(p[0]-w[0],p[1]-w[1],p[2]-w[2]),w]}
// the ends that can touch: bone, point on it (null: the bone's own position), radius before roundK
function fitEnd(k){const S=k.slice(-1),x=S=='L'?1:-1;return k.startsWith('grip')?['grip'+S,null,0]:k.startsWith('toe')?['ankle'+S,[.13*x,.02,.15],.02]:['ankle'+S,[.117*x,.03,-.06],.03]}
const fitAt=e=>e[1]?ptB(BI[e[0]],e[1]):JP[BI[e[0]]].slice();
// how far end k is from what the app's touched, as the app's was, times how much it touches now
function fitMiss(k,rk){const t=touchNow(k);if(!t)return null;const[kind,w,p]=t,e=fitEnd(k),q=fitAt(e);
  if(kind==1)return w*((q[1]-e[2]*rk)-(p[1]-e[2]));const i=kind-2;if(i>=MOT.pieces.length)return 0;
  const box=MOT.pieces[i].s==1,r=pieceRows(i),was=r.slice(),o=FIT.off[i];if(o){was[3]-=o[0];was[7]-=o[1];was[11]-=o[2]}
  return w*(pieceNear(box,r,q)[0]-e[2]*rk-(pieceNear(box,was,p)[0]-e[2]))}
// the bones that move with root (hip: the leg; girdle: blade, arm, hand), in solving order
function fitChain(root){if(FIT.chains[root])return FIT.chains[root];const h=BI[root],L=[];for(let i=0;i<NB;i++){let b=i;while(b>=0&&b!=h)b=BONES[b].par;if(b==h)L.push(i)}return FIT.chains[root]=L}
const legPts=S=>PT.filter(p=>!(p[3]&2)&&/^(hip|knee|ankle)/.test(BONES[p[0]].k)&&BONES[p[0]].k.endsWith(S));
const armPts=S=>PT.filter(p=>/^(shoulder|elbow|wrist)/.test(BONES[p[0]].k)&&BONES[p[0]].k.endsWith(S));
// how far each point is inside a piece the body rests on, beyond the planning body (skip: the pieces this limb touches on purpose)
function outOf(pts,skip,rk,f){for(const i of MOT.rest||[]){if(i>=MOT.pieces.length||skip.includes(2+i))continue;const r=pieceRows(i),box=MOT.pieces[i].s==1,c=(MOT.clear||[])[i]||0;
  for(const p of pts)f.push(Math.min(0,pieceNear(box,r,ptB(p[0],p[1]))[0]-p[2]*rk+c+.004)*2)}}
const LEG_LO=[-30,-30,0,-30],LEG_HI=[125,60,150,50],LEG_MU=[.0016,.0022,.0012,.0010],ARM_LO=[-60,-25,-90,0],ARM_HI=[180,180,90,145],ARM_MU=[.0008,.0008,.0012,.0006];
// the movement's pose of this moment, fitted (after its angles are set)
function fitPose(){solveFK();if(!FIT.on||!MOT)return;const rk=roundK(),floor=(pts,f)=>{for(const p of pts)f.push(Math.min(0,ptB(p[0],p[1])[1]-p[2]*rk+.004)*2)};let any=false;
  for(const S of['L','R']){const ends=['toe'+S,'heel'+S].filter(k=>MOT.touch&&MOT.touch[k]),A=k=>BONES[BI[k+S]].a,hip=A('hip'),knee=A('knee'),ankle=A('ankle'),pts=legPts(S);
    const get=()=>[hip.x||0,hip.z||0,knee.x||0,ankle.x||0],put=v=>{hip.x=v[0];hip.z=v[1];knee.x=v[2];ankle.x=v[3];for(const i of fitChain('hip'+S))solveBone(i)};
    const res=()=>{const f=[];for(const k of ends){const v=fitMiss(k,rk);if(v!==null)f.push(v)}floor(pts,f);outOf(pts,ends.map(k=>(touchNow(k)||[0])[0]),rk,f);return f};
    if(fitSolve(get,put,res,LEG_LO,LEG_HI,LEG_MU))any=true}
  for(const S of['L','R']){const sh=BONES[BI['shoulder'+S]].a,el=BONES[BI['elbow'+S]].a,pts=armPts(S),low=pts.filter(p=>!BONES[p[0]].k.startsWith('shoulder'));
    const get=()=>[sh.x||0,sh.z||0,sh.y||0,el.x||0],put=v=>{sh.x=v[0];sh.z=v[1];sh.y=v[2];el.x=v[3];for(const i of fitChain('girdle'+S))solveBone(i)};
    const res=()=>{const f=[],v=fitMiss('grip'+S,rk);if(v!==null)f.push(v);floor(low,f);outOf(pts,[(touchNow('grip'+S)||[0])[0]],rk,f);return f};
    if(fitSolve(get,put,res,ARM_LO,ARM_HI,ARM_MU))any=true}
  if(any)solveFK()}
// damped least squares over four joint angles from where they are (res: the misses in metres; mu: what a degree away costs)
function fitSolve(get,put,res,lo,hi,mu){const k0=get();let f=res();if(f.every(v=>Math.abs(v)<.003))return false;const n=k0.length,cur=k0.slice();
  const cost=f=>{let c=0;for(const v of f)c+=v*v;for(let q=0;q<n;q++){const v=mu[q]*(cur[q]-k0[q]);c+=v*v}return c};let c0=cost(f),lam=1e-6;
  for(let it=0;it<12;it++){const J=[];for(let q=0;q<n;q++){const h=cur[q]+1>hi[q]?-1:1;cur[q]+=h;put(cur);const g=res();cur[q]-=h;J.push(f.map((v,j)=>((g[j]||0)-v)/h))}
    const M=[];for(let a=0;a<n;a++){const row=[];for(let b=0;b<n;b++){let s=0;for(let j=0;j<f.length;j++)s+=J[a][j]*J[b][j];row.push(s+(a==b?mu[a]*mu[a]+lam:0))}let s=0;for(let j=0;j<f.length;j++)s+=J[a][j]*f[j];row.push(-s-mu[a]*mu[a]*(cur[a]-k0[a]));M.push(row)}
    for(let c=0;c<n;c++){let p=c;for(let r=c+1;r<n;r++)if(Math.abs(M[r][c])>Math.abs(M[p][c]))p=r;[M[c],M[p]]=[M[p],M[c]];if(Math.abs(M[c][c])<1e-15)continue;
      for(let r=0;r<n;r++)if(r!=c){const q=M[r][c]/M[c][c];for(let k=c;k<=n;k++)M[r][k]-=q*M[c][k]}}
    const old=cur.slice();let stp=0;for(let q=0;q<n;q++){const d=Math.abs(M[q][q])<1e-15?0:clamp(M[q][n]/M[q][q],-25,25);cur[q]=clamp(cur[q]+d,lo[q],hi[q]);stp=Math.max(stp,Math.abs(cur[q]-old[q]))}
    put(cur);const g=res(),c1=cost(g);if(c1>c0){for(let q=0;q<n;q++)cur[q]=old[q];put(cur);lam=lam*10+1e-7;if(lam>1)break}else{f=g;c0=c1;lam=Math.max(lam/4,1e-9);if(stp<.05)break}}
  return true}

// ---------- once per movement: the body off what it rests on, a seat for its feet, the rest of the equipment back from it ----------
// pose(f): the movement's pose at frame f as drawn (arms and legs kept out of the body); returns how to undo that
function fitPoseAt(f){motionPose(0,f/MOT.fps);const uL=resolveLegs(),uA=resolveArms();return uL||uA?()=>{if(uA)uA();if(uL)uL();solveFK()}:null}
function fitShots(){const m=MOT,n=Math.min(m.frames,24),out=[];
  for(let s=0;s<n;s++){const undo=fitPoseAt(Math.floor(m.frames*s/n)),touching={};
    for(const k in m.touch||{}){const t=touchNow(k);if(t&&t[0]>=2)(touching[t[0]-2]=touching[t[0]-2]||new Set()).add((k.startsWith('grip')?'arm':'leg')+k.slice(-1))}
    const skip={};for(const i in touching){const t=touching[i];skip[i]=PT.map(p=>{const bk=BONES[p[0]].k,S=bk.slice(-1);return t.has('arm'+S)&&/^(wrist|elbow)/.test(bk)||t.has('leg'+S)&&/^(ankle|knee)/.test(bk)})}
    out.push({rk:roundK(),pts:PT.map(p=>ptB(p[0],p[1])),pelvis:JP[BI.pelvis].slice(),rows:m.pieces.map((_,i)=>pieceRows(i)),skip,touch:m.pieces.map(()=>0)});if(undo)undo()}
  return out}
function fitPieces(){FIT.off={};FIT.lift=0;const m=MOT;if(!FIT.on||!m)return;const fixed=m.pieces.map((p,i)=>i).filter(i=>!m.pieces[i].a);if(!fixed.length)return;
  // (only a body placed by what it rests on goes up: one standing on its feet stays on the floor, and the piece moves instead)
  const kinds=m.anchor&&typeof m.anchor.y=='number'?m.anchor.y:0,rest=kinds?(m.rest||[]).filter(i=>fixed.includes(i)):[];
  if(rest.length){let lift=0;for(const sh of fitShots())for(const i of rest){const c=(m.clear||[])[i]||0,box=m.pieces[i].s==1;
      PT.forEach((p,j)=>{if(!(p[3]&3)||p[3]&8)return;const d=p[2]*sh.rk-pieceNear(box,sh.rows[i],sh.pts[j])[0]-c;if(d>.01)lift=Math.max(lift,d+.003)})}
    FIT.lift=lift;
    // a seat or bench too high for these feet goes down with the body, as one sets it in a gym
    let low=0;const n=Math.min(m.frames,24);for(let s=0;s<n;s++){const undo=fitPoseAt(Math.floor(m.frames*s/n)),rk=roundK();
      for(const S of['L','R']){let g=Infinity;for(const k of['toe'+S,'heel'+S]){const t=touchNow(k);if(!t||t[1]<.99||t[0]!=1)continue;const v=fitMiss(k,rk);if(v!==null)g=Math.min(g,v/t[1])}if(g<Infinity)low=Math.max(low,g)}
      if(undo)undo()}
    if(low>.01){FIT.lift-=low;for(const i of rest)FIT.off[i]=[0,-low,0]}}
  // the rest moves away from the body along the line from the pelvis to it, as far as it must in every frame
  // (a bar or handle the hands hold, a platform the feet push stays: the limbs reach it)
  const held=new Set();for(const k in m.touch||{}){const v=m.touch[k];for(let f=0;f<v.length/4;f++)if(v[f*4]>=2)held.add(v[f*4]-2)}
  const others=fixed.filter(i=>!rest.includes(i)&&!held.has(i));if(!others.length)return;const shots=fitShots();
  for(const i of others){const box=m.pieces[i].s==1,c=(m.clear||[])[i]||0,r0=pieceRows(i);
    const depth=(t,d)=>{let w=0;for(const sh of shots){const r=sh.rows[i].slice();r[3]+=d[0]*t;r[7]+=d[1]*t;r[11]+=d[2]*t;
        PT.forEach((p,j)=>{if(sh.skip[i]&&sh.skip[i][j])return;w=Math.max(w,p[2]*sh.rk-pieceNear(box,r,sh.pts[j])[0]-c)})}return w};
    const d0=depth(0,[0,0,0]);if(d0<=.01)continue;
    // two ways out: along the line from the pelvis (a column, a handle beside it), or the way the body pushes into it (a backrest)
    const pel=[0,1,2].map(k=>shots.reduce((a,s)=>a+s.pelvis[k],0)/shots.length),v=[r0[3]-pel[0],r0[7]-pel[1],r0[11]-pel[2]],h=Math.hypot(v[0],v[2]);
    const radial=Math.abs(v[1])>1.2*h?[0,Math.sign(v[1]),0]:h<1e-6?[0,0,1]:[v[0]/h,0,v[2]/h],push=[0,0,0];
    for(const sh of shots)PT.forEach((p,j)=>{if(sh.skip[i]&&sh.skip[i][j])return;const q=sh.pts[j],[d,near]=pieceNear(box,sh.rows[i],q),e=p[2]*sh.rk-d-c;if(e<=0)return;
      const s0=d<0?-1:1;for(let k=0;k<3;k++)push[k]+=s0*(near[k]-q[k])*e});
    const pn=Math.hypot(...push),dirs=pn>1e-9?[radial,push.map(x=>x/pn)]:[radial];let best=0,bd=d0-.003,bdir=radial;
    for(const dir of dirs)for(let t=.01;t<=.3+1e-9;t+=.01){const d=depth(t,dir);if(d<bd-1e-4){bd=d;best=t;bdir=dir}if(d<=.005)break}
    if(best>0)FIT.off[i]=bdir.map(x=>x*best)}}
// for tools/fit_parity.js: a movement on a figure, fitted; the equipment's offsets, the lift and some joints' angles at some frames
FSN.fitProbe=c=>{FIT.on=!c.raw;setMotion(null);FSN.set({avatar:c.body});setMotion(c.motion);
  const ang=c.frames.map(f=>{motionPose(0,f/MOT.fps);return c.bones.flatMap(k=>{const a=BONES[BI[k]].a;return[a.x||0,a.y||0,a.z||0]})});
  const out={off:FIT.off,lift:FIT.lift,ang};setMotion(null);FIT.on=true;return out};
