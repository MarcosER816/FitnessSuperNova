/* ---------- fat and skin ----------
   One continuous mesh wraps the whole resting body: muscles and bones are poured into a distance field, gaps too narrow for skin
   to reach into are bridged, and a single surface is pulled out of it. Each point then rides on the bones and on the muscles
   nearest to it, so it follows any build and pose. Fat pushes that surface outwards; smoothing happens on the mesh itself. */
const OUT=new Float32Array(GW*NR*3),DEL=new Float32Array(GW*NR*4),FAT=new Float32Array(GW*NR*4),PROF=[0,.87,1,.87,0];
// the outermost point of every muscle at each node of its grid
function outer(o){for(const r of ROWS){const g0=r.i*GW*4,sg=r.sg;for(let v=0;v<NV;v++)for(let j=0;j<NU;j++){const g=g0+(v*NU+j)*4,a=g0+(v*NU+Math.max(j-1,0))*4,b=g0+(v*NU+Math.min(j+1,NU-1))*4,c=g0+(Math.max(v-1,0)*NU+j)*4,d=g0+(Math.min(v+1,NV-1)*NU+j)*4;
    const tx=GRID[b]-GRID[a],ty=GRID[b+1]-GRID[a+1],tz=GRID[b+2]-GRID[a+2],sx=GRID[d]-GRID[c],sy=GRID[d+1]-GRID[c+1],sz=GRID[d+2]-GRID[c+2];let nx=ty*sz-tz*sy,ny=tz*sx-tx*sz,nz=tx*sy-ty*sx;const l=GRID[g+3]*PROF[v]*sg/(Math.sqrt(nx*nx+ny*ny+nz*nz)||1),k=(g>>2)*3;o[k]=GRID[g]+nx*l;o[k+1]=GRID[g+1]+ny*l;o[k+2]=GRID[g+2]+nz*l}}}
// 1 = trunk and limbs, where skin bridges and smooths; 0 = face, hands and feet, which keep their own shape
let HSX=0; // whose head is being wrapped
const bodyness=(x,y,z)=>{x=Math.abs(x);if(y>1.5){const m=mix(1.575,1.665,sst(.0,-.035,z))-(HSX?.032*sst(.048,.062,z):0);return(1-sst(m-.03,m+.02,y))*(1-sst(.058,.066,x)*sst(1.622,1.636,y))}if(x>.24&&y<1)return 1-sst(-.022,.008,dot(sub([x,y,z],HW),HU));return y<.2?sst(.065,.115,y):1};
const legSide=p=>p[1]<.84?(p[0]>0?1:-1):0,armGap=(x,y)=>Math.abs(x)-.19-(1.415-y)*.228+.061,onArm=p=>p[1]<1.30&&p[1]>.6&&armGap(p[0],p[1])>0; // which side of the gap under the arm
// a plain field, for the fine face and the hair
function rawField(lo,hi,h,f){const nx=Math.ceil((hi[0]-lo[0])/h)+1,ny=Math.ceil((hi[1]-lo[1])/h)+1,nz=Math.ceil((hi[2]-lo[2])/h)+1,sy=nx,sz=nx*ny,F=new Float32Array(sz*nz).fill(.05),B=5,q=B*h*.5,R=q*1.7321;
  for(let k0=0;k0<nz;k0+=B)for(let j0=0;j0<ny;j0+=B)for(let i0=0;i0<nx;i0+=B){const d=f(lo[0]+i0*h+q,lo[1]+j0*h+q,lo[2]+k0*h+q);const far=d>R*1.5+.004,deep=d<-R*1.6-.012;if(far)continue;for(let k=k0;k<Math.min(k0+B,nz);k++)for(let j=j0;j<Math.min(j0+B,ny);j++)for(let i=i0;i<Math.min(i0+B,nx);i++)F[i+sy*j+sz*k]=deep?-.05:f(lo[0]+i*h,lo[1]+j*h,lo[2]+k*h)}
  return{F,nx,ny,nz}}
function skinField(lo,hi,h,balls,PR){
  const nx=Math.ceil((hi[0]-lo[0])/h)+1,ny=Math.ceil((hi[1]-lo[1])/h)+1,nz=Math.ceil((hi[2]-lo[2])/h)+1,N=nx*ny*nz,sy=nx,sz=nx*ny,F=new Float32Array(N).fill(.05),B=5,half=B*h*.5,diag=half*1.7321;
  for(let k0=0;k0<nz;k0+=B)for(let j0=0;j0<ny;j0+=B)for(let i0=0;i0<nx;i0+=B){const cx=lo[0]+i0*h+half,cy=lo[1]+j0*h+half,cz=lo[2]+k0*h+half,near=[];
    for(const o of PR){const c=o.bc;if(Math.hypot(cx-c[0],cy-c[1],cz-c[2])-o.bR-diag<o.k+.03)near.push(o)}if(!near.length)continue;const d=sdfL(near,cx,cy,cz);if(d>diag*1.3+.03)continue;const deep=d<-diag*1.6-.012;
    for(let k=k0;k<Math.min(k0+B,nz);k++)for(let j=j0;j<Math.min(j0+B,ny);j++)for(let i=i0;i<Math.min(i0+B,nx);i++)F[i+sy*j+sz*k]=deep?-.05:sdfL(near,lo[0]+i*h,lo[1]+j*h,lo[2]+k*h)}
  for(let b=0;b<balls.length;b+=4){const x=balls[b]-lo[0],y=balls[b+1]-lo[1],z=balls[b+2]-lo[2],r=balls[b+3],R=r+.025;if(x<-R||y<-R||z<-R||x>nx*h+R||y>ny*h+R||z>nz*h+R)continue;
    const i0=Math.max(0,Math.ceil((x-R)/h)),i1=Math.min(nx-1,Math.floor((x+R)/h)),j0=Math.max(0,Math.ceil((y-R)/h)),j1=Math.min(ny-1,Math.floor((y+R)/h)),k0=Math.max(0,Math.ceil((z-R)/h)),k1=Math.min(nz-1,Math.floor((z+R)/h));
    for(let k=k0;k<=k1;k++){const c=k*h-z;for(let j=j0;j<=j1;j++){const e=j*h-y,q=c*c+e*e;let o=i0+sy*j+sz*k;for(let i=i0;i<=i1;i++,o++){const a=i*h-x,d=Math.sqrt(q+a*a)-r;if(d<F[o])F[o]=d}}}}
  // the thighs stay two surfaces, and so do arm and flank
  const split=(x,y)=>y<.95?.0035-Math.abs(x)-Math.max(0,y-.828)*1.2:.0035-Math.abs(armGap(x,y))-Math.max(0,y-1.285)*1.2;
  for(let j=0;j<ny;j++){const y=lo[1]+j*h;if(y>1.30)break;if(y>.84&&y<1.05)continue;for(let i=0;i<nx;i++){const c=split(lo[0]+i*h,y);if(c>-.012)for(let k=0;k<nz;k++){const o=i+sy*j+sz*k;if(F[o]<c)F[o]=c}}}
  // roll a ball over the outside: wherever it cannot reach is filled
  const D=.0115,O=new Uint8Array(N),st=[];const push=o=>{if(!O[o]&&F[o]>=D){O[o]=1;st.push(o)}};
  for(let k=0;k<nz;k++)for(let j=0;j<ny;j++)for(let i=0;i<nx;i++)if(!i||!j||!k||i==nx-1||j==ny-1||k==nz-1)push(i+sy*j+sz*k);
  while(st.length){const o=st.pop(),i=o%nx,j=((o/nx)|0)%ny,k=(o/sz)|0;if(i)push(o-1);if(i<nx-1)push(o+1);if(j)push(o-sy);if(j<ny-1)push(o+sy);if(k)push(o-sz);if(k<nz-1)push(o+sz)}
  const C=new Float32Array(N).fill(-.02);for(let o=0;o<N;o++)if(O[o])C[o]=Math.min(F[o],.02);
  for(let o=0;o<N;o++){if(!O[o]||F[o]>D+1.75*h)continue;const f=F[o],m=Math.ceil((f+.004)/h),i=o%nx,j=((o/nx)|0)%ny,k=(o/sz)|0;
    for(let c=-m;c<=m;c++){if(k+c<0||k+c>=nz)continue;for(let b=-m;b<=m;b++){if(j+b<0||j+b>=ny)continue;for(let a=-m;a<=m;a++){if(i+a<0||i+a>=nx)continue;const q=o+a+b*sy+c*sz;if(O[q])continue;const v=f-Math.sqrt(a*a+b*b+c*c)*h;if(v>C[q])C[q]=v}}}}
  for(let o=0;o<N;o++)if(C[o]>F[o])C[o]=F[o];
  // soften by a few millimetres, the same amount on every grid
  const sg=.0036/h,m=Math.max(1,Math.ceil(sg*2.2)),w=[];for(let a=0;a<=m;a++)w.push(Math.exp(-a*a/(2*sg*sg)));const ws=w[0]+2*w.slice(1).reduce((a,b)=>a+b,0);let S=C.slice(),T=new Float32Array(N);
  for(const s of[1,sy,sz]){const n=s==1?nx:s==sy?ny:nz;for(let o=0;o<N;o++){const c=s==1?o%nx:s==sy?((o/nx)|0)%ny:(o/sz)|0;let v=S[o]*w[0];for(let a=1;a<=m;a++)v+=w[a]*(S[c>=a?o-a*s:o]+S[c+a<n?o+a*s:o]);T[o]=v/ws}[S,T]=[T,S]}
  for(let k=0;k<nz;k++)for(let j=0;j<ny;j++)for(let i=0;i<nx;i++){const o=i+sy*j+sz*k,x=lo[0]+i*h,y=lo[1]+j*h,b=bodyness(x,y,lo[2]+k*h);let v=mix(Math.min(F[o],.02),S[o],b);if(y<.84||y>1.05&&y<1.30)v=Math.max(v,split(x,y));S[o]=v}
  return{F:S,raw:F,nx,ny,nz}}
