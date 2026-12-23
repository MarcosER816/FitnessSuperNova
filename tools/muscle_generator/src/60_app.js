/* ---------- the page ---------- */
const calm=matchMedia('(prefers-reduced-motion:reduce)').matches;
const esc=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const press=(e,on)=>e.setAttribute('aria-pressed',!!on);
let settle=true,live=true,effLeft=0,Q=1,busyAt=0;
const poseChanged=()=>{simDirty=true};

/* size of the drawing. If movement gets choppy the picture gets a little coarser until things rest again */
function resize(q=1){const d=Math.min(devicePixelRatio||1,2)*q,w=Math.max(2,Math.round(cv.clientWidth*d)),h=Math.max(2,Math.round(cv.clientHeight*d));if(cv.width!=w||cv.height!=h){cv.width=w;cv.height=h;dirty=true}}
let userCam=false;
const ro=new ResizeObserver(()=>{resize();if(!userCam){fit();Object.assign(cam,goal)}});
function fit(o={}){const H=cv.clientHeight||600,h=build.fr.height/180,t=EMB.on?(EMB.ctl.layers?58:16):58,b=EMB.on?(EMB.ctl.views?72:16):72,k=Math.max(.45,1-(t+b)/H),vis=1.86*h/k,d=Math.max(vis/(2*Math.tan(FOV/2)),1.05*h/(2*Math.tan(FOV/2)*Math.max(.3,cv.clientWidth/H)));
  Object.assign(goal,{dist:d,tx:0,tz:0,ty:.905*h-(b-t)/2/H*2*d*Math.tan(FOV/2)},o)}

/* ---------- loop ---------- */
let last=0,slow=0,fast=0,infoAt=0;
function simulate(dt,moving){
  if(simDirty){GLIDE.on=!calm&&!settle;GLIDE.more=false;solveFK();const undo=resolveLegs(),undoA=resolveArms();plantToes();solveFibers();solveEffort(moving?10:30);if(undoA)undoA();if(undo)undo();simDirty=GLIDE.more;live=true;effLeft=moving?0:6}
  else if(effLeft>0){effLeft--;solveEffort(20);live=true}
  if(live){live=liveStep(dt,settle||calm)||effLeft>0;settle=false;updateBody();shDirty=dirty=true}}
function loop(now){requestAnimationFrame(loop);if(!ready||lost||EMB.paused)return;const gap=now-last,dt=clamp(gap/1000,.004,.05);last=now;
  const moving=stepPose(now)|stepBuild(now);simulate(dt,moving);
  let mv=false;const k=calm?1:1-Math.exp(-dt/.09);for(const a of['az','el','dist','tx','ty','tz']){const d=goal[a]-cam[a];if(Math.abs(d)>2e-4){cam[a]+=d*k;mv=true;if(a=='az')shDirty=true}else if(d){cam[a]=goal[a];mv=true}}
  if(moving||mv||dirty){ // quality follows what the device manages
    if(gap<250&&now-busyAt<250){if(gap>30)slow++;else{slow=Math.max(0,slow-.5);if(gap<20)fast++;else fast=0}if(slow>14&&Q>.5){Q=Math.max(.5,Q-.17);slow=fast=0}if(fast>400&&Q<1){Q=Math.min(1,Q+.17);fast=0}}busyAt=now;
    eco=Q<.6&&!!(moving||live);if(Q<1)resize(Q);draw();dirty=false;if(opt.pose)placeJoints()}
  else if(now-busyAt>220&&(shDirty&&opt.sh||cv.width<Math.round(cv.clientWidth*Math.min(devicePixelRatio||1,2))-1)){eco=false;resize();draw();dirty=false}
  if(now-infoAt>160&&(live||moving||effStale)){infoAt=now;effStale=false;readouts()}}
let effStale=true,lost=false;
cv.addEventListener('webglcontextlost',e=>{e.preventDefault();lost=true;embError('graphics lost');const l=$('#load');l.style.display='grid';l.innerHTML='<div><b>The graphics were interrupted</b><span>Reload the page to bring the figure back.</span></div>'});

/* ---------- camera and picking ---------- */
const ptr=new Map();let drag=null,moved=0;
cv.addEventListener('contextmenu',e=>e.preventDefault());
cv.addEventListener('pointerdown',e=>{cv.setPointerCapture(e.pointerId);ptr.set(e.pointerId,[e.clientX,e.clientY]);if(ptr.size==1)moved=0;drag={btn:e.button,shift:e.shiftKey};cv.classList.add('drag')});
cv.addEventListener('pointermove',e=>{
  if(!ptr.has(e.pointerId)){if(ready&&e.pointerType=='mouse'){const r=cv.getBoundingClientRect();queueHover(e.clientX-r.left,e.clientY-r.top)}return}
  const p=ptr.get(e.pointerId),dx=e.clientX-p[0],dy=e.clientY-p[1];moved+=Math.abs(dx)+Math.abs(dy);if(moved>6)userCam=true;
  if(ptr.size==2){const[a,b]=[...ptr.values()],d0=Math.hypot(a[0]-b[0],a[1]-b[1]);ptr.set(e.pointerId,[e.clientX,e.clientY]);const[c,d]=[...ptr.values()],d1=Math.hypot(c[0]-d[0],c[1]-d[1]);goal.dist=clamp(goal.dist*d0/(d1||1),.4,7);pan(dx/2,dy/2);return}
  ptr.set(e.pointerId,[e.clientX,e.clientY]);if(drag.btn==2||drag.shift)pan(dx,dy);else{goal.az-=dx*.0085;goal.el=clamp(goal.el+dy*.006,-1.2,1.35)}$('#tip').style.display='none'});
