/* ---------- inside the app: what the app can ask of the page, and what the page tells it ----------
   The app calls FSN.set({...}) with any of:
     mode       'embed' (just the figure), 'editor' (the whole generator, to shape one's own avatar) or 'native' (the editor's
                figure, with the app drawing its panel: see 80_native.js)
     avatar     the saved body and look, as kept below (also read once at start from FSNHost.avatar())
     layer      'muscle', 'fat' or 'skin'
     colors     {muscle id: ARGB}, defaultColor: ARGB for the muscles not named; null: their own red
     blink      {id, color, base}: one muscle pulsing between two colours; null: none
     deep       true: the muscles that cover others are left out
     focus      {ids:[...], yaw, snap, face}: the camera turns to these muscles (from the side of muscle [face]); {ids:[]}: the whole body
     background '#rrggbb' behind the figure
     theme      the app's colours for the editor: {bg, card, up, line, ink, mut, acc, sel} as CSS colours
     controls   {layers, views}: show the layer switch and the camera buttons over the figure
     pickable   whether a tap names the muscle under it
     paused     stop drawing while the figure is off screen
     effort     true: the muscles coloured by how hard they work at this moment
     motion     a movement from the app (see 75_motion.js)
     clock      {t, run}: the movement's time, kept by the app
   It tells the app (FSNHost.post) {type:'ready'}, {type:'tap', id} and {type:'error', message}; the avatar is saved with FSNHost.save. */
const FSN=window.FSN={ears:[]};
const post=m=>{try{if(EMB.host)FSNHost.post(JSON.stringify(m))}catch(e){}for(const f of FSN.ears)try{f(m)}catch(e){}};
function hostState(){try{return EMB.host?JSON.parse(FSNHost.avatar()||'null'):null}catch(e){return null}}
function hostSave(j){try{FSNHost.save(j)}catch(e){}}
// the saved body and look, put back; idempotent, so the app can send it again
function applySaved(s,first){if(!s||!s.b)return;const num=(v,a,b,d)=>typeof v=='number'&&isFinite(v)?clamp(v,a,b):d;
  build.fem=s.b.fem>.5?1:0;build.bust=num(s.b.bust,0,100,45);build.mass=num(s.b.mass,0,100,50);build.fat=num(s.b.fat,4,45,13);build.place=num(s.b.place,-100,100,0);
  for(const k in FRAME)build.fr[k]=num((s.b.fr||{})[k],FRAME[k][1],FRAME[k][2],FRAME[k][3]);for(const k in REG)build.reg[k]=num((s.b.reg||{})[k],-100,100,0);
  if(!EMB.on&&['muscle','fat','skin'].includes(s.layer))setLayer(s.layer);opt.tone=num(s.tone,0,1,.3);opt.hairC=num(s.hairC,0,1,.28);
  opt.hair=false;opt.breast=s.br!==false;opt.fib=s.fib!==false;opt.sh=s.sh!==false;for(const[id,k]of[['#tHair','hair'],['#tBr','breast'],['#tFib','fib'],['#tSh','sh']])press($(id),opt[k]);
  bodyK=s.k||'';if(first)return;bt=null;applyBuild();markBody();syncBuild();SL.tone();showSex(build.fem);if(!userCam)fit();shDirty=dirty=true}
const savedNow=()=>JSON.stringify({b:bt?bt.b:copyB(build),k:bodyK,layer:opt.layer,tone:opt.tone,bun:opt.hair,br:opt.breast,hairC:opt.hairC,fib:opt.fib,sh:opt.sh});

/* colours: a muscle drawn in a colour of the app keeps its fibers and its light, only its red changes. Stored per row in the second
   texel of the live muscle values (rgb in linear light, a = how much) */
const linC=c=>Math.pow(c/255,2.2)*.62,argb=c=>[linC((c>>16)&255),linC((c>>8)&255),linC(c&255)];
const NOT_MUSCLE=new Set(['hext','paln','lalba','itb','qten','achi','fext','patt']);
let tintMap=null,tintDef=null;
function setTint(map,def){tintMap=map;tintDef=def;if(!EMB.tint||EMB.tint.length!=NR*4)EMB.tint=new Float32Array(NR*4);EMB.tint.fill(0);if(!map)return;
  for(const r of ROWS){if(r.ten||NOT_MUSCLE.has(r.id))continue;const c=map[r.id]!==undefined?map[r.id]:def;if(c===undefined||c===null)continue;EMB.tint.set([...argb(c),1],r.i*4)}}
// called for every frame's live values: the blinking muscle moves between its two colours; the effort view and the fat and skin
// layers show their own colours
function embTint(a){const T=EMB.tint;if(!T)return;const off=opt.eff||opt.layer!='muscle';for(let i=0;i<NR;i++)for(let k=0;k<4;k++)a[i*8+4+k]=off?0:T[i*4+k];
  const b=EMB.blink;if(!b||off)return;const k=.5+.5*Math.sin(performance.now()/1000*2*Math.PI*1.4),c0=argb(b.base),c1=argb(b.color);for(const r of ROWS)if(r.id==b.id&&!r.ten)for(let q=0;q<3;q++)a[r.i*8+4+q]=mix(c0[q],c1[q],k),a[r.i*8+7]=1}