// surface nets, as quads, leaving out what belongs to the neighbouring mesh
function skinNets(G,lo,h,cut){const{F,nx,ny,nz}=G,sy=nx,sz=nx*ny,cube=new Int32Array(nx*ny*nz).fill(-1),V=[],Q=[],off=[0,1,sy,1+sy,sz,1+sz,sy+sz,1+sy+sz],v=new Float32Array(8),ED=[];for(let c=0;c<8;c++)for(const b of[1,2,4])if(!(c&b))ED.push([c,c|b]);
  for(let k=0;k<nz-1;k++)for(let j=0;j<ny-1;j++)for(let i=0;i<nx-1;i++){const b=i+j*sy+k*sz;let m=0;for(let c=0;c<8;c++){v[c]=F[b+off[c]];if(v[c]<0)m|=1<<c}if(m==0||m==255)continue;let x=0,y=0,z=0,n=0;
    for(const[a,e]of ED)if((v[a]<0)!=(v[e]<0)){const t=v[a]/(v[a]-v[e]);x+=(a&1)+t*((e&1)-(a&1));y+=(a>>1&1)+t*((e>>1&1)-(a>>1&1));z+=(a>>2&1)+t*((e>>2&1)-(a>>2&1));n++}
    const p=[lo[0]+(i+x/n)*h,lo[1]+(j+y/n)*h,lo[2]+(k+z/n)*h];if(cut(...p)>-.002)continue;cube[b]=V.length/3;V.push(...p)}
  const q=(a,b,c,d,s)=>{if(a<0||b<0||c<0||d<0)return;s?Q.push(a,b,c,d):Q.push(a,d,c,b)};
  for(let k=1;k<nz-1;k++)for(let j=1;j<ny-1;j++)for(let i=1;i<nx-1;i++){const b=i+j*sy+k*sz,s0=F[b]<0;if(s0!=(F[b+1]<0))q(cube[b-sy-sz],cube[b-sz],cube[b],cube[b-sy],s0);if(s0!=(F[b+sy]<0))q(cube[b-1-sz],cube[b-sz],cube[b],cube[b-1],!s0);if(s0!=(F[b+sz]<0))q(cube[b-1-sy],cube[b-sy],cube[b],cube[b-1],s0)}
  // keep the outside only
  const n=V.length/3,par=Int32Array.from({length:n},(_,i)=>i),find=a=>{while(par[a]!=a)a=par[a]=par[par[a]];return a};for(let i=0;i<Q.length;i+=4)for(let c=1;c<4;c++)par[find(Q[i+c])]=find(Q[i]);
  const cnt=new Int32Array(n);let best=0;for(let i=0;i<n;i++){const r=find(i);if(++cnt[r]>cnt[best])best=r}
  // a piece that encloses volume the same way as the body is outside (an ear); the opposite way is a pocket within
  const vol=new Float64Array(n);for(let i=0;i<Q.length;i+=4){const a=Q[i]*3,b=Q[i+1]*3,c=Q[i+2]*3,d=Q[i+3]*3,o=find(Q[i])*3,t=(p,q,r)=>{const x=k=>[V[k]-V[o],V[k+1]-V[o+1],V[k+2]-V[o+2]];return dot(x(p),cross(x(q),x(r)))};vol[o/3]+=t(a,b,c)+t(a,c,d)}
  const sgn=Math.sign(vol[best]),keep=r=>r==best||cnt[r]>60&&vol[r]*sgn>0;const id=new Int32Array(n).fill(-1),W=[],R=[];for(let i=0;i<n;i++)if(keep(find(i))){id[i]=W.length/3;W.push(V[i*3],V[i*3+1],V[i*3+2])}
  for(let i=0;i<Q.length;i+=4)if(id[Q[i]]>=0)for(let c=0;c<4;c++)R.push(id[Q[i+c]]);
  const at=(x,y,z)=>{const a=clamp((x-lo[0])/h,0,nx-1.001),b=clamp((y-lo[1])/h,0,ny-1.001),c=clamp((z-lo[2])/h,0,nz-1.001),i=a|0,j=b|0,k=c|0,u=a-i,w=b-j,t=c-k,o=i+j*sy+k*sz,l=(p,q,s)=>p+(q-p)*s;return l(l(l(F[o],F[o+1],u),l(F[o+sy],F[o+sy+1],u),w),l(l(F[o+sz],F[o+sz+1],u),l(F[o+sy+sz],F[o+sy+sz+1],u),w),t)};
  const Gp=[],ar=G.raw,a3=(x,y,z)=>{const a=clamp((x-lo[0])/h,0,nx-1.001),b=clamp((y-lo[1])/h,0,ny-1.001),c=clamp((z-lo[2])/h,0,nz-1.001),i=a|0,j=b|0,k=c|0,u=a-i,w=b-j,t=c-k,o=i+j*sy+k*sz,l=(p,q,s)=>p+(q-p)*s;return l(l(l(ar[o],ar[o+1],u),l(ar[o+sy],ar[o+sy+1],u),w),l(l(ar[o+sz],ar[o+sz+1],u),l(ar[o+sy+sz],ar[o+sy+sz+1],u),w),t)};if(ar)for(let i=0;i<W.length;i+=3)Gp.push(clamp(a3(W[i],W[i+1],W[i+2]),0,.012)); // how deep the gap is that the skin spans here
  const Nn=[],e=Math.max(h,.004);for(let i=0;i<W.length;i+=3){const x=W[i],y=W[i+1],z=W[i+2];Nn.push(...nrm([at(x+e,y,z)-at(x-e,y,z),at(x,y+e,z)-at(x,y-e,z),at(x,y,z+e)-at(x,y,z-e)]))}
  return{V:W,Q:R,N:Nn,Gp}}

// the bust: where a point lies in her round base, 0 in the middle and 1 at the rim; the base reaches further up than down
const bustUV=(x,y)=>{const v=y-1.312;return[(x-.084)/.068,v>0?v/.086:v/.060]};
// the female pelvis: widest at the top of the thigh rather than at the hip bone, with a soft run up to the waist
const hipAt=p=>-.0125*blob(p,[.165,.965,-.005],[.055,.060,.10])+.0065*blob(p,[.050,.862,.065],[.045,.035,.045])+.0080*blob(p,[.070,.945,.075],[.080,.028,.045])+.0055*blob(p,[.082,.866,.075],[.022,.040,.040]),hipFat=p=>.0150*blob(p,[.172,.790,-.010],[.055,.095,.09])+.0090*blob(p,[.130,1.060,-.01],[.06,.050,.11])+.0055*blob(p,[.150,.850,.05],[.035,.035,.045]);
// her armpit sits higher and the calf is fuller than on his resting body
const pitAt=(x,y,z)=>mix(.030,.048,sst(.0,-.05,z))*sst(.146,.168,x)*Math.exp(-(((x-.183)/.046)**2)-(((y-1.283)/.060)**2));
const legFat=p=>.0085*blob(p,[.112,.265,-.005],[.08,.080,.08]),legAt=p=>-.0035*blob(p,[.105,.430,0],[.08,.040,.08])-.0030*blob(p,[.115,.125,-.01],[.07,.030,.07]);
// where that relief shows: clearest on the belly, fainter where the fat is deep or bones lie close, not at all in the groin
const absAt=([x,y,z])=>z>.0?sst(.105,.075,x)*sst(.93,.99,y)*sst(1.27,1.23,y):0;
const relAt=p=>{const[x,y,z]=p,arm=onArm(p),ab=absAt(p);let m=arm?(y<1.08?.62:1):y>1.46?.45:y>1.02?.85:y>.80?mix(.50,.85,sst(.97,1.02,y)):y>.52?.80:y>.42?.50:.62;
  m=mix(m,1.12,ab);m*=1-Math.min(1,1.6*blob([x,y,z],[.0,.855,.045],[.075,.070,.085]))-.75*m*blob([x,y,z],[.165,.835,.03],[.05,.06,.06]);return m*(1-Math.min(1,1.4*blob([x,y,z],[0,.955,.10],[.028,.034,.07])))};
const SW=512,TXD=dataTex(9,GW,NR),TXF=dataTex(10,GW,NR),TXA=dataTex(11,GW,NR),ACD=new Float32Array(GW*NR*4),OUTS=['q0','q1'];
const SKH=`uniform sampler2D uNb;uniform highp sampler2DArray uT;out vec4 q0,q1;ivec2 tx(int i,int k){return ivec2((i%${SW})*2+k,i/${SW});}ivec3 ta(int i,int k){return ivec3(tx(i,k),0);}
 // average of the neighbours, and the normal of the fan they form
 vec3 ring(int i,vec3 p,out vec3 n){vec4 a=texelFetch(uNb,tx(i,0),0),b=texelFetch(uNb,tx(i,1),0);vec3 s=vec3(0.),f=vec3(0.),l=vec3(0.);n=vec3(0.);int c=0;for(int k=0;k<8;k++){float j=k<4?a[k]:b[k-4];if(j<0.)break;vec3 e=texelFetch(uT,ta(int(j+.5),0),0).xyz-p;if(k==0)f=e;else n+=cross(l,e);l=e;s+=e;c++;}n+=cross(l,f);return c>2?p+s/float(c):p;}`;