function pan(dx,dy){const s=goal.dist*2*Math.tan(FOV/2)/(cv.clientHeight||600),a=cam.az;goal.tx-=Math.cos(a)*dx*s;goal.tz+=Math.sin(a)*dx*s;goal.ty+=dy*s}
const at=(x,y)=>pick(x*cv.width/cv.clientWidth,y*cv.height/cv.clientHeight);
const end=e=>{if(!ptr.has(e.pointerId))return;ptr.delete(e.pointerId);cv.classList.remove('drag');if(moved<7&&ready&&ptr.size==0&&e.type=='pointerup'){const r=cv.getBoundingClientRect(),k=at(e.clientX-r.left,e.clientY-r.top);if(EMB.on)embTap(k);else select(k)}};
cv.addEventListener('pointerup',end);cv.addEventListener('pointercancel',end);
cv.addEventListener('wheel',e=>{e.preventDefault();userCam=true;goal.dist=clamp(goal.dist*Math.exp(e.deltaY*.0012),.4,7)},{passive:false});
let hq=0;
function queueHover(x,y){if(hq||EMB.on||opt.layer!='muscle'&&!opt.half&&!sel.size)return;hq=requestAnimationFrame(()=>{hq=0;const k=at(x,y),t=$('#tip');if(k){t.textContent=INFO[k][0];t.style.display='block';t.style.left=Math.min(x+14,cv.clientWidth-t.offsetWidth-6)+'px';t.style.top=y+14+'px'}else t.style.display='none';if(k!=hover){hover=k;dirty=true}})}
cv.addEventListener('pointerleave',()=>{$('#tip').style.display='none';if(hover){hover=null;dirty=true}});
const nearAz=az=>{while(az-cam.az>Math.PI)az-=2*Math.PI;while(az-cam.az<-Math.PI)az+=2*Math.PI;return az};
$('.views').onclick=e=>{const v=e.target.dataset.v;if(!v)return;userCam=false;const[a,l]=VIEWS[v];fit({az:nearAz(a),el:l})};
// look at a muscle from the side it can be seen from
function fly(id){const E=eye();let best=null;for(const r of ROWS)if(r.id==id){const f=FIB[r.f0+(r.sheet?2:0)],c=[0,0,0],n=[0,0,0];for(let j=0;j<NU;j++)for(let k=0;k<3;k++){c[k]+=X[(f.n0+j)*3+k]/NU;n[k]+=XN[(f.n0+j)*3+k]}const d=len(sub(c,E))-(r.sx>0?.02:0);if(!best||d<best.d)best={c,n:nrm(n),d,L:f.L}}
  if(!best)return;userCam=true;Object.assign(goal,{az:nearAz(Math.atan2(best.n[0],best.n[2])),el:clamp(Math.asin(clamp(best.n[1],-1,1))*.6,-.35,.55),dist:clamp(best.L*4.6,.95,2.6),tx:best.c[0]*.85,ty:best.c[1],tz:best.c[2]*.6})}

/* ---------- selecting muscles ---------- */
const rowsOf={};for(const r of ROWS)(rowsOf[r.id]=rowsOf[r.id]||[]).push(r);
const work=id=>Math.max(...rowsOf[id].map(r=>ACTV[r.i])),isTen=id=>rowsOf[id].every(r=>r.ten);
const effCol=a=>a<.15?'#7f7fa0':a<.4?'#c2496a':a<.7?'#ee6f3c':'#ffc95e';
function select(id,o={}){sel.clear();if(o.group){for(const k of KEYS)if(INFO[k][1]==o.group)sel.add(k)}else if(id)sel.add(id);
  if(o.fly){const k=[...sel];fly(k[k.length>>1])}if(sel.size&&hidden.size)for(const k of sel)if(hidden.delete(k))shDirty=true;dirty=effStale=true;renderInfo();markList()}
// flexing what is selected, without moving: on their left side, their right, or both
let fside='B';const flexable=()=>[...sel].filter(k=>!isTen(k)),ownRows=()=>flexable().flatMap(k=>rowsOf[k].filter(r=>!r.ten&&(fside=='B'||r.S==fside||r.d.mid))),ownNow=()=>Math.max(0,...ownRows().map(r=>HOLD[r.i]));
function setOwn(v){for(const r of ownRows())HOLD[r.i]=v;live=effStale=true;press($('#chipF'),ownNow()>0)}
function relaxOwn(){HOLD.fill(0);live=effStale=true;renderInfo()}
const heldNow=()=>KEYS.filter(k=>rowsOf[k].some(r=>HOLD[r.i]>0)),roomNow=()=>{const q=ownRows();return q.reduce((s,r)=>s+roomOf(r),0)/(q.length||1)};
const ownUI=k=>flexable().length?`<div class="own"><div id="sOwn"></div><div class="mt" id="mR"><span>Max here</span><i></i><span></span></div>${k&&BEST[k]?`<p class="hint">The pose sets the maximum. This muscle flexes hardest with ${esc(BEST[k].t)}.</p>`:'<p class="hint">The pose sets the maximum: a muscle that is already short flexes hardest.</p>'}<div class="seg" id="fSide" role="group" aria-label="Side to flex"><button data-s="L">Left</button><button data-s="B">Both sides</button><button data-s="R">Right</button></div><div class="chips">${k&&BEST[k]?'<button id="fBest">Go to its best pose</button>':''}<button id="fOff">Relax all</button></div></div>`:'';
function wireOwn(k){delete SL.own;press($('#chipF'),ownNow()>0);$('#chipF').hidden=!flexable().length;if(!$('#sOwn'))return;slider('#sOwn','own','Flex',0,100,()=>ownNow()*100,v=>setOwn(v/100),v=>v+'%');
  const mark=()=>{for(const b of $('#fSide').children)press(b,b.dataset.s==fside)};mark();$('#fSide').onclick=e=>{const s=e.target.dataset.s;if(!s)return;fside=s;mark();SL.own();press($('#chipF'),ownNow()>0);effStale=true};
  $('#fOff').onclick=relaxOwn;if($('#fBest'))$('#fBest').onclick=()=>{stopAnim();tweenTo(bestPose(k,fside));if(!ownNow()){setOwn(1);SL.own()}}}
