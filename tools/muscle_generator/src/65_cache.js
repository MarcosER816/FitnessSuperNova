/* ---------- a saved copy of the shaped bones and skin ----------
   Shaping the bones and wrapping the skin takes many seconds (far longer on a phone), and its result never changes: both are made
   on the resting, average body and follow every build and pose through the shaders. So it is done once, ahead of time
   (tools/bake_avatar.js), and saved next to the page as body.bin; the page loads that instead when it is there.
   File: 'FSNB', version, header length, a JSON header, then the arrays, each packed as its header entry says. */
const KEPT_V=1;
// how each array is packed. q16: 16 bits between its own lowest and highest value per component; s16: unit vectors; n8 / n16: 0..1;
// f16: half floats; u16f, u8f: small whole numbers; i32f: whole numbers that may be -1; f32, u32, u8: as they are
const KEPT_ENC={core:{aP:'q16',aN:'s16',aJ:'u8f',aW:'n8',aC:'n8',I:'u32'},
  skin:{aP:'q16',aN:'s16',aE:'f16',aNs:'s16',aJ:'u8f',aW:'n8',aI:'u16f',aI2:'u16f',aG:'n16',aG2:'n16',aF:'f16',aBr:'f16',aFf:'f16',aZ:'f16',aSi:'f32',aSb:'f16',aQ:'q16',aC:'f16',NB4:'i32f',T:'u32',O0:'f32',bJ:'u8',bW:'f32'}};
const KEPT_COMP={aP:3,aN:3,aE:3,aNs:3,aQ:3,O0:3};
const H16=(()=>{const b=new ArrayBuffer(4),f=new Float32Array(b),u=new Uint32Array(b);
  const enc=v=>{f[0]=v;const x=u[0],s=(x>>>16)&0x8000,e=((x>>>23)&0xff)-112,m=x&0x7fffff;if(e<=0){if(e<-10)return s;const mm=(m|0x800000)>>>(1-e);return s|((mm+0x1000)>>>13)}if(e>=31)return s|0x7c00;return s|((e<<10)+((m+0x1000)>>>13))};
  const T=new Float32Array(65536);for(let h=0;h<65536;h++){const s=h&0x8000?-1:1,e=(h>>>10)&31,m=h&1023;T[h]=s*(e==0?m*5.960464477539063e-8:e==31?(m?NaN:Infinity):Math.pow(2,e-15)*(1+m/1024))}
  return{enc,T}})();
function keptPack(parts){const head={v:KEPT_V,parts:{}},blobs=[];let off=0,worst={};
  for(const pn in KEPT_ENC){const d=parts[pn],h={};head.parts[pn]=h;
    for(const k in d){const v=d[k],enc=KEPT_ENC[pn][k];if(!enc){h[k]={val:v};continue}const n=v.length,c=KEPT_COMP[k]||1,e={enc,n};let out;
      if(enc=='f32')out=new Float32Array(v);else if(enc=='u32')out=new Uint32Array(v);else if(enc=='u8')out=new Uint8Array(v);
      else if(enc=='i32f')out=Int32Array.from(v);else if(enc=='u16f'){out=Uint16Array.from(v);if(v.some(x=>x>65535))throw new Error(k+' too big for 16 bits')}
      else if(enc=='u8f')out=Uint8Array.from(v);else if(enc=='n8')out=Uint8Array.from(v,x=>Math.round(clamp(x,0,1)*255));else if(enc=='n16')out=Uint16Array.from(v,x=>Math.round(clamp(x,0,1)*65535));
      else if(enc=='s16')out=Int16Array.from(v,x=>Math.round(clamp(x,-1,1)*32767));else if(enc=='f16')out=Uint16Array.from(v,H16.enc);
      else if(enc=='q16'){const lo=[],sc=[];for(let q=0;q<c;q++){let a=1e9,b=-1e9;for(let i=q;i<n;i+=c){a=Math.min(a,v[i]);b=Math.max(b,v[i])}lo.push(a);sc.push((b-a)/65535||1)}e.lo=lo;e.sc=sc;out=new Uint16Array(n);for(let i=0;i<n;i++)out[i]=Math.round((v[i]-lo[i%c])/sc[i%c])}
      off=Math.ceil(off/4)*4;e.off=off;e.c=c;h[k]=e;blobs.push([off,out]);off+=out.byteLength;
      const back=keptArray({...e,off:0},new Uint8Array(out.buffer,out.byteOffset,out.byteLength).slice().buffer,0);let m=0;for(let i=0;i<n;i++)m=Math.max(m,Math.abs(back[i]-v[i])||0);worst[pn+'.'+k]=m}}
  const hj=new TextEncoder().encode(JSON.stringify(head)),hl=Math.ceil(hj.length/4)*4,base=12+hl,buf=new Uint8Array(base+off),dv=new DataView(buf.buffer);
  buf.set([70,83,78,66]);dv.setUint32(4,KEPT_V,true);dv.setUint32(8,hl,true);buf.set(hj,12);for(const[o,a]of blobs)buf.set(new Uint8Array(a.buffer,a.byteOffset,a.byteLength),base+o);
  return{buf,worst}}