const pS0=program(`in vec4 aBr,aFf;uniform float uFem,uPush;uniform vec4 uBend2;uniform vec2 uBust;uniform vec3 uFc;uniform float uEv;in vec3 aP,aN;in vec3 aZ;in vec3 aE,aNs;in vec4 aJ,aW,aI,aI2,aG,aG2,aF;uniform sampler2D uB,uD,uF,uA;uniform vec2 uDf;uniform vec2 uPl;uniform float uFat;uniform vec4 uBend;out vec4 q0,q1;
 void main(){vec4 a=vec4(0.),b=vec4(0.),c=vec4(0.);for(int k=0;k<4;k++){int j=int(aJ[k]+.5);float w=aW[k];a+=w*texelFetch(uB,ivec2(0,j),0);b+=w*texelFetch(uB,ivec2(1,j),0);c+=w*texelFetch(uB,ivec2(2,j),0);}
 float A=0.;vec4 p=vec4(aP,1.),D=vec4(0.),F=vec4(0.);for(int k=0;k<4;k++){int i=int(aI[k]+.5),j=int(aI2[k]+.5);ivec2 ti=ivec2(i%${GW},i/${GW}),tj=ivec2(j%${GW},j/${GW});D+=aG[k]*texelFetch(uD,ti,0)+aG2[k]*texelFetch(uD,tj,0);F+=aG[k]*texelFetch(uF,ti,0)+aG2[k]*texelFetch(uF,tj,0);if(uDf.x>0.)A+=aG[k]*texelFetch(uA,ti,0).x+aG2[k]*texelFetch(uA,tj,0).x;}vec3 d=D.xyz;
 // thick fat rides on a smoothed body, so it spans the grooves between muscles
 float t=mix(uFat*max(0.,aF.x+uPl.x*aF.y+uPl.y*aF.z),uFc.x*aFf.x+uFc.y*aFf.y,uFem),k=smoothstep(.001,.015,t);k=max(k,uFem*uEv*mix(.30,.85,smoothstep(.26,.10,distance(vec2(abs(aP.x),aP.y),vec2(.09,.88)))));float bh=0.;vec3 bv=vec3(0.);
 // the breast is a ball resting on that base: the disc is wrapped around it, past the half where it is large, so its underside is round and not a shelf
 if(aBr.w>0.&&uBust.x>0.){float H=uBust.x,rr=length(aBr.xy),up=step(0.,aBr.y),r1=mix(rr,pow(rr,.94),up),T=2.*atan(H/.070),th=T*r1;vec2 rim=aBr.xy/max(rr,1e-4)*vec2(.068,mix(.060,.086,up));
  bh=H*(cos(th)-cos(T))/(1.-cos(T))*aBr.w;vec2 q=rim*(sin(th)/sin(T)-rr)*mix(1.,.45,up*smoothstep(0.,.6,aBr.y))*aBr.w;vec3 f=normalize(vec3(.22,.02,1.));bv=vec3(q,0.)+f*bh;float g=min(1.,bh/H*1.5);bv.y-=H*uBust.y*g*(2.-g);bv.x*=aBr.z;}
 // fat keeps its volume too: thinner over the peak of a flexed muscle, thicker where the muscle ends
 t*=1.-clamp(F.w*7.,-.08,.10);
 p.xyz=aP+aE*k+(aBr.w>0.?bv:aBr.xyz*uFem)+aNs*aFf.z*uFc.z*uFem;vec3 n=normalize(mix(aN,aNs,k));
 float fh=aZ.x*(aP.x>0.?uBend.x:uBend.y),fs=aZ.y*(aP.x>0.?uBend.z:uBend.w); // how sharply hip and shoulder are bent here
 // a raised arm slides the muscles of chest and back sideways under the skin: there they only push it out and do not drag it into a fold
 {float r=smoothstep(.0,.35,aP.x>0.?uBend.z:uBend.w)*mix(smoothstep(.96,1.10,aP.y),smoothstep(1.12,1.25,aP.y),smoothstep(.19,.23,abs(aP.x)))*smoothstep(1.50,1.45,aP.y);if(r>0.){vec3 m=normalize(vec3(dot(a.xyz,aNs),dot(b.xyz,aNs),dot(c.xyz,aNs)));d=mix(d,m*clamp(dot(d,m),mix(-.010,-.004,smoothstep(-.02,.03,aP.z)),uPush+max(0.,D.w)+.03*max(smoothstep(1.39,1.44,aP.y)*smoothstep(.11,.15,abs(aP.x)),smoothstep(.20,.24,abs(aP.x)))),r);}}
 {bool lf=aP.x>0.;vec3 h=vec3(abs(aP.x),aP.yz);float r=max((lf?uBend2.x:uBend2.y)*smoothstep(.255,.110,distance(h,vec3(${E0.map(v=>v.toFixed(3))}))),(lf?uBend2.z:uBend2.w)*smoothstep(.370,.150,distance(h,vec3(${K0.map(v=>v.toFixed(3))}))));if(r>0.){vec3 m=normalize(vec3(dot(a.xyz,aNs),dot(b.xyz,aNs),dot(c.xyz,aNs)));d=mix(d,m*clamp(dot(d,m),-.004,.009+uPush+max(0.,D.w)),r);}}
 // under a layer of fat the surface answers to the fat: it rides out on the swelling muscle in full, a moment later, slides along only partly, and swings
 float tf=t+uFem*(aFf.z*uFc.z+.006*uEv+bh),tk=smoothstep(.002,.014,tf);vec3 fm=normalize(vec3(dot(a.xyz,aNs),dot(b.xyz,aNs),dot(c.xyz,aNs)));float at=(1.-.45*smoothstep(.001,.015,t)*(1.-.8*uFem))*(1.-.25*uFem*aZ.x)*(1.-.9*fh)*(1.-.55*fs);
 vec3 e=d*at,en=fm*dot(e,fm);e=mix(e,en+(e-en)*.6,tk*(1.-uFem*.5))+fm*tk*(F.w-D.w*at*max(0.,1.-1.*fh))+F.xyz*smoothstep(.004,.030,tf)*1.3;
 // a flexed muscle goes hard and draws its shape on the skin, through the fat too. The relief is packed here in steps of 1/50 mm and laid on after the smoothing
 A=clamp(A,0.,1.);A=A*(1.8-.8*A);float R=clamp(mix(aFf.w,aZ.z,uDf.y)*uDf.x*A*(1.-.9*fh)*(1.-.5*fs)*(1.-uFem*smoothstep(1.5,1.1,length(vec2((abs(aP.x)-.084)/.068,(aP.y-1.312)/.078)))*step(.0,aP.z)*step(.001,uBust.x)),-.0098,.0098);
 q0=vec4(vec3(dot(a,p),dot(b,p),dot(c,p))+e,aF.w+2.*floor(15.*max(fh,fs*.8)+.5)+(uDf.x>0.?64.*floor(R*50000.+512.5):0.));q1=vec4(normalize(vec3(dot(a.xyz,n),dot(b.xyz,n),dot(c.xyz,n))),min(t,.9)+floor(bh*1000.+.5));gl_Position=vec4(0.);}`,`void main(){}`,OUTS);
const FATW=`float ft(float w){return fract(w);}float fb(float w){return floor(w)*.001;}float rl(float w){return (floor(w/64.)-512.)*.00002;}float lw(float w){return w-64.*floor(w/64.);}`; // fat thickness, and bust thickness in whole millimetres
const pS1=program(SKH+FATW+`uniform vec2 uK;uniform vec3 uSag;uniform float uOff;uniform int uStep;void main(){int i=gl_VertexID;q0=texelFetch(uT,ta(i,0),0);q1=texelFetch(uT,ta(i,1),0);vec3 n,m=ring(i,q0.xyz,n);
 if(uStep==2)q0.xyz+=q1.xyz*rl(q0.w);
 else if(uStep==0){float w=lw(q0.w),z=floor(w*.5),s=w-2.*z;q0.xyz=mix(q0.xyz,m,s*max(mix(uK.x,uK.y,smoothstep(0.,.012,ft(q1.w)+fb(q1.w)*.35)),z/15.*.95));}
 else{n=dot(n,n)>0.?normalize(n):q1.xyz;n=normalize(mix(q1.xyz,n,smoothstep(0.,.5,lw(q0.w)-2.*floor(lw(q0.w)*.5))*(1.-smoothstep(.001,.015,ft(q1.w)))));q0.xyz+=n*(uOff+ft(q1.w))+uSag*(ft(q1.w)+fb(q1.w)*.8);q1.xyz=n;}gl_Position=vec4(0.);}`,`void main(){}`,OUTS);
// the finished surface. Along its rim a head, hand or foot lies exactly on the body: aSi names the body's triangle under each point, aSb where in it
const pS3=program(SKH.replace('out vec4 q0,q1;','out vec4 o0,o1,o2;')+FATW+`in vec4 aSi;in vec2 aSb;void at(int i,out vec4 p,out vec4 m){vec4 a=texelFetch(uT,ta(i,0),0),b=texelFetch(uT,ta(i,1),0);a.w=lw(a.w);vec3 n,q=ring(i,a.xyz,n);n=dot(n,n)>0.?normalize(n):b.xyz;n=normalize(mix(b.xyz,n,smoothstep(0.,.5,a.w-2.*floor(a.w*.5))));p=vec4(a.xyz,ft(b.w)+fb(b.w));m=vec4(n,a.w);}
 void main(){at(gl_VertexID,o0,o1);if(aSi.w>0.){vec4 p0,p1,p2,m0,m1,m2;at(int(aSi.x+.5),p0,m0);at(int(aSi.y+.5),p1,m1);at(int(aSi.z+.5),p2,m2);float c=1.-aSb.x-aSb.y;o0=mix(o0,p0*aSb.x+p1*aSb.y+p2*c,aSi.w);o1.xyz=normalize(mix(o1.xyz,m0.xyz*aSb.x+m1.xyz*aSb.y+m2.xyz*c,aSi.w));}o2=vec4(0.);gl_Position=vec4(0.);}`,`void main(){}`,TFV);