$('#chipF').onclick=()=>{if(!sel.size){opt.tense=0;SL.tense();relaxOwn();return}setOwn(ownNow()>0?0:1);if(SL.own)SL.own()};
// with nothing selected, the bar over the figure says what is still flexed and offers to relax it
function idleChip(){const chip=$('#chip'),n=sel.size;$('#chipX').hidden=!n;$('#chipF').textContent=n?'Flex':'Relax';if(n)return;const h=heldNow(),t=opt.tense>0;chip.hidden=!h.length&&!t;if(chip.hidden)return;$('#chipF').hidden=false;press($('#chipF'),false);$('#chipB').innerHTML=esc(t?'Everything':INFO[h[0]][0]+(h.length>1?` + ${h.length-1} more`:''))+'<small>still flexed</small>'}
function renderInfo(){const el=$('#info'),chip=$('#chip'),n=sel.size,k=[...sel][0];chip.hidden=!n;idleChip();
  if(!n){el.innerHTML='<h2>Pick a muscle</h2><p class="hint" style="margin:4px 0 0">Tap one on the figure or in the list to see what it does and how hard it is working. Both sides light up together. Press Flex to tense it without moving.</p>'+(heldNow().length?`<p class="hint" style="margin:8px 0">Flexed now: ${heldNow().map(k=>esc(INFO[k][0])).join(', ')}.</p><div class="chips" style="margin-bottom:10px"><button id="fOff">Relax all</button></div>`:'');if($('#fOff'))$('#fOff').onclick=relaxOwn;delete SL.own;return}
  const i=INFO[k];$('#chipB').innerHTML=(n>1?esc(i[1]):esc(i[0]))+'<small></small>';
  if(n>1){el.innerHTML=`<h2>${esc(i[1])}</h2><p class="g">${n} muscles</p><p style="font-size:14.5px">${[...sel].map(q=>esc(INFO[q][0])).join(', ')}</p>${ownUI()}`;wireOwn();return}
  el.innerHTML=`<h2>${esc(i[0])}</h2><p class="g">${esc(i[1])}</p>${ownUI(k)}${isTen(k)?'':'<div class="mt" id="mW"><span>Effort</span><i></i><span></span></div><div class="mt" id="mL"><span>Length</span><i></i><span></span></div>'}<dl><dt>Action</dt><dd>${esc(i[2])}</dd><dt>Attaches</dt><dd>${esc(i[3])}</dd><dt>Train it</dt><dd>${esc(i[4])}</dd></dl>`;wireOwn(k)}
const bars={};
function renderList(){const q=$('#q').value.trim().toLowerCase();for(const k in bars)delete bars[k];
  $('#list').innerHTML=GROUPS.map(g=>{const m=KEYS.filter(k=>INFO[k][1]==g&&(!q||(INFO[k][0]+' '+g).toLowerCase().includes(q)));return m.length?`<h3>${esc(g)}<button data-g="${esc(g)}">Select group</button></h3>`+m.map(k=>`<button class="m" data-k="${k}"><span>${esc(INFO[k][0])}</span>${isTen(k)?'':'<i></i>'}</button>`).join(''):''}).join('')||'<p class="hint" style="margin-top:14px">No muscle matches that search.</p>';
  for(const b of $('#list').querySelectorAll('.m'))bars[b.dataset.k]=b;markList();effStale=true}
