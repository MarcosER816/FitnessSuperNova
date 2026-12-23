/* ---------- her head ----------
   Sculpted on its own, not bent from his: rounder forehead, closed lids, small nose, full lips, slim cheeks and a narrow soft jaw. No colour of its own: plain skin. */
const HD=(()=>{
  const mn=(a,b,k)=>{const h=Math.max(k-Math.abs(a-b),0)/k;return Math.min(a,b)-h*h*k*.25},mxx=(a,b,k)=>-mn(-a,-b,k);
  const el=(x,y,z,cx,cy,cz,a,b,c)=>{const p=(x-cx)/a,q=(y-cy)/b,r=(z-cz)/c,k0=Math.sqrt(p*p+q*q+r*r),u=p/a,v=q/b,w=r/c,k1=Math.sqrt(u*u+v*v+w*w);return k1>1e-9?k0*(k0-1)/k1:-Math.min(a,b,c)};
  // round cone, close enough for thin shapes
  const rc=(x,y,z,A,B,ra,rb)=>{const bx=B[0]-A[0],by=B[1]-A[1],bz=B[2]-A[2],px=x-A[0],py=y-A[1],pz=z-A[2],t=clamp((px*bx+py*by+pz*bz)/(bx*bx+by*by+bz*bz),0,1);return Math.hypot(px-bx*t,py-by*t,pz-bz*t)-(ra+(rb-ra)*t)};
  const g2=(u,v)=>Math.exp(-u*u-v*v);
  const EYE=[.0315,1.6680,.0697],ER=.0130; // eyeball: middle and radius
  const eyeR=(x,y,z)=>Math.hypot((x-EYE[0])/1.30,y-EYE[1],z-EYE[2]); // a little wider than a ball, so it fills the corners
  const lipMid=x=>1.6050-.0006*Math.exp(-((x/.0045)**2))+.0003*Math.exp(-(((x-.009)/.006)**2))+.0028*(x/.022)**3;
  // the bald head
  // slim: how much narrower than the plain masses the face runs, most at the jaw, nothing at the skull and nape
  const slim=(y,z)=>1-(.010*sst(1.715,1.675,y)-.050*sst(1.668,1.612,y)*sst(1.575,1.600,y))*sst(-.050,.010,z);
  const skin=(X,y,z)=>{const x=Math.abs(X)/slim(y,z);
    let d=el(x,y,z,0,1.7135,-.0180,.0730,.0775,.0905);
    d=mn(d,el(x,y,z,0,1.7060,.0270,.0605,.0600,.0600),.030);
    d=mn(d,el(x,y,z,0,1.6480,.0260,.0545,.0600,.0545),.030);
    d=mn(d,el(x,y,z,0,1.6060,.0390,.0345,.0385,.0430),.030);
    d=mn(d,rc(x,y,z,[.0415,1.6380,-.0050],[.0340,1.6090,.0100],.0110,.0095),.028);
    d=mn(d,rc(x,y,z,[.0340,1.6090,.0100],[.0000,1.5780,.0650],.0095,.0120),.030);
    d=mn(d,el(x,y,z,0,1.5784,.0732,.0118,.0108,.0126),.017);
    d=mn(d,el(x,y,z,.0265,1.6300,.0490,.0230,.0310,.0265),.024); // cheeks
    d=mn(d,el(x,y,z,.0430,1.6480,.0455,.0170,.0125,.0205),.026); // cheekbones
    d=mn(d,el(x,y,z,.0425,1.6320,.0070,.0130,.0300,.0260),.024);d=mn(d,el(x,y,z,.0320,1.6290,.0350,.0165,.0255,.0260),.024); // the side of the jaw and the cheek in front of it
    if(z>.02){
      d+=.0060*g2((x-.0300)/.0190,(y-1.6690)/.0120)*sst(.02,.05,z);        // sockets
      d-=.0010*g2((x-.0320)/.0200,(y-1.6870)/.0080)*sst(.03,.06,z);         // brow
      
      d=mn(d,el(x,y,z,0,1.6060,.0660,.0250,.0215,.0215),.016);             // around the mouth
      // nose
      d=mn(d,el(x,y,z,.0070,1.6480,.0800,.0100,.0200,.0100),.012);
      let n=rc(x,y,z,[0,1.6790,.0820],[0,1.6420,.0985],.0056,.0060);
      n=mn(n,el(x,y,z,0,1.6355,.1010,.0078,.0066,.0072),.009);
      n=mn(n,el(x,y,z,.0088,1.6325,.0905,.0056,.0050,.0080),.006);
      n=mn(n,rc(x,y,z,[0,1.6325,.1000],[0,1.6275,.0890],.0036,.0042),.004);
      d=mn(d,n,.0095);
      d=mxx(d,-el(x,y,z,.0056,1.6272,.0945,.0029,.0024,.0046),.003);
      // lips
      const ux=clamp(x/.0225,0,1),zl=t=>.0885-.0118*t*t;
      let l=rc(x,y,z,[0,1.6092,zl(.05)+.0014],[.0120,1.6088,zl(.5)+.0014],.0046,.0036);
      l=mn(l,rc(x,y,z,[.0120,1.6085,zl(.5)+.0016],[.0225,1.6077,zl(1)-.0006],.0034,.0013),.004);
      let q=rc(x,y,z,[0,1.6004,zl(0)+.0004],[.0105,1.6009,zl(.45)+.0005],.0055,.0048);
      q=mn(q,rc(x,y,z,[.0105,1.6005,zl(.45)+.0004],[.0218,1.6071,zl(1)-.0010],.0050,.0013),.004);
      d=mn(d,mn(l,q,.0028),.0085);
      d+=.0008*Math.exp(-(((y-lipMid(x))/.0015)**2))*sst(.0215,.0120,x)*sst(.07,.08,z);
      d+=.0009*g2(x/.0034,(y-1.6190)/.0050)*sst(.075,.085,z);              // philtrum
      d+=.0009*g2(x/.0170,(y-1.5885)/.0050)*sst(.06,.08,z);                // under the lower lip
      // eyelids: a shell around the eyeball with an almond cut out of it
      const r=eyeR(x,y,z);if(r<.032){
        d=mn(d,r-(ER+.0004),.0125);d+=.00045*g2((x-.0318)/.0135,(y-EYE[1]+.0040-.0030*((x-.0318)/.0150)**2)/.0016)*sst(.026,.018,r); // a closed lid with a faint line where it rests
      }}
    // ear
    if(x>.055&&y>1.62&&y<1.70&&Math.abs(z+.012)<.035){const Q=EAR;let e=1e9;for(let i=0;i<Q.length-1;i++)e=mn(e,rc(x,y,z,Q[i],Q[i+1],.0028,.0028),.003);
      const c=x-.0738+.40*(z+.011),pl=Math.abs(c)*.92-.0022,o=Math.hypot((z+.0122+.1*(y-1.655))/.0092,(y-1.6555)/.0150)-1;e=mn(e,Math.max(pl,o*.011),.005);e=mn(e,el(x,y,z,.0725,1.6550,.0010,.0032,.0055,.0032),.003);d=mn(d,e,.005)}
    return d};
  const EAR=[[.0690,1.6620,.0010],[.0745,1.6720,-.0050],[.0772,1.6720,-.0145],[.0788,1.6630,-.0205],[.0768,1.6505,-.0175],[.0722,1.6405,-.0075],[.0700,1.6400,-.0010]];
  // hair pulled back into a low knot. line: how far above the hairline a point lies
  const PL=(T,v)=>{let i=0;while(i<T.length-2&&v>T[i+1][0])i++;const[a,b]=[T[i],T[i+1]];return mix(a[1],b[1],sst(a[0],b[0],v))};
  const line=(x,y,z)=>{const T=[[-.075,1.606],[-.030,1.632],[-.016,1.684],[.006,1.690],[.026,1.690],[.050,1.718],[.074,1.733],[.095,1.738]];return y-PL(T,z)-.004*sst(.034,.012,x)*sst(.05,.07,z)};
  const KN=[0,1.6680,-.1260];
  const hair=(X,y,z)=>{const x=Math.abs(X)/slim(y,z),h=line(x,y,z);
    let c=el(x,y,z,0,1.7135,-.0180,.0730,.0775,.0905);c=mn(c,el(x,y,z,0,1.7060,.0270,.0605,.0600,.0600),.030);c=mn(c,el(x,y,z,0,1.6480,.0260,.0545,.0600,.0545),.030);c=mn(c,el(x,y,z,.02,1.640,-.040,.040,.040,.042),.03);
    const a=Math.atan2(X,y-KN[1]+.02*sst(.02,-.1,z)),gr=.0004*Math.sin(a*46+2.2*Math.sin(a*9))+.0002*Math.sin(a*121);
    let d=c-(-.0030+.0125*Math.pow(sst(-.004,.030,h),.55))+gr*sst(.0,.02,h);
    const kx=X-KN[0],ky=y-KN[1],kz=z-KN[2],kr=Math.hypot(kx,ky),ka=Math.atan2(ky,kx);
    let k=el(kx,ky,kz,0,0,0,.0330,.0310,.0250)-.0008*Math.sin(kr*620-ka*2.+1.5*Math.sin(ka*3));return mn(mxx(d,-(h+.009),.002),k,.007)};
  return{hair,skin}})();
PR.push({ty:3,f:HD.skin,bc:[0,1.68,-.012],bR:.150,tag:2,k:.03,sx:2,bone:BI.head});
const prOf=sx=>PR.filter(o=>!o.sx||o.sx==sx); // what is shared, plus his head (1) or hers (2)