const pSkin=program(`in vec4 a0,a1;in vec3 aQ;in vec4 aC;uniform mat4 uVP,uLVP;uniform vec3 uCam;uniform int uMode;uniform float uCut;out vec3 vW,vN,vQ;out vec4 vT;out vec4 vL;
 void main(){vW=a0.xyz;vN=a1.xyz;vQ=aQ;vT=vec4(a0.w,aC.xyw);vL=uLVP*vec4(a0.xyz+a1.xyz*.005,1.);gl_Position=uVP*vec4(a0.xyz+(uCut<5.?normalize(uCam-a0.xyz)*.012:uMode==2?normalize(uCam-a0.xyz)*mix(.004,.042,smoothstep(.0008,.005,a0.w)):vec3(0.)),1.);}`,
`in vec3 vW,vN,vQ;in vec4 vT;in vec4 vL;uniform vec3 uHair;uniform int uTis;
 float bust(vec2 q){float x=abs(q.x),v=q.y-1.312,u=(x-.084)/.068,w=v>0.?v/.086:v/.060;return 1.-u*u-w*w;}uniform sampler2D uAO,uSh;uniform int uMode;uniform vec2 uRes;uniform vec3 uCam,uL,uTone;uniform float uShOn,uA,uCut;out vec4 o;${NOISE}
 vec3 h3(vec3 p){p=fract(p*vec3(.1031,.1030,.0973));p+=dot(p,p.yxz+33.33);return fract((p.xxy+p.yxx)*p.zyx);}
 // fat lobules: distance to the nearest and second nearest cell centre
 vec3 lob(vec3 p){vec3 b=floor(p-.5);float a=9.,c=9.,id=0.;for(int i=0;i<8;i++){vec3 k=b+vec3(i&1,(i>>1)&1,i>>2),h=h3(k+400.),d=k+.15+.7*h-p;float l=dot(d,d);if(l<a){c=a;a=l;id=h.x;}else if(l<c)c=l;}return vec3(sqrt(a),sqrt(c),id);}
 float ggx(float nh,float r){float a=r*r,a2=a*a,d=nh*nh*(a2-1.)+1.;return a2/(3.14159*d*d);}
 vec3 aces(vec3 x){return clamp((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),0.,1.);}
 void main(){if(uTis==1?vQ.z<.02||bust(vQ.xy)<.02||vQ.x<uCut:vQ.x>uCut)discard;vec3 N=normalize(vN),V=normalize(uCam-vW),L=normalize(uL);if(!gl_FrontFacing){if(uMode!=1||uCut>5.)discard;o=vec4(vec3(.10,.045,.035)*uA,uA);return;}float nv=max(dot(N,V),1e-3);
 if(uMode==0){float a=(pow(1.-nv,2.2)*.85+.05)*uA;o=vec4(vec3(.72,.86,1.)*a,a);return;}
 float sh=1.;if(uShOn>.5){vec3 s=vL.xyz/vL.w*.5+.5;float a=h2(gl_FragCoord.xy)*6.283;sh=0.;for(int i=0;i<16;i++){float r=sqrt((float(i)+.5)/16.)*4.,t=float(i)*2.39996+a;sh+=s.z-.0014>texture(uSh,s.xy+vec2(cos(t),sin(t))*r/2048.).r?0.:1.;}sh/=16.;}
 float ao=texture(uAO,gl_FragCoord.xy/uRes).r,rg=.55,wet=1.,al=1.,t=vT.x;vec3 Q=vQ*7.8,base;
 float hair=uMode==1?step(.5,vT.z):0.;

 if(uMode==1){base=uTone*(.95+.07*vn(Q.xy*11.+Q.z*9.)+.05*vn(Q.xy*54.+Q.z*40.));base=mix(base,base*vec3(1.08,.86,.80),vT.y);
  if(hair>.5){vec3 k=vQ-vec3(0.,1.668,-.126);float kr=length(k.xy),px=max(length(dFdx(vQ)),length(dFdy(vQ))),kn=smoothstep(.040,.034,length(k*vec3(1.,1.07,1.3))),a=atan(k.x,k.y+.02*smoothstep(.02,-.1,vQ.z)),t=mix(a*150.,kr*1500.-atan(k.y,k.x)*5.+4.*sin(atan(k.y,k.x)*3.),kn),v=vn(vec2(t,3.))*.6+vn(vec2(t*.23,9.))*.4,f=smoothstep(.0022,.0005,px);
   float ln=smoothstep(-.001,.007,vQ.y-(vQ.z>.02?mix(1.690,1.744,smoothstep(.026,.078,vQ.z)):1.));base=uHair*(.80+.40*mix(.5,v,f))*mix(1.,.8,kn);base=mix(uTone*.55+base*.5,base,max(ln,.25));float hh=(v-.5)*.0006*f;vec3 gx=dFdx(vW),gy=dFdy(vW),r1=cross(gy,N),r2=cross(N,gx);float dt=dot(gx,r1);N=normalize(abs(dt)*N-sign(dt)*(dFdx(hh)*r1+dFdy(hh)*r2)*.8);rg=.38;wet=1.5;}
} // hands, feet and face are a little redder
 else{float px=max(length(dFdx(vW)),length(dFdy(vW)))*1000.;vec3 A=lob(Q*9.),B=lob(Q*26.);float kb=smoothstep(3.2,1.1,px),ka=smoothstep(9.,3.5,px),ea=smoothstep(0.,.32,A.y-A.x),eb=smoothstep(0.,.35,B.y-B.x);
  base=mix(vec3(.50,.255,.050),vec3(.66,.42,.115),.35+.4*A.z);base*=mix(1.,.62+.38*ea,ka);base*=mix(1.,.70+.30*eb+.18*(B.z-.5),kb);base=mix(base,vec3(.36,.075,.035),(1.-eb)*.22*kb);
  float hh=((1.-A.x)*.9*ka+(1.-B.x)*.45*kb)*.0016;vec3 gx=dFdx(vW),gy=dFdy(vW),r1=cross(gy,N),r2=cross(N,gx);float dt=dot(gx,r1);N=normalize(abs(dt)*N-sign(dt)*(dFdx(hh)*r1+dFdy(hh)*r2)*min(1.,t/.004)); // lobules swell a little
  if(uTis==1)t=max(t,.004);al=(uTis==1?smoothstep(.02,.16,bust(vQ.xy)):1.)*smoothstep(.0009,.0032,t+(vn(Q.xy*24.+Q.z*17.)-.5)*.0014);base=mix(mix(vec3(.42,.14,.06),base,.55),base,smoothstep(.002,.009,t));rg=.42;wet=1.7;}
 float nl=dot(N,L);vec3 df=max((vec3(nl)+vec3(.34,.16,.12))/vec3(1.34,1.16,1.12),0.);vec3 H=normalize(L+V);float nh=max(dot(N,H),0.),fr=.04+.96*pow(1.-max(dot(V,H),0.),5.);
 vec3 key=vec3(2.45,2.2,1.95)*sh,amb=mix(vec3(.10,.07,.06),vec3(.28,.30,.36),N.y*.5+.5)*mix(vec3(ao),vec3(1.),vec3(.10,.035,.02)),K2=normalize(vec3(-L.x,.25,-L.z)),Fl=normalize(cross(vec3(0,1,0),V)*.8*-sign(dot(cross(vec3(0,1,0),V),L))+V*.5+vec3(0,.2,0));
 float rim=pow(clamp(dot(N,K2)*.5+.5,0.,1.),3.)*pow(1.-nv,2.4);
 vec3 c=base*(df*key*mix(.7,1.,ao)+amb+max(dot(N,Fl),0.)*vec3(.16,.19,.25)*ao)+(ggx(nh,rg)*.5+ggx(nh,.36)*.10)*wet*fr*max(nl,0.)*key+rim*vec3(.62,.74,1.)*ao*(.12+base)*.7;
 float a=al*uA;if(a<.01)discard;o=vec4(pow(aces(c*.92),vec3(1./2.2))*a,a);}`);