function markList(){for(const k in bars){bars[k].classList.toggle('on',sel.has(k));bars[k].classList.toggle('off',hidden.has(k))}}
$('#list').onclick=e=>{const b=e.target.closest('button');if(!b)return;if(b.dataset.g)select(null,{group:b.dataset.g,fly:1});else select(b.dataset.k,{fly:1})};
$('#q').oninput=renderList;$('#chipX').onclick=()=>select(null);$('#chipB').onclick=()=>{openTab('mus');$('#p-mus').scrollTop=0};
$('#bHide').onclick=()=>{for(const k of sel)hidden.add(k);sel.clear();shDirty=dirty=true;renderInfo();markList()};
$('#bShow').onclick=()=>{hidden.clear();shDirty=dirty=true;markList()};
addEventListener('keydown',e=>{if(e.key=='Escape')select(null)});
function setBar(el,v,c){el.style.setProperty('--v',(clamp(v,0,1)*100).toFixed(1)+'%');if(c)el.style.setProperty('--c',c)}
let topH='';
function readouts(){const pc=v=>Math.round(v*100)+'%';if($('#mR')){const v=roomNow();setBar($('#mR').children[1],v,'#ff7a5c');$('#mR').children[2].textContent=pc(v)+(v>.93?', its best':'')}
  if(sel.size==1){const k=[...sel][0];if(!isTen(k)){const w=work(k),r=rowsOf[k].reduce((a,b)=>ACTV[b.i]>ACTV[a.i]+.01?b:a),s=STR[r.i];$('#chipB small').textContent=pc(w)+' effort';const a=$('#mW'),b=$('#mL');
      if(a){setBar(a.children[1],w,effCol(w));a.children[2].textContent=pc(w);setBar(b.children[1],(s-.4)/1.2,'#35c6ff');b.children[2].textContent=pc(s)+(s>1.04?', stretched':s<.96?', shortened':', at rest')}}}
  if(!$('#p-mus').hidden)for(const k in bars){const i=bars[k].children[1];if(i){const w=work(k);setBar(i,w,effCol(w))}}
  if(!$('#p-pose').hidden||opt.eff){const t=KEYS.filter(k=>!isTen(k)).map(k=>[k,work(k)]).sort((a,b)=>b[1]-a[1]).slice(0,5);
    if(!$('#p-pose').hidden){const h=t.map(q=>q[0]).join();const el=$('#top5');if(h!=topH){topH=h;el.innerHTML=t.map(([k])=>`<button class="m" data-k="${k}"><span>${esc(INFO[k][0])}</span><i></i></button>`).join('')}t.forEach(([k,w],i)=>setBar(el.children[i].children[1],w,effCol(w)))}
    if(opt.eff)$('#eff ol').innerHTML=t.slice(0,4).map(([k,w])=>`<li><span>${esc(INFO[k][0])}</span><b>${pc(w)}</b></li>`).join('')}
  if(EMB.nat)edPush()}
$('#top5').onclick=e=>{const b=e.target.closest('.m');if(b)select(b.dataset.k)};

/* ---------- sliders ---------- */
const SL={};
function slider(host,id,label,min,max,get,set,fmt=v=>v,big){const l=document.createElement('label');l.className='sl'+(big?' big':'');l.innerHTML=`<span>${esc(label)}</span><input type="range" id="s-${id}" min="${min}" max="${max}" step="1"><output></output>`;$(host).appendChild(l);const i=l.children[1],o=l.children[2];
  const show=()=>{const v=get(),z=min<0?-min/(max-min):0,p=(v-min)/(max-min),a=Math.min(z,p),w=Math.abs(p-z);if(+i.value!=Math.round(v))i.value=v;o.textContent=fmt(Math.round(v));i.style.setProperty('--w',(w*100).toFixed(1)+'%');i.style.setProperty('--o',w>.998?'0':(a/(1-w)*100).toFixed(1)+'%')};
  i.oninput=()=>{set(+i.value);show()};SL[id]=show;show();return i}
const sign=v=>v>0?'+'+v:v<0?'−'+-v:'0';

/* ---------- build ---------- */
const Z=(o)=>o||{};
const BODIES={ // muscle, fat in percent, frame, regions, where fat goes
 'Average':[50,21],'Slight':[24,12,{height:172,shoulders:-25}],'Runner':[34,7,{legs:35,shoulders:-15,arms:15},{calves:30,thighs:18,arms:-20,chest:-20}],
 'Swimmer':[58,10,{height:188,shoulders:45,torso:30,arms:35,hips:-15},{shoulders:25,back:35,thighs:-12}],
 'Gymnast':[70,7,{height:167,shoulders:30,legs:-20},{shoulders:45,arms:40,core:25,thighs:-10}],
 'Bodybuilder':[95,5,{height:178,shoulders:35,hips:-10},{back:10,shoulders:15,thighs:15}],
 'Strongman':[92,29,{height:192,shoulders:45,hips:35,torso:15},{core:35,back:25,neck:35},-40],
 'Comic hero':[88,8,{height:193,shoulders:90,hips:-30,legs:45,head:-45},{shoulders:40,chest:30,back:30,arms:20}],
 'Brute':[100,18,{height:205,shoulders:100,torso:40,legs:-65,arms:60,head:-55},{neck:80,back:55,shoulders:55,arms:45,fore:60,thighs:-20},-30],
 'Lanky':[22,10,{height:198,shoulders:-20,hips:-20,legs:60,arms:60,torso:10,head:-20},{fore:-10}],
 'Pear':[38,30,{height:170,hips:45,shoulders:-25},{},90],
 'Heavy':[52,40,{height:176,hips:25},{},-60]};
