// SPDX-License-Identifier: MPL-2.0
let showPerf=false,actx,gain,thrum,voice,visible='',lastFrame=0,perfStart=0;
function bell(h,d=1,delay=0){
 if(!actx||muted)return;
 let o=actx.createOscillator(),a=actx.createGain(),t=actx.currentTime+delay;
 o.frequency.value=h;a.gain.setValueAtTime(.00001,t);a.gain.exponentialRampToValueAtTime(.083,t+.022);a.gain.exponentialRampToValueAtTime(.0001,t+d);
 o.connect(a);a.connect(gain);o.start(t);o.stop(t+d+.1)
}
function sound(){
 try{
  if(!actx){
   actx=new(window.AudioContext||window.webkitAudioContext)();
   gain=actx.createGain();gain.gain.value=.54;gain.connect(actx.destination);
   thrum=actx.createGain();thrum.gain.value=.03;thrum.connect(gain);
   for(let h of [55,82.41,110.12,164.81,220.21]){
    let o=actx.createOscillator();o.frequency.value=h;o.connect(thrum);o.start();if(h===55)voice=o
   }
  }
  muted=!muted;$('audio').setAttribute('aria-pressed',String(!muted));
  if(muted)actx.suspend();
  else{actx.resume();bell(440);bell(659,1.3,.12);bell(988,1.4,.26)}
 }catch{muted=true;alertMe('Audio unavailable')}
}
function clearInput(){keys.clear();press=null;boostFinger=null}
function info(){
 if(!visible)return;
 let other=teammate();
 const write=(id,s)=>{if($(id).textContent!==s)$(id).textContent=s};
 write('pilot','You · '+(publicMode?pilotName(airID):call(myID))+(other?'　  '+call(other.id):''));
 if(visible==='atlas'){refreshAtlas();memoryNote()}
 if(visible==='crew'||visible==='atlas')listPilots();
 write('link',publicStatus());write('stats',stat);$('room').textContent=route.slice(-6).toUpperCase();
 $('everyone').disabled=publicMode&&online;$('alone').disabled=publicMode&&!online;
 $('meet').hidden=!other;$('hint').hidden=!!other;$('live').checked=enabled
}
function panel(x=''){
 visible=x;lastTap=null;clearInput();$('shade').hidden=!visible;$('network').hidden=x!=='crew';$('guide').hidden=x!=='help';
 $('buttons').inert=!!x;$('universe').hidden=x!=='atlas';$('panel').className=x==='atlas'?'wide':'';
 if(x==='atlas'){focusTile(stage);showArchive()}
 if(x){$('panel').scrollTop=0;$('close').focus();info()}
 else{document.activeElement?.blur();lastFrame=0}
}
function toggleMap(){map=!map;lastTap=null;if(!publicMode){target=null;follow=false}bell(map?587:440,.36)}
for(let id of ['help','crew','course','galaxy','audio','boost','ping','nav']){
 let b=$(id);b.onmouseenter=()=>hover=id;b.onmouseleave=()=>hover='';
 b.oncontextmenu=e=>e.preventDefault();
 b.onclick=e=>{
  if(id==='help'||id==='crew')panel(id);
  if(id==='galaxy')panel('atlas');
  if(id==='course')flyToGoal();
  if(id==='audio')sound();
  if(id==='nav')toggleMap();
  if(id==='ping')pulse();
  if(id==='boost'&&!e.detail){boostFinger=-1;setTimeout(()=>{if(boostFinger===-1)boostFinger=null},420)}
  b.blur()
 }
}
$('boost').onpointerdown=e=>{if(e.button!==0)return;boostFinger=e.pointerId;$('boost').setPointerCapture(e.pointerId)};
$('boost').onlostpointercapture=()=>{boostFinger=null};
$('close').onclick=$('back').onclick=()=>panel();
$('shade').onclick=e=>{if(e.target===$('shade'))panel()};
$('meet').onclick=()=>{panel();toFriend()};
$('offer').onclick=()=>manualLink(true);$('apply').onclick=()=>manualLink(false);
$('copy').onclick=async()=>{
 let s=$('outcode');s.focus();s.select();
 try{await navigator.clipboard.writeText(s.value);$('directstate').textContent='Code copied.'}
 catch{$('directstate').textContent='Copy the selected code.'}
};
$('live').onchange=()=>{
 if(!enabled)enablePlay();else disconnect();
 info()
};
$('meter').onchange=()=>showPerf=$('meter').checked;
$('eco').onchange=()=>{low=$('eco').checked;resize()};
addEventListener('keydown',e=>{
 if(e.code==='Escape'){if(visible)panel();else if(map)toggleMap();else{brakeFlight()}return}
 if(visible||e.metaKey||e.ctrlKey||e.altKey)return;
 if(e.code==='KeyX'&&publicMode){brakeFlight();return}
 if(e.code==='Space'&&document.activeElement?.tagName==='BUTTON')return;
 if(['Space','ArrowUp','ArrowDown','ArrowRight','ArrowLeft'].includes(e.code))e.preventDefault();
 keys.add(e.code);if(e.repeat)return;
 switch(e.code){
  case 'Space':pulse();break;
  case 'KeyE':flyToGoal();break;
  case 'KeyM':toggleMap();break;
  case 'KeyR':toFriend();break;
  case 'KeyH':panel('help');break;
  case 'KeyG':panel('atlas');break;
  case 'KeyV':sound();break;
  case 'KeyF':showPerf=!showPerf;$('meter').checked=showPerf;break
 }
});
addEventListener('keyup',e=>keys.delete(e.code));
canvas.onpointerdown=e=>{
 if(e.button!==0||visible)return;
 if(map&&mapMix<.6)return;
 canvas.setPointerCapture(e.pointerId);press=e.pointerId;
 aim(e.clientX,e.clientY);if(!publicMode&&map){map=false;press=null}
};
canvas.onpointermove=e=>{if(!publicMode&&e.pointerId===press&&e.buttons)aim(e.clientX,e.clientY)};
function release(e){if(e.pointerId===press)press=null;if(e.pointerId===boostFinger)boostFinger=null}
addEventListener('pointerup',release);addEventListener('pointercancel',release);
addEventListener('blur',clearInput);addEventListener('resize',()=>resize());
document.addEventListener('visibilitychange',()=>{
 clearInput();lastFrame=0;
 if(actx&&!muted){if(document.hidden)actx.suspend();else actx.resume()}
 if(document.hidden){if(airStage)stopPublic()}else{maintain();broadcast(true)}
});
addEventListener('online',()=>{for(let b of [...brokers,...radios])b.retry=0;maintain()});
addEventListener('pagehide',()=>{if(airStage)stopPublic();if(enabled){closedOnce=true;disconnect()}});
addEventListener('pageshow',()=>{if(isPublic()&&!airStage)startPublic();if(closedOnce){closedOnce=false;enabled=true;connect()}});
function draw(t){
 requestAnimationFrame(draw);
 if(document.hidden)return;
 if(low&&t-lastFrame<31)return;
 let d=lastFrame?min(.14,(t-lastFrame)/1000):.016;
 lastFrame=clock=t;frameCount++;
 if(!perfStart)perfStart=t;
 if(t-perfStart>=1000){
   fps=round(frameCount*1000/(t-perfStart));kbps=(outBytes+inBytes)/(t-perfStart);
   stat=fps+' FPS  ·  '+kbps.toFixed(1)+' kB/s  ·  '+canvas.width+'×'+canvas.height;
   frameCount=inBytes=outBytes=0;perfStart=t;
   if(!muted){thrum.gain.setTargetAtTime(.011+hypot(me.vx,me.vy)*.000043,actx.currentTime,.36);voice.frequency.setTargetAtTime(55+min(55,hypot(me.vx,me.vy)*.09),actx.currentTime,.3)}
 }
 let steps=Math.ceil(d*90);for(let j=0;j<steps;j++)flight(d/steps);
 if(press!=null&&target&&!follow&&distance(me,target)<10)press=null;
 broadcast();airTick();world();hud();dawn()
}
space();resize();viewScale=scale;openMemory();if(publicMode)arrival();world();hud();dawn();$('issue').hidden=true;
if(enabled)connect();else startPublic();setInterval(maintain,500);requestAnimationFrame(draw);