async function skinData(core){
  // the resting, average body
  const keepM=build.mass,keepS=build.fem,keepF={...build.fr},keepR={...build.reg},A=BONES.map(b=>b.a);for(const k in FRAME)build.fr[k]=FRAME[k][3];for(const k in REG)build.reg[k]=0;build.mass=50;build.fem=0;BONES.forEach(b=>{b.a={x:0,y:0,z:0};b.bend=0});ACTV.fill(0);for(const r of ROWS)r.act=undefined;
  rebase();restWidths();armOut=legIn=0;solveFK();solveFibers();buildGrid();outer(OUT);const O0=OUT.slice();
  const balls=[];for(const r of ROWS){const g=r.i*GW*4,c=(v,j,k)=>GRID[g+(v*NU+j)*4+k],ni=Math.ceil(r.L0/.0045),nv=Math.max(3,Math.ceil(r.wm*2/.0045)),pw=r.sheet?3:2.15,bd=(r.d.bands||[]).filter(Boolean);
    for(let i=0;i<=ni;i++){const u=i/ni,fu=u*(NU-1),j=Math.min(fu|0,NU-2),a=fu-j,cu=Math.min(u,1-u)/.035;let m=cu>=1?1:Math.sqrt(Math.max(0,1-(1-cu)**2));for(const b of bd)m*=1-.85*Math.exp(-(((u-b)/.021)**2));
      for(let q=0;q<=nv;q++){const v=q/nv,fv=v*(NV-1),w=Math.min(fv|0,NV-2),b=fv-w,X=Math.abs(v*2-1),e=[0,1,2,3].map(k=>mix(mix(c(w,j,k),c(w,j+1,k),a),mix(c(w+1,j,k),c(w+1,j+1,k),a),b)),h=e[3]*m*Math.pow(Math.max(0,1-Math.pow(X,pw)),1/pw);if(h>.0004)balls.push(e[0],e[1],e[2],h)}}}
  const handA=(x,y,z)=>dot(sub([Math.abs(x),y,z],HW),HU),P=[],N=[],Q=[],S=[],GAP=[],EDGE=[],KD=[],BD=[],RI=[],rg=[0,0,0,0],PS=[PR.filter(o=>!o.sx),prOf(1),prOf(2)],HER=PR.filter(o=>o.sx==2),hc=(x,y,z)=>1.522-y+Math.max(0,-z)*.6-.024*sst(-.005,.035,z),fw=(x,y,z)=>Math.max(Math.abs(x)-.054,1.588-y,y-1.699,.046-z);
  // kinds: 0 shared body, 1 his head, 2 hers, 3 the window of her face with a finer mesh, 4 her hair
  for(const[kd,t,lo,hi,h,cut]of[[1,'wrapping the head',[-.11,1.465,-.15],[.11,1.82,.15],.0036,hc],
    [0,'wrapping the body',[-.42,.02,-.21],[.42,1.63,.19],.006,(x,y,z)=>Math.max(Math.abs(x)>.25&&y<.95?handA(x,y,z)-.012:-1,Math.abs(x)<.25&&y<.2?.062-y:-1,y>1.45?y-1.557-Math.max(0,-z)*.6+.024*sst(-.005,.035,z):-1)],
    [0,'wrapping the hands',[.25,.60,-.07],[.45,.91,.11],.0030,(x,y,z)=>-handA(x,y,z)-.008],[0,'wrapping the hands',[-.45,.60,-.07],[-.25,.91,.11],.0030,(x,y,z)=>-handA(x,y,z)-.008],
    [0,'wrapping the feet',[.05,-.02,-.10],[.21,.10,.235],.0033,(x,y,z)=>y-.078],[0,'wrapping the feet',[-.21,-.02,-.10],[-.05,.10,.235],.0033,(x,y,z)=>y-.078],
    [2,'wrapping the face',[-.11,1.465,-.15],[.11,1.82,.15],.0030,(x,y,z)=>Math.max(hc(x,y,z),-fw(x,y,z)-.013)],[3,'wrapping the face',[-.058,1.584,.042],[.058,1.703,.125],.0016,fw],[4,'combing the hair',[-.10,1.585,-.168],[.10,1.815,.10],.0032,()=>-1]]){
    prog(t);await tick();HSX=kd==1?1:kd==0?0:2;const m=skinNets(kd==3?rawField(lo,hi,h,HD.skin):kd==4?rawField(lo,hi,h,HD.hair):skinField(lo,hi,h,balls,PS[HSX]),lo,h,cut),b=P.length/3;for(let i=0;i<m.V.length;i+=3){GAP.push(m.Gp[i/3]||0);const x=m.V[i],y=m.V[i+1],z=m.V[i+2],bd=kd>2?0:bodyness(x,y,z);KD.push(kd);RI.push(kd?kd:t.includes('body')?0:t.includes('hands')?5:6);BD.push(bd);EDGE.push(kd>2?1:kd==2?-hc(x,y,z):-cut(x,y,z));S.push(kd>2?0:bd*sst(.002,.014,kd==2?-hc(x,y,z):-cut(x,y,z)));
      if((kd==2||kd==3)&&bd<.999){const w=1-bd,g=gradL(HER,x,y,z,kd==3?.0005:.0015);for(let k=0;k<3;k++)m.N[i+k]=mix(m.N[i+k],g[k],w)}}for(const v of m.V)P.push(v);for(const v of m.N)N.push(v);for(const k of m.Q)Q.push(k+b)}
  prog('attaching the skin');await tick();
  const n=P.length/3,NB4=new Float32Array(Math.ceil(n/SW)*SW*8).fill(-1);
  {const K=12,fr=new Int32Array(n*K),to=new Int32Array(n*K),ct=new Uint8Array(n);let flip=0;for(let i=0;i<Q.length;i+=4){for(let c=0;c<4;c++){const v=Q[i+c],k=ct[v];if(k<K){fr[v*K+k]=Q[i+((c+1)&3)];to[v*K+k]=Q[i+((c+3)&3)];ct[v]=k+1}}
      if(i<4000){const v=k=>{const a=Q[i+k]*3;return[P[a],P[a+1],P[a+2]]},g=cross(sub(v(1),v(0)),sub(v(2),v(0))),a=Q[i]*3;flip+=dot(g,[N[a],N[a+1],N[a+2]])}}
    const out=flip>0,A=out?fr:to,B=out?to:fr,r=[];for(let i=0;i<n;i++){const o=i*K,m=ct[i];let s=-1;for(let k=0;k<m;k++){let hit=false;for(let l=0;l<m;l++)if(B[o+l]==A[o+k]){hit=true;break}if(!hit)s=A[o+k]}const open=s>=0;if(!open)s=A[o];r.length=0;let c=s;
      while(r.length<8){r.push(c);let nx=-1;for(let k=0;k<m;k++)if(A[o+k]==c){nx=B[o+k];break}if(nx<0||nx==s||r.includes(nx))break;c=nx}
      if(open&&S[i]>.25)for(let k=0;k<m;k++)if(!r.includes(A[o+k])&&r.length<8)r.push(A[o+k]); // a pinched point inside the mesh still relaxes with all its neighbours
      if(r.length<3||open&&S[i]<=.25)S[i]=0;for(let k=0;k<r.length;k++)NB4[i*8+k]=r[k]}
    if(!out)for(let i=0;i<Q.length;i+=4){const t=Q[i+1];Q[i+1]=Q[i+3];Q[i+3]=t}}
  // the smoothed body: relax the mesh, then give back the volume that relaxing takes away
  const relax=(X,c,its,l)=>{let A=X,B=new Float32Array(X.length);for(let t=0;t<its;t++){for(let i=0;i<n;i++){const w=S[i]*l;if(!w){for(let k=0;k<c;k++)B[i*c+k]=A[i*c+k];continue}let m=0;for(let k=0;k<c;k++)B[i*c+k]=0;for(let q=0;q<8;q++){const j=NB4[i*8+q];if(j<0)break;m++;for(let k=0;k<c;k++)B[i*c+k]+=A[j*c+k]}for(let k=0;k<c;k++)B[i*c+k]=A[i*c+k]*(1-w)+B[i*c+k]/m*w}[A,B]=[B,A]}return A};
  const aE=new Float32Array(n*3),aNs=new Float32Array(n*3);let REL,RES;{
    const R=relax(Float32Array.from(P),3,55,.95),fan=new Float32Array(N);for(let i=0;i<n;i++){if(!S[i])continue;let x=0,y=0,z=0,m=0;while(m<8&&NB4[i*8+m]>=0)m++;for(let q=0;q<m;q++){const a=NB4[i*8+q]*3,b=NB4[i*8+(q+1)%m]*3,ax=R[a]-R[i*3],ay=R[a+1]-R[i*3+1],az=R[a+2]-R[i*3+2],bx=R[b]-R[i*3],by=R[b+1]-R[i*3+1],bz=R[b+2]-R[i*3+2];x+=ay*bz-az*by;y+=az*bx-ax*bz;z+=ax*by-ay*bx}const l=Math.hypot(x,y,z)||1,w=S[i];fan[i*3]=mix(N[i*3],x/l,w);fan[i*3+1]=mix(N[i*3+1],y/l,w);fan[i*3+2]=mix(N[i*3+2],z/l,w)}
    const M=relax(fan,3,25,.85),D=new Float32Array(n);for(let i=0;i<n;i++){const l=Math.hypot(M[i*3],M[i*3+1],M[i*3+2])||1;for(let k=0;k<3;k++)aNs[i*3+k]=M[i*3+k]/l;D[i]=(P[i*3]-R[i*3])*aNs[i*3]+(P[i*3+1]-R[i*3+1])*aNs[i*3+1]+(P[i*3+2]-R[i*3+2])*aNs[i*3+2]}
    const V=relax(D,1,55,.95);for(let i=0;i<n;i++)for(let k=0;k<3;k++)aE[i*3+k]=R[i*3+k]+aNs[i*3+k]*V[i]-P[i*3+k];
    // the relief a hard muscle draws on the skin: bellies up, the grooves between them down, nothing broader than a muscle
    const H=new Float32Array(n);for(let i=0;i<n;i++)H[i]=S[i]?-Math.min(GAP[i],mix(.012,.0045,absAt([Math.abs(P[i*3]),P[i*3+1],P[i*3+2]])))-(aE[i*3]*aNs[i*3]+aE[i*3+1]*aNs[i*3+1]+aE[i*3+2]*aNs[i*3+2]):0;for(let k=0;k<4;k++){const M=relax(H.slice(),1,3,.95);for(let i=0;i<n;i++)H[i]=clamp(H[i],M[i]-.0006,M[i]+.0010)} // no pits: a point may not stand out from those around it
    const L=relax(H.slice(),1,60,.95),cut=(its,m)=>relax(H.slice(),1,its,.8).map((v,i)=>S[i]*relAt([Math.abs(P[i*3]),P[i*3+1],P[i*3+2]])*m*Math.tanh((v-L[i])/m));REL=cut(2,.0048);RES=cut(5,.0052);const B=cut(3,.0060);for(let i=0;i<n;i++){const a=absAt([Math.abs(P[i*3]),P[i*3+1],P[i*3+2]]);if(a)RES[i]=mix(RES[i],B[i]*1.35,a)}}
  // what each point rides on: bone weights and nearby muscle points
  const pP=[],pA=[],pJ=[],pW=[],pG=[],put=(x,y,z,a,J,W,o)=>{const p=[x,y,z];pP.push(x,y,z);pA.push(a);pJ.push(J[o],J[o+1],J[o+2],J[o+3]);pW.push(W[o],W[o+1],W[o+2],W[o+3]);pG.push(legSide(p)*2+(onArm(p)?1:0))};
  for(const f of FIB){const r=f.r,vs=r.sheet?[f.v]:[1,2,3];for(const v of vs)for(let j=0;j<NU;j++){const a=r.i*GW+v*NU+j;put(O0[a*3],O0[a*3+1],O0[a*3+2],a,WI,WW,(f.n0+j)*4)}}
  for(let i=0;i<core.aP.length/3;i++){const x=core.aP[i*3],y=core.aP[i*3+1],z=core.aP[i*3+2];if(i%(bodyness(x,y,z)>.5?7:3)==0)put(x,y,z,-1,core.aJ,core.aW,i*4)}
  // sorted into cells for quick lookup
  const C=.017,X0=-.5,Y0=-.05,Z0=-.25,CX=60,CY=116,CZ=32,cell=(x,y,z)=>clamp((x-X0)/C|0,0,CX-1)+CX*(clamp((y-Y0)/C|0,0,CY-1)+CY*clamp((z-Z0)/C|0,0,CZ-1)),NPt=pA.length,st=new Int32Array(CX*CY*CZ+1),ord=new Int32Array(NPt),cl=new Int32Array(NPt);
  for(let i=0;i<NPt;i++){cl[i]=cell(pP[i*3],pP[i*3+1],pP[i*3+2]);st[cl[i]+1]++}for(let i=0;i<CX*CY*CZ;i++)st[i+1]+=st[i];{const f=st.slice();for(let i=0;i<NPt;i++)ord[f[cl[i]]++]=i}
  const qP=new Float32Array(NPt*3),qA=new Int32Array(NPt),qJ=new Uint8Array(NPt*4),qW=new Float32Array(NPt*4),qG=new Int8Array(NPt);for(let i=0;i<NPt;i++){const o=ord[i];qA[i]=pA[o];qG[i]=pG[o];for(let k=0;k<3;k++)qP[i*3+k]=pP[o*3+k];for(let k=0;k<4;k++){qJ[i*4+k]=pJ[o*4+k];qW[i*4+k]=pW[o*4+k]}}
  const acc=new Float32Array(NB),near=[],aJ=new Float32Array(n*4),aW=new Float32Array(n*4);
  // blends the bones of nearby points into J, W and, given a normal, collects the muscle points lying just under the skin
  const gather=(x,y,z,b,nn,J,W,o)=>{const wide=y>.74&&y<1.5&&Math.abs(x)<.235,s=mix(.0042,wide?.021:.013,b),is=1/(2*s*s),p=[x,y,z],g=legSide(p),r=onArm(p)?1:0,ix=(x-X0)/C|0,iy=(y-Y0)/C|0,iz=(z-Z0)/C|0,T=[];near.length=0;
    for(let q=wide&&b>.5?3:nn||b>.5?2:1;;q=5){for(let k=Math.max(0,iz-q);k<=Math.min(CZ-1,iz+q);k++)for(let j=Math.max(0,iy-q);j<=Math.min(CY-1,iy+q);j++){const c=CX*(j+CY*k);for(let i=st[c+Math.max(0,ix-q)],e=st[c+Math.min(CX-1,ix+q)+1];i<e;i++){
          const G=qG[i],gs=G>1?1:G<-1?-1:0;if(g&&gs&&g!=gs||y<1.27&&r!=(G&1))continue;const dx=qP[i*3]-x,dy=qP[i*3+1]-y,dz=qP[i*3+2]-z,d=dx*dx+dy*dy+dz*dz;if(d*is<16||q>3){const w=Math.exp(-d*is)+1e-12;for(let k=0;k<4;k++){const v=qW[i*4+k]*w;if(v){const m=qJ[i*4+k];if(!acc[m])T.push(m);acc[m]+=v}}}
          if(nn&&qA[i]>=0&&d<.0026){const h=dx*nn[0]+dy*nn[1]+dz*nn[2],w=Math.exp(-(d-h*h)*1700-h*h*16000);if(w>.004)near.push([qA[i],w])}}}if(T.length||q>4)break}
    for(const L of['L','R']){const u=BI['shoulder'+L],m=acc[u];if(m&&y>1.11){const k=1-sst(1.42,1.13,y),e=BI['swing'+L],e2=BI['swinh'+L];if(k>0){if(!acc[e])T.push(e);if(!acc[e2])T.push(e2);acc[e]+=m*Math.max(0,2*k-1)+1e-9;acc[e2]+=m*(1-Math.abs(2*k-1));acc[u]=m*Math.max(0,1-2*k)+1e-9}}} // turning the arm spreads along its length
    T.sort((a,b)=>acc[b]-acc[a]);let t=0;for(let k=0;k<4&&k<T.length;k++)t+=acc[T[k]];for(let k=0;k<4;k++){J[o+k]=k<T.length?T[k]:0;W[o+k]=k<T.length?acc[T[k]]/t:0}for(const m of T)acc[m]=0};
  const aI=new Float32Array(n*8),aG=new Float32Array(n*8),aF=new Float32Array(n*4),aBr=new Float32Array(n*4),aFf=new Float32Array(n*4),aZ=new Float32Array(n*3),aC=new Float32Array(n*4);
  for(let i=0;i<n;i++){const x=P[i*3],y=P[i*3+1],z=P[i*3+2],b=BD[i],kd=KD[i];if(kd==4){aJ[i*4]=BI.head;aW[i*4]=1;aC[i*4+1]=1;continue}const f=fatAt([x,y,z]);if(kd!=1)aFf.set(fatFem([x,y,z]),i*4);gather(x,y,z,b,b>0?[N[i*3],N[i*3+1],N[i*3+2]]:null,aJ,aW,i*4);aF.set([f[0],f[1],f[2],S[i]],i*4);aC[i*4]=kd>1?0:1-b;aC[i*4+3]=kd>1?1:0;if(b>.5&&!onArm([x,y,z])&&y>1.16&&y<1.42){const[u,w]=bustUV(Math.abs(x),y),h=Math.hypot(u,w)<1?sst(-.05,.35,N[i*3+2]):0;if(h>0)aBr.set([u,w,Math.sign(x),h],i*4)}
    if(b>.5&&y>1.16&&y<1.42&&!aBr[i*4+3]){aBr[i*4+1]=pitAt(Math.abs(x),y,z)}
    if(b>.5&&!onArm([x,y,z])&&y>.10&&y<1.16){const m=[Math.abs(x),y,z],h=y>.6?hipAt(m):legAt(m);aFf[i*4+2]=y>.6?hipFat(m):legFat(m);for(let k=0;k<3;k++)aBr[i*4+k]=aNs[i*3+k]*h}
    {const m=[Math.abs(x),y,z];aZ[i*3]=Math.min(1,1.5*blob(m,[.125,.905,.01],[.085,.085,.10]));aZ[i*3+1]=Math.min(1,1.2*blob(m,[.195,1.36,-.01],[.075,.09,.09])+1.5*blob(m,[.228,1.26,-.02],[.07,.10,.09])*(armGap(x,y)>-.02?1:0)+1.1*blob(m,[.085,1.25,.09],[.10,.055,.06]))}
    aFf[i*4+3]=REL[i]*b;aZ[i*3+2]=RES[i]*b;near.sort((a,b)=>b[1]-a[1]);let W=0;const m=Math.min(8,near.length);for(let k=0;k<m;k++)W+=near[k][1];for(let k=0;k<m;k++){aI[i*8+k]=near[k][0];aG[i*8+k]=near[k][1]/Math.max(W,.3)*b}if(i%20000==0)await tick()}
  // pelvis hands over to thigh gradually, so a deep squat folds softly instead of overlapping
  {const pv=BI.pelvis,hp=i=>BI[P[i*3]>0?'hipL':'hipR'],get=(i,b)=>{let v=0;for(let k=0;k<4;k++)if(aJ[i*4+k]==b)v+=aW[i*4+k];return v},U=new Float32Array(n),M=new Float32Array(n);
    for(let i=0;i<n;i++){const a=get(i,pv),b=get(i,hp(i));M[i]=a+b;U[i]=a+b>.05?b/(a+b):P[i*3+1]<.9?1:0}const V=relax(U,1,110,.95);
    for(let i=0;i<n;i++){if(M[i]<.05||P[i*3+1]<.6||P[i*3+1]>1.1)continue;const L=[];for(let k=0;k<4;k++){const b=aJ[i*4+k],w=aW[i*4+k];if(w&&b!=pv&&b!=hp(i))L.push([b,w])}L.push([pv,M[i]*(1-V[i])],[hp(i),M[i]*V[i]]);L.sort((a,b)=>b[1]-a[1]);let t=0;for(let k=0;k<4&&k<L.length;k++)t+=L[k][1];for(let k=0;k<4;k++){aJ[i*4+k]=k<L.length?L[k][0]:0;aW[i*4+k]=k<L.length?L[k][1]/t:0}}}
  // the skin of the back slides over the shoulder blade: it follows the blade only partly, and less and less towards its lower tip
  {const sp=['chest','t2','t3','l3'].map(k=>BI[k]),sb=i=>BI[P[i*3]>0?'scapL':'scapR'],U=new Float32Array(n),M=new Float32Array(n);
    for(let i=0;i<n;i++){let a=0,b=0;for(let k=0;k<4;k++){const w=aW[i*4+k],j=aJ[i*4+k];if(j==sb(i))b+=w;else if(sp.includes(j))a+=w}M[i]=a+b;const y=P[i*3+1];U[i]=a+b>.05?b/(a+b)*mix(.30,1,sst(1.33,1.46,y)):0}const V=relax(U,1,200,.95);
    for(let i=0;i<n;i++){const y=P[i*3+1],h=M[i]<.05||onArm([P[i*3],y,P[i*3+2]])?0:sst(.02,-.03,P[i*3+2])*sst(1.10,1.16,y)*sst(1.50,1.46,y);if(!h)continue;const g=sb(i),L=[];let a=0,b=0;for(let k=0;k<4;k++){const j=aJ[i*4+k],w=aW[i*4+k];if(j==g)b+=w;else if(sp.includes(j))a+=w}
      const u=mix(b/(a+b),V[i],h);if(a>1e-4)for(let k=0;k<4;k++){const j=aJ[i*4+k],w=aW[i*4+k];if(w&&j!=g)L.push([j,sp.includes(j)?w*M[i]*(1-u)/a:w])}else{for(let k=0;k<4;k++){const j=aJ[i*4+k],w=aW[i*4+k];if(w&&j!=g)L.push([j,w])}L.push([BI[y>1.36?'t3':'t2'],M[i]*(1-u)])}L.push([g,M[i]*u]);
      L.sort((a,b)=>b[1]-a[1]);let t=0;for(let k=0;k<4&&k<L.length;k++)t+=L[k][1];for(let k=0;k<4;k++){aJ[i*4+k]=k<L.length?L[k][0]:0;aW[i*4+k]=k<L.length?L[k][1]/t:0}}}
  // the flank takes over from the arm gradually below the armpit
  {const sp=['chest','t2','t3','l3'].map(k=>BI[k]),U=new Float32Array(n),M=new Float32Array(n),ar=i=>P[i*3]>0?[BI.swingL,BI.swinhL,BI.shoulderL]:[BI.swingR,BI.swinhR,BI.shoulderR];
    for(let i=0;i<n;i++){const A=ar(i);let a=0,b=0;for(let k=0;k<4;k++){const w=aW[i*4+k],j=aJ[i*4+k];if(A.includes(j))b+=w;else if(sp.includes(j))a+=w}M[i]=a+b;U[i]=a+b>.05?b/(a+b):0}const V=relax(U,1,120,.95);
    for(let i=0;i<n;i++){const p=[P[i*3],P[i*3+1],P[i*3+2]],y=p[1],h=M[i]<.05||onArm(p)?0:sst(.10,.14,Math.abs(p[0]))*sst(1.08,1.14,y)*sst(1.36,1.30,y);if(!h)continue;const A=ar(i),L=[];let a=0,b=0;for(let k=0;k<4;k++){const j=aJ[i*4+k],w=aW[i*4+k];if(A.includes(j))b+=w;else if(sp.includes(j))a+=w}if(a<1e-3)continue;
      const u=mix(b/(a+b),V[i],h);for(let k=0;k<4;k++){const j=aJ[i*4+k],w=aW[i*4+k];if(w&&!A.includes(j))L.push([j,sp.includes(j)?w*M[i]*(1-u)/a:w])}L.push([A[0],M[i]*u]);
      L.sort((a,b)=>b[1]-a[1]);let t=0;for(let k=0;k<4&&k<L.length;k++)t+=L[k][1];for(let k=0;k<4;k++){aJ[i*4+k]=k<L.length?L[k][0]:0;aW[i*4+k]=k<L.length?L[k][1]/t:0}}}
  // the cap of the shoulder: arm and trunk share a wider band there, so a raised arm grows out of the trunk
  {const U=new Float32Array(n),ar=i=>P[i*3]>0?[BI.swingL,BI.swinhL,BI.shoulderL]:[BI.swingR,BI.swinhR,BI.shoulderR];for(let i=0;i<n;i++){const A=ar(i);let b=0;for(let k=0;k<4;k++)if(A.includes(aJ[i*4+k]))b+=aW[i*4+k];U[i]=b}const V=relax(U,1,320,.95);
    for(let i=0;i<n;i++){const y=P[i*3+1],h=sst(1.31,1.37,y)*sst(1.53,1.49,y)*sst(.07,.11,Math.abs(P[i*3]));if(!h||Math.abs(V[i]-U[i])<1e-3)continue;const A=ar(i),u=mix(U[i],V[i],h),L=[];if(U[i]>.999)L.push([BI[P[i*3]>0?'scapL':'scapR'],1-u]);if(U[i]<.001)L.push([A[0],u]);
      for(let k=0;k<4;k++){const j=aJ[i*4+k],w=aW[i*4+k];if(w)L.push([j,A.includes(j)?w*u/Math.max(U[i],1e-6):w*(1-u)/Math.max(1-U[i],1e-6)])}
      L.sort((a,b)=>b[1]-a[1]);let t=0;for(let k=0;k<4&&k<L.length;k++)t+=L[k][1];for(let k=0;k<4;k++){aJ[i*4+k]=k<L.length?L[k][0]:0;aW[i*4+k]=k<L.length?L[k][1]/t:0}}}
  const ELX=nrm(add(AR.ax,FA.ax));
  // elbow and knee: a wide band of skin rides on the half-turned bone in between, so the joint stays round however far it bends
  for(let i=0;i<n;i++){const p=[Math.abs(P[i*3]),P[i*3+1],P[i*3+2]],S=P[i*3]>0?'L':'R',arm=p[1]>.90&&p[1]<1.34&&p[0]>.19,leg=p[1]>.22&&p[1]<.78;if(!arm&&!leg)continue;
    const s=arm?dot(sub(p,E0),ELX):K0[1]-p[1],b=arm?.088:.110,q=arm?sst(.10,.20,Math.abs(s)):sst(.14,.27,Math.abs(s));if(q>=1||arm&&!onArm(p))continue;const up=(arm?['shoulder','swing','swinh']:['hip']).map(k=>BI[k+S]),lo=(arm?['elbow','tw1','tw2','tw3','wrist']:['knee','ankle']).map(k=>BI[k+S]),hb=BI[(arm?'elbowH':'kneeH')+S];
    let u=0,l=0,h=0;for(let k=0;k<4;k++){const j=aJ[i*4+k],w=aW[i*4+k];if(up.includes(j))u+=w;else if(lo.includes(j))l+=w;else if(j==hb)h+=w}const M=u+l+h;if(M<.5)continue;const v=mix(sst(-b,b,s),(l+h*.5)/M,q),L=[],a=Math.max(0,1-2*v)*M,c=Math.max(0,2*v-1)*M;
    for(let k=0;k<4;k++){const j=aJ[i*4+k],w=aW[i*4+k];if(!w)continue;if(up.includes(j))L.push([j,w/u*a]);else if(lo.includes(j))L.push([j,w/l*c]);else if(j!=hb)L.push([j,w])}if(!u&&a)L.push([up[0],a]);if(!l&&c)L.push([lo[0],c]);L.push([hb,(1-Math.abs(2*v-1))*M]);
    L.sort((x,y)=>y[1]-x[1]);let t=0;for(let k=0;k<4&&k<L.length;k++)t+=L[k][1];for(let k=0;k<4;k++){aJ[i*4+k]=k<L.length?L[k][0]:0;aW[i*4+k]=k<L.length?L[k][1]/t:0}}
  const NA=GW*NR,bJ=new Uint8Array(NA*4),bW=new Float32Array(NA*4);for(let a=0;a<NA;a++)gather(O0[a*3],O0[a*3+1],O0[a*3+2],1,null,bJ,bW,a*4);
  // how far a point lies past the rim of the neighbouring piece, with: fully on the body up to, on its own from, body drawn up to
  const rim=(x,y,z)=>y>1.45?[-hc(x,y,z),.018,.030,.014]:Math.abs(x)>.25&&y<.95?[handA(x,y,z)+.008,.008,.017,.006]:y<.2?[.078-y,.0065,.014,.005]:null;
  const rimF=(x,y,z)=>{const e=-fw(x,y,z);return e>-.006&&e<.014?[e,.0015,.0065,.0035]:null}; // the fine window of her face, on the rest of her head
  const past=(i,f)=>{const r=f(P[i*3],P[i*3+1],P[i*3+2]);return r&&r[0]>r[3]};
  const TT=[],cellB=new Map(),cellF=new Map(),ck=(x,y,z)=>Math.floor(x/.02+99)*1e6+Math.floor(y/.02+99)*1e3+Math.floor(z/.02+99);
  for(let i=0;i<Q.length;i+=4){const a=Q[i],b=Q[i+1],c=Q[i+2],d=Q[i+3],R=RI[a],f=!R?rim:R==2?rimF:null,C2=R?cellF:cellB;if(f&&f(P[a*3],P[a*3+1],P[a*3+2])){const k=ck(P[a*3],P[a*3+1],P[a*3+2]);if(!C2.has(k))C2.set(k,[]);C2.get(k).push([a,b,c],[a,c,d]);if(past(a,f)&&past(b,f)&&past(c,f)&&past(d,f))continue}
    TT.push(a,b,c,a,c,d);rg[[1,0,2,2,3][KD[a]]]+=6}
  const T=new Uint32Array(TT),aSi=new Float32Array(n*4),aSb=new Float32Array(n*2);
  for(let i=0;i<n;i++){if(!RI[i]||RI[i]==4)continue;const fine=RI[i]==3,cell2=fine?cellF:cellB,p=[P[i*3],P[i*3+1],P[i*3+2]],r=(fine?rimF:rim)(...p);if(!r||r[0]>r[2])continue;let m=1e9;
    for(let a=-1;a<2;a++)for(let b=-1;b<2;b++)for(let c=-1;c<2;c++)for(const t of cell2.get(ck(p[0]+a*.02,p[1]+b*.02,p[2]+c*.02))||[]){const v=k=>[P[t[k]*3],P[t[k]*3+1],P[t[k]*3+2]],A=v(0),e=sub(v(1),A),f=sub(v(2),A),q=sub(p,A),ee=dot(e,e),ef=dot(e,f),ff=dot(f,f),qe=dot(q,e),qf=dot(q,f),D=ee*ff-ef*ef||1e-12;let u=(ff*qe-ef*qf)/D,w=(ee*qf-ef*qe)/D;
      if(u<0||w<0||u+w>1){u=clamp(u,0,1);w=clamp(w,0,1);const s=u+w;if(s>1){u/=s;w/=s}}const g=len([0,1,2].map(k=>q[k]-e[k]*u-f[k]*w));if(g<m){m=g;aSi.set(t,i*4);aSb[i*2]=1-u-w;aSb[i*2+1]=u}}
    aSi[i*4+3]=(1-sst(r[1],r[2],r[0]))*(1-sst(.003,.012,m))}
  build.mass=keepM;build.fem=keepS;Object.assign(build.fr,keepF);Object.assign(build.reg,keepR);BONES.forEach((b,i)=>b.a=A[i]);rebase();restWidths();
  // buffers
  // what is kept: the arrays the shaders read (all of it can be saved and loaded back instead of built again)
  const Pf=new Float32Array(P);for(let i=0;i<n;i++){const kd=KD[i],w=(kd>1?.0016*(1-BD[i]):0);for(let k=0;k<3;k++)Pf[i*3+k]-=N[i*3+k]*w} // her face is drawn in by what the skin's own thickness adds back
  const half=(a,k)=>{const r=new Float32Array(n*4);for(let i=0;i<n;i++)for(let c=0;c<4;c++)r[i*4+c]=a[i*8+k*4+c];return r};
  return{n,T,rg,O0,bJ,bW,NB4,aP:Pf,aN:new Float32Array(N),aE,aNs,aJ,aW,aI:half(aI,0),aI2:half(aI,1),aG:half(aG,0),aG2:half(aG,1),aF,aBr,aFf,aZ,aSi,aSb,aQ:new Float32Array(P),aC}}
