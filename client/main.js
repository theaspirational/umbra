// SPDX-License-Identifier: MPL-2.0
let showPerf=false,actx,gain,thrum,voice,visible='',lastFrame=0,perfStart=0;
function bell(h,d=1,delay=0){
 if(!actx||muted||actx.state!=='running')return;
 let o=actx.createOscillator(),a=actx.createGain(),t=actx.currentTime+delay;
 o.frequency.value=h;a.gain.setValueAtTime(.00001,t);a.gain.exponentialRampToValueAtTime(.047,t+.052);a.gain.exponentialRampToValueAtTime(.0001,t+d);
 o.connect(a);a.connect(gain);o.start(t);o.stop(t+d+.1)
}
function audioState(){
 $('audio').setAttribute('aria-pressed',String(!muted))
}
function listen(){
 if(muted||document.hidden||actx?.state==='running')return;
 try{
  if(!actx){
   actx=new(window.AudioContext||window.webkitAudioContext)();
   gain=actx.createGain();gain.gain.value=.54;gain.connect(actx.destination);
   thrum=actx.createGain();thrum.gain.value=.03;thrum.connect(gain);
   for(let h of [55,82.41,110.12,164.81,220.21]){
    let o=actx.createOscillator();o.frequency.value=h;o.connect(thrum);o.start();if(h===55)voice=o
   }
  }
  actx.resume().catch(()=>{})
 }catch{muted=true;audioState()}
}
function sound(){
 muted=!muted;audioState();
 if(muted)actx?.suspend();else{listen();bell(440);bell(659,1.3,.14)}
}
for(let event of ['pointerdown','pointerup','keydown','touchend'])addEventListener(event,e=>{
 if(e.target!==$('audio')&&e.code!=='KeyV')listen()
},{passive:true});
function clearInput(){keys.clear();boostFinger=null;touches.clear();pinch=slide=tapped=null}
function info(){
 if(visible==='journey')memoryNote();
 if(visible)$('stats').textContent=stat;if(visible==='carry')showChain();
 if(visible==='help'){let s=!online?link?'Only your own devices hear from this one.':'Offline. Nothing is sent.':connected()?'You are '+callsign(pilotID)+'. '+(pilots.size?'Here now: '+[...pilots.values()].slice(0,12).map(p=>p.call).join(', ')+'.':'Nobody else is here right now.'):'Connecting…';if($('who').textContent!==s)$('who').textContent=s}
}
function panel(x=''){
 visible=x;clearInput();$('shade').hidden=!visible;$('guide').hidden=x!=='help';
 $('buttons').inert=!!x||resting();$('universe').hidden=x!=='journey';$('passage').hidden=x!=='gate';$('move').hidden=x!=='carry';
 if(choice&&x!=='carry'){choice=null;leave('Not linked. Open Your devices to try again.')}
 offer=0;$('back').hidden=false;
 if(x==='journey')showArchive();if(x==='carry')carry();
 if(x){$('panel').scrollTop=0;$('close').focus();info()}
 else{document.activeElement?.blur();lastFrame=0}
}
function toggleMap(){
 if(adrift())homeView();else setDepth(deepest())
}
$('journey').onclick=()=>panel('journey');
for(let id of ['help','audio','boost','home','nest','friend','forge','chat']){
 let b=$(id);b.onmouseenter=()=>hover=id;b.onmouseleave=()=>hover='';
 b.oncontextmenu=e=>e.preventDefault();
 b.onclick=e=>{
  if(id==='help')panel(id);
  if(id==='audio')sound();
  if(id==='home')homeView();
  if(id==='nest')goHome();
  if(id==='forge')forge();
  if(id==='chat')return openTalk();
  if(id==='friend')shareHome();
  if(id==='boost'&&!e.detail){boostFinger=-1;setTimeout(()=>{if(boostFinger===-1)boostFinger=null},420)}
  b.blur()
 }
}
$('boost').onpointerdown=e=>{if(e.button!==0)return;boostFinger=e.pointerId;$('boost').setPointerCapture(e.pointerId)};
$('boost').onlostpointercapture=()=>{boostFinger=null};
$('close').onclick=$('back').onclick=()=>panel();
$('shade').onclick=e=>{if(e.target===$('shade'))panel()};
$('meter').onchange=()=>showPerf=$('meter').checked;
$('net').checked=online;$('net').onchange=()=>setOnline($('net').checked);
$('talks').checked=chatOn;$('talks').onchange=()=>{chatOn=$('talks').checked;saveLocal('chat',chatOn?'1':'0')};
$('eco').onchange=()=>{low=$('eco').checked;resize()};
addEventListener('keydown',e=>{
 if(e.target===$('say')){if(e.code==='Escape')closeTalk();return}
 if(e.code==='Escape'){if(visible)panel();else if(adrift())toggleMap();else brakeFlight();return}
 if(visible||resting()||e.metaKey||e.ctrlKey||e.altKey)return;
 if(e.code==='KeyX'){brakeFlight();return}
 if(['ArrowUp','ArrowDown','ArrowRight','ArrowLeft','Minus','Equal'].includes(e.code))e.preventDefault();
 keys.add(e.code);if(e.repeat)return;
 switch(e.code){
  case 'KeyE':{let p=waygate(stage);if(hitGate(sx(p.x),sy(p.y)))openGate();break}
  case 'Equal':case 'NumpadAdd':setDepth(want-.86);break;
  case 'Minus':case 'NumpadSubtract':setDepth(want+.86);break;
  case 'Digit0':homeView();break;
  case 'KeyM':toggleMap();break;
  case 'KeyH':panel('help');break;
  case 'KeyG':panel('journey');break;
  case 'KeyB':goHome();break;
  case 'KeyV':sound();break;
  case 'Enter':case 'KeyT':e.preventDefault();openTalk();break;
  case 'KeyF':showPerf=!showPerf;$('meter').checked=showPerf;break
 }
});
addEventListener('keyup',e=>keys.delete(e.code));
function release(e){if(e.pointerId===boostFinger)boostFinger=null}
addEventListener('pointerup',release);addEventListener('pointercancel',release);
addEventListener('blur',clearInput);addEventListener('pagehide',saveHome);addEventListener('resize',()=>resize());
document.addEventListener('visibilitychange',()=>{
 clearInput();lastFrame=0;if(document.hidden)saveHome();
 if(actx&&!muted){if(document.hidden)actx.suspend();else actx.resume()}
});
function draw(t){
 requestAnimationFrame(draw);
 if(document.hidden)return;
 if(low&&t-lastFrame<31)return;
 let d=lastFrame?min(.14,(t-lastFrame)/1000):.016;
 lastFrame=clock=t;frameCount++;
 if(!perfStart)perfStart=t;
 if(t-perfStart>=1000){
   fps=round(frameCount*1000/(t-perfStart));
   stat=fps+' FPS  ·  '+canvas.width+'×'+canvas.height+'  ·  '+(CLIPS?'CLIPS':'small engine');
   frameCount=0;perfStart=t;
   if(!muted&&thrum&&voice){thrum.gain.setTargetAtTime(.011+hypot(me.vx,me.vy)*.000043,actx.currentTime,.36);voice.frequency.setTargetAtTime(55+min(55,hypot(me.vx,me.vy)*.09),actx.currentTime,.3)}
 }
 let steps=Math.ceil(d*90);for(let j=0;j<steps;j++)flight(d/steps);
 world();hud();dawn();if(chartRow<50&&age>1)buildChart(chartRow)
}
space();resize();viewScale=scale;listen();openMemory();settle();world();hud();dawn();$('issue').hidden=true;wakeLink();maintain();
setInterval(info,500);requestAnimationFrame(draw);