// the same type on a female body: shorter, and a healthy body fat for the same leanness
const femFat=f=>Math.round(f+9-f*.08),femH=13;
const bodyOf=([mass,fat,fr,reg,place=0],fem=build.fem>.5?1:0)=>({fem,bust:45,mass,fat:fem?clamp(femFat(fat),4,45):fat,place,fr:Object.fromEntries(Object.entries(FRAME).map(([k,v])=>[k,(Z(fr)[k]??v[3])-(k=='height'?femH*fem:0)])),reg:Object.fromEntries(Object.keys(REG).map(k=>[k,Z(reg)[k]??0]))});
const copyB=b=>({fem:b.fem,bust:b.bust,mass:b.mass,fat:b.fat,place:b.place,fr:{...b.fr},reg:{...b.reg}});
const past=[];let bt=null;
const remember=()=>{past.push(copyB(bt?bt.b:build));if(past.length>40)past.shift();$('#bUndo').disabled=false};
function syncBuild(){for(const k of['mass','fat','place','bust'])SL[k]();showSex(bt?bt.b.fem:build.fem);showKg();for(const k in FRAME)SL['f-'+k]();for(const k in REG)SL['r-'+k]()}
function applyBuild(){rebase();restWidths();settle=true;simDirty=shDirty=true;keep()}
function morph(b){markBody();if(calm||!ready){Object.assign(build,copyB(b));if(ready)applyBuild();syncBuild();if(!userCam)fit();return}bt={a:copyB(build),b,t0:performance.now()}}
function stepBuild(now){if(!bt)return false;const u=clamp((now-bt.t0)/520,0,1),e=u*u*(3-2*u),{a,b}=bt;build.mass=mix(a.mass,b.mass,e);build.fem=mix(a.fem,b.fem,e);build.bust=mix(a.bust,b.bust,e);build.fat=mix(a.fat,b.fat,e);build.place=mix(a.place,b.place,e);for(const k in b.fr)build.fr[k]=mix(a.fr[k],b.fr[k],e);for(const k in b.reg)build.reg[k]=mix(a.reg[k],b.reg[k],e);applyBuild();if(!userCam)fit();syncBuild();if(u>=1){bt=null;keep()}return true}
let bodyK='';const markBody=k=>{bodyK=k||bodyK;for(const b of $('#bodies').children){b.classList.toggle('on',b.dataset.b==bodyK);if(b.dataset.b==bodyK)intoView(b)}};
function intoView(b){const h=b.parentNode,r=b.getBoundingClientRect(),p=h.getBoundingClientRect();if(h.scrollWidth>h.clientWidth+4)h.scrollTo({left:h.scrollLeft+r.left-p.left-(p.width-r.width)/2,behavior:calm?'auto':'smooth'})}
$('#bodies').innerHTML=Object.keys(BODIES).map(k=>`<button data-b="${k}">${k}</button>`).join('');
$('#bodies').onclick=e=>{const k=e.target.dataset.b;if(!k)return;remember();bodyK=k;morph(bodyOf(BODIES[k]))};
function showSex(f){for(const b of $('#sex').children)press(b,(b.dataset.s=='f')==f>.5);$('#s-bust').closest('.sl').hidden=f<=.5;if($('#s-hairC'))$('#s-hairC').closest('.sl').hidden=f<=.5||!opt.hair;$('#tHair').hidden=$('#tBr').hidden=f<=.5}
// same settings on the other body; a preset switches to its own version, anything else keeps its sliders
$('#sex').onclick=e=>{const k=e.target.dataset.s;if(!k)return;const f=k=='f'?1:0,cur=bt?bt.b:build;if((cur.fem>.5)==!!f)return;remember();let b;if(BODIES[bodyK])b=bodyOf(BODIES[bodyK],f);else{b=copyB(cur);b.fem=f;b.fat=clamp(f?femFat(b.fat):Math.round((b.fat-9)/.92),4,45);b.fr.height=clamp(b.fr.height+(f?-femH:femH),150,210)}morph(b)};
$('#bUndo').onclick=()=>{const b=past.pop();$('#bUndo').disabled=!past.length;if(b){bodyK='-';morph(b)}};
$('#bRand').onclick=()=>{remember();const g=s=>clamp(Math.round((Math.random()+Math.random()+Math.random()-1.5)/1.5*s*1.7),-100,100),b=bodyOf([0,0]),w=b.fem;b.bust=w?Math.round(15+Math.random()*60):45;b.mass=Math.round(18+Math.random()*78);b.fat=Math.round(5+w*8+Math.pow(Math.random(),1.6)*(36-w*6));b.place=g(80);for(const k in b.fr)b.fr[k]=k=='height'?Math.round(156-w*4+Math.random()*(48-w*14)):g(60);for(const k in b.reg)b.reg[k]=g(40);bodyK='-';morph(b)};
const own=f=>v=>{if(bt){Object.assign(build,copyB(bt.b));bt=null}f(v);bodyK='-';markBody();applyBuild();showKg();if(!userCam)fit()};
const showKg=()=>{const w=weight(),f=w*build.fat/100;$('#kg').textContent=`About ${Math.round(w)} kg. ${Math.round(f)} kg of that is fat, which takes up ${Math.round(f/FATD)} liters.`};
slider('#sMain','mass','Muscle',0,100,()=>build.mass,own(v=>build.mass=v),undefined,1);
const peel=()=>{if(opt.layer=='muscle')setLayer('fat')}; // fat changes are invisible on bare muscle
slider('#sMain','fat','Body fat',4,45,()=>build.fat,own(v=>{build.fat=v;peel()}),v=>v+'%',1);
slider('#sMain','place','Fat gathers on',-100,100,()=>build.place,own(v=>{build.place=v;peel()}),v=>v<-20?'Belly':v>20?'Hips':'Evenly');
slider('#sMain','bust','Bust',0,100,()=>build.bust,own(v=>{build.bust=v;peel()}));
for(const[k,[n,a,b,,u]]of Object.entries(FRAME))slider('#sFr','f-'+k,n,a,b,()=>build.fr[k],own(v=>build.fr[k]=v),u?v=>v+' '+u:sign);
for(const k in REG)slider('#sReg','r-'+k,REGN[k],-100,100,()=>build.reg[k],own(v=>build.reg[k]=v),sign);
$('#p-build').addEventListener('pointerdown',e=>{if(e.target.type=='range')remember()});
$('#p-build').addEventListener('keydown',e=>{if(e.target.type=='range'&&!e.repeat&&/Arrow|Home|End|Page/.test(e.key))remember()});