const SKA={aP:3,aN:3,aE:3,aNs:3,aJ:4,aW:4,aI:4,aI2:4,aG:4,aG2:4,aF:4,aBr:4,aFf:4,aZ:3};
function skinPart(d){const n=d.n,T=d.T,o={nv:n,n:T.length,nLow:T.length,O0:d.O0,bJ:d.bJ,bW:d.bW,rows:Math.ceil(n/SW),rg:d.rg},size=SW*o.rows*32;
  o.v0=gl.createVertexArray();gl.bindVertexArray(o.v0);for(const k in SKA)attr(pS0,k,vbo(d[k]),SKA[k]);
  o.ve=gl.createVertexArray();o.v3=gl.createVertexArray();gl.bindVertexArray(o.v3);attr(pS3,'aSi',vbo(d.aSi),4);attr(pS3,'aSb',vbo(d.aSb),2);o.tmp=gl.createBuffer();gl.bindVertexArray(null);gl.bindBuffer(gl.ARRAY_BUFFER,o.tmp);gl.bufferData(gl.ARRAY_BUFFER,size,gl.DYNAMIC_COPY);o.out=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,o.out);gl.bufferData(gl.ARRAY_BUFFER,n*48,gl.DYNAMIC_COPY);
  const tex=d=>{const t=gl.createTexture();gl.activeTexture(gl.TEXTURE7);gl.bindTexture(gl.TEXTURE_2D,t);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA32F,SW*2,o.rows,0,gl.RGBA,gl.FLOAT,d);texP(gl.NEAREST);return t};o.nb=tex(d.NB4);o.pos=gl.createTexture();gl.activeTexture(gl.TEXTURE7);gl.bindTexture(gl.TEXTURE_2D_ARRAY,o.pos);gl.texImage3D(gl.TEXTURE_2D_ARRAY,0,gl.RGBA32F,SW*2,o.rows,1,0,gl.RGBA,gl.FLOAT,null);for(const[k,v]of[[gl.TEXTURE_MIN_FILTER,gl.NEAREST],[gl.TEXTURE_MAG_FILTER,gl.NEAREST]])gl.texParameteri(gl.TEXTURE_2D_ARRAY,k,v); // one layer: OpenGL ES 3.0 fills it from a buffer only with texSubImage3D
  const ib=gl.createBuffer(),q=vbo(d.aQ),c=vbo(d.aC);o.va=new Map();[pSkin,pDepth].forEach((p,k)=>{const v=gl.createVertexArray();gl.bindVertexArray(v);attr(p,'a0',o.out,4,48,0);attr(p,'a1',o.out,4,48,16);attr(p,'aQ',q,3);attr(p,'aC',c,4);gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,ib);if(!k)gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,T,gl.STATIC_DRAW);o.va.set(p,v)});gl.bindVertexArray(null);o.tf=gl.createTransformFeedback();return o}