// one array back from the file, as the shaders want it
function keptArray(e,ab,base){const o=base+e.off,n=e.n,f=()=>new Float32Array(n);
  switch(e.enc){case'f32':return new Float32Array(ab.slice(o,o+n*4));case'u32':return new Uint32Array(ab.slice(o,o+n*4));case'u8':return new Uint8Array(ab.slice(o,o+n));
    case'i32f':{const s=new Int32Array(ab,o,n),r=f();for(let i=0;i<n;i++)r[i]=s[i];return r}
    case'u16f':{const s=new Uint16Array(ab,o,n),r=f();for(let i=0;i<n;i++)r[i]=s[i];return r}
    case'u8f':{const s=new Uint8Array(ab,o,n),r=f();for(let i=0;i<n;i++)r[i]=s[i];return r}
    case'n8':{const s=new Uint8Array(ab,o,n),r=f();for(let i=0;i<n;i++)r[i]=s[i]/255;return r}
    case'n16':{const s=new Uint16Array(ab,o,n),r=f();for(let i=0;i<n;i++)r[i]=s[i]/65535;return r}
    case's16':{const s=new Int16Array(ab,o,n),r=f();for(let i=0;i<n;i++)r[i]=s[i]/32767;return r}
    case'f16':{const s=new Uint16Array(ab,o,n),r=f(),T=H16.T;for(let i=0;i<n;i++)r[i]=T[s[i]];return r}
    case'q16':{const s=new Uint16Array(ab,o,n),r=f(),c=e.c;for(let i=0;i<n;i++)r[i]=s[i]*e.sc[i%c]+e.lo[i%c];return r}}
  throw new Error('unknown packing '+e.enc)}
function keptRead(ab){const dv=new DataView(ab);if(dv.getUint32(0,true)!=0x424e5346||dv.getUint32(4,true)!=KEPT_V)return null;const hl=dv.getUint32(8,true),head=JSON.parse(new TextDecoder().decode(new Uint8Array(ab,12,hl).slice()).replace(/\0+$/,'')),base=12+hl,out={};
  for(const pn in head.parts){const h=head.parts[pn],d={};for(const k in h)d[k]=h[k].enc?keptArray(h[k],ab,base):h[k].val;out[pn]=d}return out}
// the page asks for body.bin next to itself (the app serves it); opened as a plain file, there is none and everything is built
async function loadKept(){if(window.FSN_BAKE)return null;try{prog('loading the figure');await tick();const r=await fetch(window.FSN_KEPT||'body.bin');if(!r.ok)return null;const k=keptRead(await r.arrayBuffer());if(k)prog('putting it together');return k}catch(e){return null}}
// asked to bake (tools/bake_avatar.js): hand the packed copy over as a download
function keptBuilt(core,skin){if(!window.FSN_BAKE)return;const{buf,worst}=keptPack({core,skin});console.log('@kept '+buf.length+' '+JSON.stringify(worst));
  const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([buf]));a.download='body.bin';document.body.appendChild(a);a.click()}
