/* ---------- the editor as part of the app ----------
   In mode 'native' the page is the editor's figure only (with its overlays: layers, views, the selected muscle, the joint
   dots); the app draws the panel (Build, Pose, Muscles, Look) itself. It runs the panel's controls through FSN.ed(cmd, arg),
   which uses the page's own handlers, so everything behaves as in the page's panel, and hears back:
     {type:'edcat', groups:[{g, m:[[id, name, tendon]]}], joints:[[bone, name]]}   once, when the editor opens
     {type:'ed', ...}   the panel's state, whenever it changes (see edState)
   Commands: tab t · sex 'm'|'f' · body name · rand · undo · sl {id, v, first} (any slider: mass, fat, place, bust, f-*, r-*,
   kg, spd, tense, j-*, own, laz, lel, tone) · pose name · rest · move name · tog id (tMir tPose tEff tFib tLine tHalf tSh tIso tBr)
   · joint bone · select id · group name · clear · side 'L'|'B'|'R' · best · relax · hide · showAll · layer l · view v */
const BUILD_SL=id=>/^(mass|fat|place|bust|f-|r-)/.test(id);
const TOGS=['tMir','tPose','tEff','tFib','tLine','tHalf','tSh','tIso','tBr'];
let edTab='build',edLast='',edT=0;
const btn=(host,key,v)=>[...$(host).children].find(b=>b.dataset[key]==v);
FSN.ed=(cmd,a)=>{if(!ready)return;switch(cmd){
  case'tab':edTab=a;openTab(a);break;
  case'sex':$('#sex').onclick({target:{dataset:{s:a}}});break;
  case'body':{const b=btn('#bodies','b',a);if(b)$('#bodies').onclick({target:b});break}
  case'rand':$('#bRand').onclick();break;
  case'undo':if(!$('#bUndo').disabled)$('#bUndo').onclick();break;
  case'sl':{const i=$('#s-'+a.id);if(!i)break;if(a.first&&BUILD_SL(a.id))remember();i.value=a.v;i.oninput();break}
  case'pose':{const b=btn('#pres','p',a);if(b)$('#pres').onclick({target:b});break}
  case'rest':$('#bRest').onclick();break;
  case'move':{const b=btn('#moves','m',a);if(b)$('#moves').onclick({target:b});break}
  case'tog':if(TOGS.includes(a)&&!$('#'+a).hidden)$('#'+a).onclick();break;
  case'joint':$('#jSel').value=a;$('#jSel').onchange();break;
  case'select':select(a,{fly:1});break;
  case'group':select(null,{group:a,fly:1});break;
  case'clear':select(null);break;
  case'side':if($('#fSide'))$('#fSide').onclick({target:{dataset:{s:a}}});break;
  case'best':if($('#fBest'))$('#fBest').onclick();break;
  case'relax':relaxOwn();break;
  case'hide':$('#bHide').onclick();break;
  case'showAll':$('#bShow').onclick();break;
  case'layer':if(['muscle','fat','skin'].includes(a))setLayer(a);break;
  case'view':$('.views').onclick({target:{dataset:{v:a}}});break}
  dirty=true;edPush(true)};

// what the panel shows now
function edState(){for(const k in SL)SL[k]();
  const sl={};for(const l of document.querySelectorAll('aside .sl')){const i=l.querySelector('input');if(!i||!i.id)continue;
    sl[i.id.slice(2)]={l:l.children[0].textContent,min:+i.min,max:+i.max,v:+i.value,t:l.querySelector('output').textContent,h:l.hidden}}
  const tog={};for(const id of TOGS)tog[id]=[$('#'+id).getAttribute('aria-pressed')=='true',!$('#'+id).hidden];
  const on=host=>[...$(host).children].filter(b=>b.classList.contains('on')).map(b=>b.dataset.b||b.dataset.m)[0]||null;
  const k=[...sel][0],n=sel.size,i=k&&INFO[k],own=flexable().length>0;
  const s=!n?null:n>1?{ids:[...sel],name:INFO[k][1],group:n+' muscles',list:[...sel].map(q=>INFO[q][0]).join(', '),own}:
    {ids:[k],name:i[0],group:i[1],action:i[2],attach:i[3],train:i[4],ten:isTen(k),own,work:isTen(k)?0:work(k),len:(()=>{if(isTen(k))return 1;const r=rowsOf[k].reduce((a,b)=>ACTV[b.i]>ACTV[a.i]+.01?b:a);return STR[r.i]})(),best:BEST[k]?BEST[k].t:null};
  if(s&&own){s.room=roomNow();s.side=fside;s.flex=ownNow()}
  const top=edTab=='pose'||opt.eff?KEYS.filter(q=>!isTen(q)).map(q=>[q,INFO[q][0],+work(q).toFixed(3)]).sort((a,b)=>b[2]-a[2]).slice(0,5):[];
  const wk=edTab=='mus'?Object.fromEntries(KEYS.filter(q=>!isTen(q)).map(q=>[q,+work(q).toFixed(2)])):null;
  const j=+$('#jSel').value;
  return{type:'ed',tab:edTab,fem:(bt?bt.b:build).fem>.5,body:on('#bodies'),bodies:Object.keys(BODIES),undo:!$('#bUndo').disabled,kg:$('#kg').textContent,
    frame:Object.keys(FRAME).map(q=>'f-'+q),reg:Object.keys(REG).map(q=>'r-'+q),sl,tog,poses:Object.keys(POSES),moves:Object.keys(MOVES),move:on('#moves'),
    joint:j,axes:jShow,why:$('#jWhy').textContent,top,sel:s,held:heldNow().map(q=>INFO[q][0]),hidden:hidden.size,work:wk,layer:opt.layer}}
function edPush(now){if(!EMB.nat)return;const t=performance.now();if(!now&&t-edT<150)return;edT=t;const j=JSON.stringify(edState());if(j==edLast)return;edLast=j;post(JSON.parse(j))}
function edStart(){edLast='';openTab(edTab);post({type:'edcat',groups:GROUPS.map(g=>({g,m:KEYS.filter(k=>INFO[k][1]==g).map(k=>[k,INFO[k][0],isTen(k)])})).filter(x=>x.m.length),
  joints:BONES.map((b,i)=>b.t?[i,b.n]:null).filter(Boolean)});edPush(true)}