// muscles that cover others, left out in the deep view (as the app's old figure did): layer 2 and up, except the plantaris
const embHidden=r=>EMB.deep&&opt.layer=='muscle'&&r.d.L>=2&&r.id!='plant';
function blinkTick(){if(!EMB.blink)return;dirty=true;requestAnimationFrame(blinkTick)}

// the camera turns to a set of muscles, from the side they face (or the side muscle [face] is on)
function flyTo(ids,yaw,snap,face){userCam=false;if(!ids||!ids.length){fit(yaw===undefined?{}:{az:nearAz(yaw),el:.05});if(snap)Object.assign(cam,goal);return}
  const fn=[0,0,0];
  const lo=[9,9,9],hi=[-9,-9,-9],n=[0,0,0];let m=0;for(const r of ROWS){if(!ids.includes(r.id)||r.ten)continue;for(const f of r.ef||[FIB[r.f0]])for(let j=0;j<NU;j++){const a=(f.n0+j)*3;for(let k=0;k<3;k++){lo[k]=Math.min(lo[k],X[a+k]);hi[k]=Math.max(hi[k],X[a+k]);n[k]+=XN[a+k];if(r.id==face)fn[k]+=XN[a+k]}m++}}
  if(fn[0]||fn[2])n.splice(0,3,...fn);
  if(!m)return flyTo(null,yaw,snap);const c=[0,1,2].map(k=>(lo[k]+hi[k])/2),aspect=Math.max(.3,cv.clientWidth/(cv.clientHeight||1)),t=Math.tan(FOV/2),
    d=clamp(Math.max((hi[1]-lo[1]+.12)/(2*t),(hi[0]-lo[0]+.12)/(2*t*aspect),(hi[2]-lo[2])*1.2)*1.2+.3,.7,4.2);
  // both sides together, or a group that faces forward, is seen from the front (the back from behind); one side alone from its side of the front
  const az=yaw!==undefined?yaw:Math.abs(n[2])>Math.abs(n[0])*.6?(n[2]>=0?0:Math.PI):Math.atan2(n[0],n[2])*.6;Object.assign(goal,{az:nearAz(az),el:c[1]<.55?.18:.06,dist:d,tx:c[0],ty:c[1],tz:c[2]*.5});if(snap)Object.assign(cam,goal);dirty=true}

function setMode(m){const on=m=='embed',nat=m=='native';EMB.nat=nat;document.body.classList.toggle('native',nat);if(on==EMB.on&&document.body.classList.contains('embed')==on){if(nat)edStart();return}EMB.on=on;document.body.classList.toggle('embed',on);
  if(on){stopAnim();sel.clear();hidden.clear();HOLD.fill(0);opt.tense=0;squeeze=0;if(opt.eff){opt.eff=false;press($('#tEff'),false);press($('#vEff'),false);showEff()}if(opt.pose)showJoints(false);hover=null;renderInfo();markList();tweenTo(target({}),1)}
  else{motionOff();setTint(null);EMB.blink=null;EMB.deep=false;if(!userCam)fit();if(nat)edStart()}
  resize();shDirty=dirty=true}

function setControls(c){EMB.ctl=c||{};document.body.classList.toggle('show-layers',!!EMB.ctl.layers);document.body.classList.toggle('show-views',!!EMB.ctl.views)}

FSN.set=o=>{if(!o)return;if(typeof o=='string')o=JSON.parse(o);
  if(o.mode)setMode(o.mode);
  if(o.background)document.documentElement.style.setProperty('--embg',o.background);
  if(o.theme)for(const k in o.theme)document.body.style.setProperty('--'+k,o.theme[k]);
  if('controls'in o)setControls(o.controls);
  if(o.avatar){const s=typeof o.avatar=='string'?JSON.parse(o.avatar):o.avatar;if(JSON.stringify(s)!=savedNow())applySaved(s,!ready)}
  if(o.layer&&o.layer!=opt.layer)setLayer(o.layer);
  if('colors'in o)setTint(o.colors,o.defaultColor);
  if('blink'in o){const was=EMB.blink;EMB.blink=o.blink;if(o.blink&&!was)blinkTick()}
  if('deep'in o&&!!o.deep!=EMB.deep){EMB.deep=!!o.deep;shDirty=true}
  if('pickable'in o)EMB.pickable=!!o.pickable;
  if('paused'in o){EMB.paused=!!o.paused;if(!EMB.paused){last=performance.now();dirty=shDirty=true}}
  if('effort'in o&&!!o.effort!=opt.eff){opt.eff=!!o.effort;showEff()}
  if('motion'in o)setMotion(o.motion);
  if(o.clock)setClock(o.clock);
  if(o.focus)flyTo(o.focus.ids,o.focus.yaw,o.focus.snap,o.focus.face);
  dirty=true};
FSN.state=()=>({ready,mode:EMB.on?'embed':'editor',layer:opt.layer,avatar:savedNow(),cam:{...cam},motion:MOT?MOT.name:null});
// a tap on the figure: the app decides what it means
function embTap(id){if(EMB.pickable)post({type:'tap',id:id||null})}
function embReady(){if(EMB.tint&&tintMap)setTint(tintMap,tintDef);if(FSN.pend){const m=FSN.pend;FSN.pend=null;setMotion(m)}post({type:'ready'})}
function embError(m){post({type:'error',message:String(m)})}
if(EMB.host){document.body.classList.add('fsn');setMode('embed')}