/* ---------- pose ---------- */
const JW=$('#joints');
BONES.forEach((b,i)=>{if(!b.t)return;const e=document.createElement('button');e.className='jt';e.title=b.n;e.tabIndex=-1;e.setAttribute('aria-label','Bend '+b.n);e.dataset.i=i;JW.appendChild(e);b.el=e});
$('#jSel').innerHTML=BONES.map((b,i)=>b.t?`<option value="${i}">${b.n}</option>`:'').join('');$('#jSel').value=BI.shoulderL;
function scr(p){const V=viewProj(),x=V[0]*p[0]+V[4]*p[1]+V[8]*p[2]+V[12],y=V[1]*p[0]+V[5]*p[1]+V[9]*p[2]+V[13],w=V[3]*p[0]+V[7]*p[1]+V[11]*p[2]+V[15];return[(x/w*.5+.5)*cv.clientWidth,(.5-y/w*.5)*cv.clientHeight]}
function placeJoints(){const cur=+$('#jSel').value;BONES.forEach((b,i)=>{if(!b.el)return;const q=scr(JP[i]);b.el.style.transform=`translate(${q[0].toFixed(1)}px,${q[1].toFixed(1)}px)`;b.el.classList.toggle('on',i==cur)})}
let whyT=0;function setA(i,a,v){let w=moveJoint(i,a,v);const m=mirB(i);if(opt.mir&&m>=0){Object.assign(BONES[m].a,BONES[i].a);const S=BONES[i].k.slice(-1),O=S=='L'?'R':'L';for(const k of['knee','ankle'])Object.assign(BONES[BI[k+O]].a,BONES[BI[k+S]].a)}
  if(w||performance.now()-whyT>1600){$('#jWhy').textContent=w;if(w)whyT=performance.now()}}
let jShow=[];
function renderJS(){$('#jSl').innerHTML=$('#jWhy').textContent='';const i=+$('#jSel').value,b=BONES[i];jShow=JT[b.t].d.map(([a,l,mn,mxx])=>{slider('#jSl','j-'+a,l,mn,mxx,()=>BONES[i].a[a]||0,v=>{stopAnim();setA(i,a,v);poseChanged()},v=>v+(a=='g'?'%':'°'));return'j-'+a})}
const syncJS=()=>{if(!$('#p-pose').hidden)for(const k of jShow)SL[k]()};
$('#jSel').onchange=()=>{renderJS();if(opt.pose)placeJoints()};
let jd=null;
JW.addEventListener('pointerdown',e=>{if(!e.target.closest('.jt'))return;e.preventDefault();e.target.setPointerCapture(e.pointerId);stopAnim();
  const r=cv.getBoundingClientRect();let i=0,m=1e9;BONES.forEach((b,k)=>{if(!b.el)return;const q=scr(JP[k]),d=Math.hypot(q[0]+r.left-e.clientX,q[1]+r.top-e.clientY);if(d<m){m=d;i=k}}); // dots can overlap: take the nearest
  jd={i,x:e.clientX,y:e.clientY};$('#jSel').value=jd.i;renderJS();placeJoints()});
JW.addEventListener('pointermove',e=>{if(!jd)return;const dx=e.clientX-jd.x,dy=e.clientY-jd.y;jd.x=e.clientX;jd.y=e.clientY;dragJoint(jd.i,dx,dy)});
for(const t of['pointerup','pointercancel'])JW.addEventListener(t,()=>jd=null);
// turn the joint so that the end of the limb follows the finger
function dragJoint(i,dx,dy){const b=BONES[i],ax=JT[b.t].drag,eb=b.eb?BI[b.eb]:i,tipAt=()=>scr(ptB(eb,b.end)),e0=(solveFK(),tipAt()),J=ax.map(a=>{const o=b.a[a]||0,h=o<60?18:-18;b.a[a]=o+h;solveFK();const e=tipAt();b.a[a]=o;return[(e[0]-e0[0])/h,(e[1]-e0[1])/h]}); // a wide look ahead, so a straight limb can be lifted as well as pushed
  if(ax.length==1){const j=J[0];setA(i,ax[0],(b.a[ax[0]]||0)+(j[0]*dx+j[1]*dy)/(j[0]*j[0]+j[1]*j[1]+.3))}
  else{const[a,c]=J,l=.3,m=a[0]*a[0]+a[1]*a[1]+l,n=a[0]*c[0]+a[1]*c[1],p=c[0]*c[0]+c[1]*c[1]+l,r=a[0]*dx+a[1]*dy,s=c[0]*dx+c[1]*dy,D=m*p-n*n,v0=(b.a[ax[0]]||0)+(p*r-n*s)/D,v1=(b.a[ax[1]]||0)+(m*s-n*r)/D;setA(i,ax[0],v0);setA(i,ax[1],v1)}
  poseChanged();syncJS()}