// how strongly flexing shows: at its clearest up to about 30% fat, then it slowly drowns
const defGain=()=>mix(.8,1.5,sst(8,24,build.fat))*mix(1,.25,sst(30,48,build.fat))*mix(1,.82,build.fem);
// carry the skin to the current pose and build
// what the skin passes are told for the current build and pose: uniforms, and the order of the smoothing steps (kind, uK)
function skinU(o){const df=opt.layer=='muscle'||!ROWS.some(r=>r.df>.01)?0:defGain(),b=bustC();
  const h=S=>{const a=BONES[BI['hip'+S]].a;return sst(30,90,Math.hypot(a.x||0,a.z||0))},r=S=>{const a=BONES[BI['shoulder'+S]].a,g=BONES[BI['girdle'+S]].a;return Math.max(sst(4,24,Math.hypot(g.z||0,g.y||0))*.5,sst(60,130,Math.hypot(a.x||0,a.z||0))*.55,sst(25,75,Math.abs(a.y||0)))};
  const v=[h('L'),h('R'),r('L'),r('R')];o.bend=Math.max(...v);const steps=[];
  const kx=.30+.38*Math.max(build.fem*sst(6,20,build.fat),sst(40,10,build.mass));for(let i=0,n=build.fem>.5?5+Math.round(6*sst(12,24,build.fat)):5;i<n;i++)steps.push([0,kx,.85]);if(o.bend>.04)for(let i=0;i<18;i++)steps.push([0,0,0]); // sharply bent hips and shoulders pull taut
  steps.push([1,0,0]);for(let i=0;i<4;i++)steps.push([0,.16,.85]);if(df)steps.push([2,0,0]);
  return{uDf:[df,sst(9,26,build.fat)],uFat:fatMax(),uEv:.40+.60*sst(6,21,build.fat),uFc:tissue()&&opt.layer=='muscle'?[0,0,0]:[...femC(),femG(.45)],uFem:build.fem,uPush:.005+.034*Math.max(0,build.mass-50)/50+.02*Math.max(0,build.reg.back,build.reg.chest||0)/100,
    uBust:[build.fem*b[0],b[1]],uPl:fatPl(),uBend:v,uBend2:[['elbowL',30,90],['elbowR',30,90],['kneeL',30,95],['kneeR',30,95]].map(([k,a,b])=>sst(a,b,BONES[BI[k]].a.x||0)),steps,
    uOff:opt.layer=='muscle'?(tissue()?.0004:.012):opt.layer=='skin'?.0016:.0004,uSag:[sagO[0]*16,-.24+sagO[1]*16,sagO[2]*16]}}
