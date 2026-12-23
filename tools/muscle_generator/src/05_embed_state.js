/* ---------- when the page lives inside the FitnessSuperNova app ----------
   The app shows the page in a WebView and talks to it through window.FSNHost (Android) and window.FSN (see 70_embed.js).
   on: the bare figure (no panel); otherwise the whole generator, to shape one's own avatar. Opened in a browser, nothing changes. */
// a movement from the app puts the whole body somewhere in the room (on a bench, hanging from a bar): the pelvis there, then the
// joints as usual. sides: weight drawn in each hand (null: handKg in both). See 75_motion.js
const ROOT={on:false,R:new Float64Array([1,0,0,0,1,0,0,0,1]),J:[0,.93,0]},HANDS={side:null};
const EMB={on:false,ctl:{},paused:false,tint:null,blink:null,deep:false,pickable:true,host:typeof window.FSNHost=='object'&&!!window.FSNHost};
EMB.on=EMB.host; // in the app it starts as the bare figure (and keeps nothing until the user opens the editor)