function showJoints(on){opt.pose=on;JW.hidden=!on;press($('#tPose'),on);press($('#vPose'),on);if(on)placeJoints()}
$('#tPose').onclick=$('#vPose').onclick=()=>showJoints(!opt.pose);
$('#tMir').onclick=()=>{opt.mir=!opt.mir;press($('#tMir'),opt.mir)};
// target angles: keys without L or R apply to both sides
const POSES={'Relaxed':{},'Arms up':{shoulder:{z:165},elbow:{x:12}},'Double biceps':{shoulder:{z:86,y:75},elbow:{x:122},wrist:{x:38,g:100},hip:{z:8}},
 'Power stance':{hip:{z:15},shoulder:{z:24,x:6,y:-10},elbow:{x:38,y:60},wrist:{g:100},girdle:{z:4},chest:{x:-6}},
 'Guard':{hipL:{x:24,z:8},kneeL:{x:22},ankleL:{x:-2},hipR:{x:-10,z:12},kneeR:{x:18},ankleR:{x:-8},shoulderL:{x:62,z:10},elbowL:{x:98,y:90},shoulderR:{x:42,z:12},elbowR:{x:125,y:90},wrist:{g:100},waist:{x:8},chest:{y:-16},neck:{x:6,y:10}},
 'Squat':{hip:{x:100,z:12},knee:{x:115},ankle:{x:-22},waist:{x:28},shoulder:{x:85}},
 'Stride':{hipL:{x:28},kneeL:{x:12},hipR:{x:-18},kneeR:{x:35},ankleR:{x:18},shoulderL:{x:-22},shoulderR:{x:28},elbow:{x:35},wrist:{g:45}},
 'Twist':{chest:{y:28},waist:{y:12},neck:{y:30}}};
const target=def=>{const T=BONES.map(()=>({x:0,y:0,z:0}));for(const k in def)for(const i of BI[k]!==undefined?[BI[k]]:[BI[k+'L'],BI[k+'R']])Object.assign(T[i],def[k]);return T};
let tw=null,anim=null,kgMine=false,speed=100;
const tweenTo=(T,ms=650)=>{$('#jWhy').textContent='';tw={F:BONES.map(b=>({...b.a})),T,t0:performance.now(),ms:calm?1:ms}};
function stopAnim(){tw=null;brace={};if(squeeze){squeeze=0;live=true}if(anim){anim=null;for(const b of $('#moves').children)b.classList.remove('on')}}
const setKg=v=>{handKg=v;gripScale();if(ready){settle=false;simDirty=true}};
$('#pres').innerHTML=Object.keys(POSES).map(k=>`<button data-p="${k}">${k}</button>`).join('');
$('#pres').onclick=e=>{const k=e.target.dataset.p;if(!k)return;stopAnim();tweenTo(target(POSES[k]))};
$('#bRest').onclick=()=>{stopAnim();tweenTo(target({}))};
// looping movements. per: seconds for one round, kg: usual weight in each hand, f(e, phase): joint angles for 0 to 1 of the way up
const ease=t=>.5-.5*Math.cos(t*2*Math.PI);
const MOVES={
 'Flex and relax':{per:2.4,hold:true},
 'Biceps curl':{per:2.6,kg:9,f:e=>({elbow:{x:8+124*e},shoulder:{x:10*e,z:-5},wrist:{x:12*e}})},
 'Shoulder press':{per:2.8,kg:12,f:e=>({shoulder:{x:52+34*e,z:62+72*e,y:20*(1-e)},elbow:{x:112*(1-e)+6}})},
 'Lateral raise':{per:2.6,kg:5,f:e=>({shoulder:{z:6+82*e},elbow:{x:14,y:80}})},
 'Triceps extension':{per:2.6,kg:6,f:e=>({shoulder:{x:168},elbow:{x:122-114*e,y:80}})},
 'Squat':{per:3.2,kg:0,f:e=>({hip:{x:100*e,z:4+8*e},knee:{x:115*e},ankle:{x:-22*e},waist:{x:28*e},shoulder:{x:85*e}})},
 'Deadlift':{per:3.4,kg:24,f:e=>({hip:{x:42*e},knee:{x:34*e},ankle:{x:-3*e},waist:{x:52*e},chest:{x:14*e},shoulder:{x:74*e,z:-6},elbow:{x:3,y:80},neck:{x:-18*e}})},
 'Calf raise':{per:2.2,kg:0,f:e=>({ankle:{x:42*e}})},
 'Standing crunch':{per:2.6,kg:0,brace:{rect:.85,eobl:.55,iobl:.5},f:e=>({waist:{x:45*e},chest:{x:30*e},neck:{x:25*e}})},
 'Walk':{per:1.25,kg:0,f:(e,ph)=>{const s=Math.sin(ph*2*Math.PI),c=Math.cos(ph*2*Math.PI),k=v=>Math.max(0,v),st=(s,c)=>({x:20*s+7+10*k(c)});
   return{hipL:st(s,c),hipR:st(-s,-c),kneeL:{x:8+52*Math.pow(k(c),1.4)},kneeR:{x:8+52*Math.pow(k(-c),1.4)},ankleL:{x:4-6*c+16*k(-s)*k(c+.4)},ankleR:{x:4+6*c+16*k(s)*k(-c+.4)},shoulderL:{x:-24*s},shoulderR:{x:24*s},elbow:{x:24},wrist:{g:40},waist:{y:-6*s,x:3},chest:{y:9*s}}}}};
$('#moves').innerHTML=Object.keys(MOVES).map(k=>`<button data-m="${k}">${k}</button>`).join('');
$('#moves').onclick=e=>{const b=e.target.closest('button');if(!b)return;const k=b.dataset.m,was=anim&&anim.k==k;stopAnim();if(MOVES[k].hold){if(!was){anim={k,ph:0,last:0};b.classList.add('on')}return}if(was){tweenTo(target({}));return}
  if(!kgMine){setKg(MOVES[k].kg);SL.kg()}const M=MOVES[k];tweenTo(target(M.f(ease(0),0)),380);anim={k,ph:0,last:0};b.classList.add('on');intoView(b)};