function updateSkin(o){
  outer(OUT);for(let a=0;a<GW*NR;a++){const p=a*3,x=o.O0[p],y=o.O0[p+1],z=o.O0[p+2];let u=0,v=0,w=0;for(let k=a*4;k<a*4+4;k++){const m=o.bW[k];if(!m)continue;const q=o.bJ[k]*12;u+=m*(BM[q]*x+BM[q+1]*y+BM[q+2]*z+BM[q+3]);v+=m*(BM[q+4]*x+BM[q+5]*y+BM[q+6]*z+BM[q+7]);w+=m*(BM[q+8]*x+BM[q+9]*y+BM[q+10]*z+BM[q+11])}DEL[a*4]=OUT[p]-u;DEL[a*4+1]=OUT[p+1]-v;DEL[a*4+2]=OUT[p+2]-w}
  // for the fat: DEL.w is how far the flexed muscle swells here, FAT.w how far the fat has followed, FAT.xyz how it swings
  // skin and fat hardly slide along with a shortening belly: about an eighth of the way, as ultrasound shows
  for(const r of ROWS){const g0=r.i*GW,s=r.fs||0,f=r.ff===undefined?s:r.ff,o=r.fo;for(let v=0;v<NV;v++)for(let j=0;j<NU;j++){const g=g0+v*NU+j,sw=SWL[g]*(.35+.65*PROF[v]),b=o?Math.sin(Math.PI*j/(NU-1)):0;if(s>0){const q=FIB[r.f0+(r.sheet?v:0)].sl[j];if(q){const a=(g-(j?1:0))*4,b=(g+(j<NU-1?1:0))*4,x=GRID[b]-GRID[a],y=GRID[b+1]-GRID[a+1],z=GRID[b+2]-GRID[a+2],l=.87*q/(Math.sqrt(x*x+y*y+z*z)||1);DEL[g*4]-=x*l;DEL[g*4+1]-=y*l;DEL[g*4+2]-=z*l}}ACD[g*4]=r.df||0;DEL[g*4+3]=sw*s;FAT[g*4+3]=sw*f;for(let k=0;k<3;k++)FAT[g*4+k]=o?o[k]*b:0}}
  const U=skinU(o),df=U.uDf[0];
  fillTex(TXD,DEL);fillTex(TXF,FAT);if(df)fillTex(TXA,ACD);gl.enable(gl.RASTERIZER_DISCARD);
  const run=(p,va,buf)=>{gl.bindVertexArray(va);gl.bindBuffer(gl.ARRAY_BUFFER,null);gl.bindTransformFeedback(gl.TRANSFORM_FEEDBACK,o.tf);gl.bindBufferBase(gl.TRANSFORM_FEEDBACK_BUFFER,0,buf);gl.beginTransformFeedback(gl.POINTS);gl.drawArrays(gl.POINTS,0,o.nv);gl.endTransformFeedback();gl.bindBufferBase(gl.TRANSFORM_FEEDBACK_BUFFER,0,null);gl.bindTransformFeedback(gl.TRANSFORM_FEEDBACK,null)};
  const load=()=>{gl.activeTexture(gl.TEXTURE7);gl.bindTexture(gl.TEXTURE_2D_ARRAY,o.pos);gl.bindBuffer(gl.PIXEL_UNPACK_BUFFER,o.tmp);gl.texSubImage3D(gl.TEXTURE_2D_ARRAY,0,0,0,0,SW*2,o.rows,1,gl.RGBA,gl.FLOAT,0);gl.bindBuffer(gl.PIXEL_UNPACK_BUFFER,null)};
  gl.useProgram(pS0.p);gl.uniform1i(pS0.u.uB,1);gl.uniform1i(pS0.u.uD,9);gl.uniform1i(pS0.u.uF,10);gl.uniform1i(pS0.u.uA,11);gl.uniform2fv(pS0.u.uDf,U.uDf);gl.uniform1f(pS0.u.uFat,U.uFat);gl.uniform1f(pS0.u.uEv,U.uEv);gl.uniform3fv(pS0.u.uFc,U.uFc);gl.uniform1f(pS0.u.uFem,U.uFem);gl.uniform1f(pS0.u.uPush,U.uPush);gl.uniform2fv(pS0.u.uBust,U.uBust);gl.uniform2fv(pS0.u.uPl,U.uPl);gl.uniform4fv(pS0.u.uBend,U.uBend);gl.uniform4fv(pS0.u.uBend2,U.uBend2);run(pS0,o.v0,o.tmp);load();
  bind(8,o.nb);const u=pS1.u;gl.useProgram(pS1.p);gl.uniform1i(u.uT,7);gl.uniform1i(u.uNb,8);
  for(const[k,a,b]of U.steps){if(k==1){gl.uniform1f(u.uOff,U.uOff);gl.uniform3fv(u.uSag,U.uSag)}gl.uniform1i(u.uStep,k);gl.uniform2f(u.uK,a,b);run(pS1,o.ve,o.tmp);load()}
  gl.useProgram(pS3.p);gl.uniform1i(pS3.u.uT,7);gl.uniform1i(pS3.u.uNb,8);run(pS3,o.v3,o.out);gl.bindVertexArray(null);gl.disable(gl.RASTERIZER_DISCARD)}
