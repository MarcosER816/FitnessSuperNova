/* ---------- what the app's own renderer needs (tools/export_native.js) ----------
   The app draws the figure itself with OpenGL ES, with these same shaders. FSN.dump() hands over the shaders, the fixed numbers and
   per-muscle data, and everything the page uploads to the GPU for the current build and pose, so the app's port can be checked
   against this page number by number. Big arrays come as base64 of their bytes. */
const b64=a=>{const u=new Uint8Array(a.buffer,a.byteOffset,a.byteLength);let s='';for(let i=0;i<u.length;i+=32768)s+=String.fromCharCode.apply(null,u.subarray(i,i+32768));return btoa(s)};
FSN.dump=(o={})=>{if(!ready)return null;if(o.avatar)applySaved(typeof o.avatar=='string'?JSON.parse(o.avatar):o.avatar);
  if(o.layer)setLayer(o.layer);updateBody();pushRows();const U=skinU(SKIN);updateSkin(SKIN);skinFor='';
  const out={GLH,NU,NV,GW,NR,NB,PW,SW,SM,AOS,FOV,NEAR,FARZ,TONES,HAIRS,S0,E0,W0,H0,K0,A0,HU,HN,HL,HW,GRIP,
    build:JSON.parse(JSON.stringify(build)),opt:{...opt},cam:{...cam},light:{...light},skinU:U,tissue:tissue(),
    bones:BONES.map(b=>({k:b.k,p:b.p,s:b.s,a:b.a})),
    rows:ROWS.map(r=>({id:r.id,k:r.k,sx:r.sx,S:r.S,sheet:r.sheet,ten:r.ten,L:r.d.L||0,nu:r.nu,na:r.na,sg:r.sg,f0:r.f0,
      df:r.df||0,fs:r.fs||0,g:r.g,e:r.e})),
    keys:KEYS,info:INFO};
  if(o.shaders!==false){out.shaders={};for(const k of['pMus','pCore','pDepth','pPick','pMain','pAO','pBlur','pS0','pS1','pS3','pSkin'])out.shaders[k]=eval(k).src}
  if(o.arrays!==false)out.arr={BM:b64(BM),GRID:b64(GRID),DYN:b64(pushRows.a),PA:b64(MUS_PA),DEL:b64(DEL),FAT:b64(FAT),ACD:b64(ACD),SWL:b64(SWL),ACTV:b64(ACTV),STR:b64(STR),X:b64(X),XN:b64(XN),
    JP:b64(Float32Array.from(JP.flat())),grip:b64(Float32Array.from([...BONES[BI.gripL].s,...BONES[BI.gripR].s]))};
  return out};