function stepPose(now){
  if(MOT)return motionStep(now); // a movement from the app
  if(tw){const u=clamp((now-tw.t0)/tw.ms,0,1),e=u*u*(3-2*u);BONES.forEach((b,i)=>{for(const a of b.t=='wrist'?['x','y','z','g']:['x','y','z'])b.a[a]=mix(tw.F[i][a]||0,tw.T[i][a]||0,e)});poseChanged();syncJS();if(u>=1)tw=null;return true}
  if(anim){const M=MOVES[anim.k];anim.ph=(anim.ph+(anim.last?Math.min(now-anim.last,60):0)/1000/M.per*speed/100)%1;anim.last=now;if(M.hold){const p=anim.ph;squeeze=p<.08?p/.08:p<.5?1:p<.58?(.58-p)/.08:0;live=true;return true}brace=M.brace||{};braceBy=ease(anim.ph);const T=target(M.f(braceBy,anim.ph));BONES.forEach((b,i)=>{b.a=T[i]});poseChanged();syncJS();return true}
  return false}
slider('#sMove','kg','In each hand',0,60,()=>handKg,v=>{kgMine=true;setKg(v)},v=>v?v+' kg':'Empty');
slider('#sMove','spd','Speed',20,200,()=>speed,v=>speed=v,v=>v+'%');
slider('#sMove','tense','Flex everything',0,100,()=>opt.tense*100,v=>{opt.tense=v/100;live=true;idleChip()},v=>v+'%');

/* ---------- look ---------- */
function setLayer(l){opt.layer=l;for(const b of $('#layer').children)press(b,b.dataset.l==l);shDirty=dirty=true;keep()}
$('#layer').onclick=e=>{if(e.target.dataset.l)setLayer(e.target.dataset.l)};
const tog=(id,key,f)=>{for(const q of id.split(','))$(q).onclick=()=>{opt[key]=!opt[key];for(const p of id.split(','))press($(p),opt[key]);if(f)f();dirty=true;keep()}};
const showEff=()=>{$('#eff').hidden=!opt.eff;effStale=true;if(opt.eff&&opt.layer!='muscle')setLayer('muscle')};
tog('#tEff,#vEff','eff',showEff);tog('#tFib','fib');tog('#tLine','line',()=>{if(opt.line&&opt.layer!='muscle')setLayer('muscle')});tog('#tHalf','half',()=>{shDirty=true;if(opt.half&&opt.layer=='muscle')setLayer('skin')});tog('#tSh','sh',()=>shDirty=true);tog('#tIso','iso');
slider('#sLook','laz','Light from',-180,180,()=>light.az,v=>{light.az=v;shDirty=dirty=true},v=>v+'°');
slider('#sLook','lel','Light height',-10,85,()=>light.el,v=>{light.el=v;shDirty=dirty=true},v=>v+'°');
const lookSet=k=>v=>{opt[k]=v/100;if(opt.layer!='skin')setLayer('skin');dirty=true;keep()};
slider('#sLook','tone','Skin tone',0,100,()=>opt.tone*100,lookSet('tone'));
slider('#sLook','hairC','Hair color',0,100,()=>opt.hairC*100,lookSet('hairC'));
tog('#tBr','breast',()=>{if(opt.breast&&opt.layer!='muscle'&&!opt.half)setLayer('muscle')});tog('#tHair','hair',()=>{shDirty=true;showSex(build.fem);if(opt.layer!='skin')setLayer('skin');keep()});showSex(build.fem);

/* ---------- panel ---------- */
function openTab(t){for(const b of document.querySelectorAll('.tabs [role=tab]')){const on=b.dataset.t==t;b.setAttribute('aria-selected',on);b.tabIndex=on?0:-1;$('#p-'+b.dataset.t).hidden=!on}shut(false);effStale=true;if(t=='pose')syncJS()}
const shut=v=>{$('#app').classList.toggle('shut',v);$('#fold').setAttribute('aria-expanded',!v)};
$('.tabs').onclick=e=>{const b=e.target.closest('button');if(!b)return;if(b.id=='fold')shut(!$('#app').classList.contains('shut'));else openTab(b.dataset.t)};
$('.tabs').onkeydown=e=>{const d={ArrowRight:1,ArrowLeft:-1}[e.key];if(!d||!e.target.dataset.t)return;const T=['build','pose','mus','look'],n=T[(T.indexOf(e.target.dataset.t)+d+4)%4];openTab(n);$('#t-'+n).focus()};

/* the body you made is still there next time, on this device */
let kt=0;const keep=()=>{if(EMB.on)return;clearTimeout(kt);kt=setTimeout(()=>{const j=savedNow();if(EMB.host)hostSave(j);else try{localStorage.setItem('muscle-generator',j)}catch(e){}},400)}; // in the app, the app keeps it
try{applySaved(EMB.host?hostState():JSON.parse(localStorage.getItem('muscle-generator')||'null'),true)}catch(e){}
markBody();syncBuild();SL.tone();renderJS();renderInfo();renderList();resize();fit({az:.5,el:.05});Object.assign(cam,goal);ro.observe(cv);
buildAll().then(()=>{live=simDirty=true;requestAnimationFrame(loop);embReady()}).catch(err=>{embError(err.message);$('#load').innerHTML='<div><b>The figure could not be built</b><span>'+esc(err.message)+'</span></div>';console.error(err)});
