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
function clearInput(){keys.clear();press=null;boostFinger=null;touches.clear();pinch=null;lastTap=null}
function info(){
 if(!visible)return;
 let other=teammate();
 const write=(id,s)=>{if($(id).textContent!==s)$(id).textContent=s};
 write('pilot','You · '+(publicMode?pilotName(airID):call(myID))+(other?'　  '+call(other.id):''));
 if(visible==='journey')memoryNote();
 if(visible==='crew')listPilots();
 write('link',publicStatus());write('stats',stat);$('room').textContent=route.slice(-6).toUpperCase();
 $('everyone').disabled=publicMode&&online;$('alone').disabled=publicMode&&!online;
 $('meet').hidden=!other;$('hint').hidden=!!other;$('live').checked=enabled
}
function panel(x=''){
 visible=x;lastTap=null;clearInput();$('shade').hidden=!visible;$('network').hidden=x!=='crew';$('guide').hidden=x!=='help';
 $('buttons').inert=!!x;$('universe').hidden=x!=='journey';$('passage').hidden=x!=='gate';
 if(x==='journey')showArchive();
 if(x){$('panel').scrollTop=0;$('close').focus();info()}
 else{document.activeElement?.blur();lastFrame=0}
}
function toggleMap(){
 if(!publicMode)return;
 if(depth)homeView();else setDepth(deepest())
}
$('journey').onclick=()=>panel('journey');
for(let id of ['help','crew','audio','boost','home']){
 let b=$(id);b.onmouseenter=()=>hover=id;b.onmouseleave=()=>hover='';
 b.oncontextmenu=e=>e.preventDefault();
 b.onclick=e=>{
  if(id==='help'||id==='crew')panel(id);
  if(id==='audio')sound();
  if(id==='home')homeView();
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
 if(['ArrowUp','ArrowDown','ArrowRight','ArrowLeft','Minus','Equal'].includes(e.code))e.preventDefault();
 keys.add(e.code);if(e.repeat)return;
 switch(e.code){
  case 'KeyE':
   if(!publicMode){target=nearest();follow=false}
   else{let p=waygate(stage);if(hitGate(sx(p.x),sy(p.y)))openGate()}
   break;
  case 'Equal':case 'NumpadAdd':setDepth(depth-.86);break;
  case 'Minus':case 'NumpadSubtract':setDepth(depth+.86);break;
  case 'Digit0':homeView();break;
  case 'KeyM':toggleMap();break;
  case 'KeyR':toFriend();break;
  case 'KeyH':panel('help');break;
  case 'KeyG':panel('journey');break;
  case 'KeyV':sound();break;
  case 'KeyF':showPerf=!showPerf;$('meter').checked=showPerf;break
 }
});
addEventListener('keyup',e=>keys.delete(e.code));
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
   if(!muted&&thrum&&voice){thrum.gain.setTargetAtTime(.011+hypot(me.vx,me.vy)*.000043,actx.currentTime,.36);voice.frequency.setTargetAtTime(55+min(55,hypot(me.vx,me.vy)*.09),actx.currentTime,.3)}
 }
 let steps=Math.ceil(d*90);for(let j=0;j<steps;j++)flight(d/steps);
 if(press!=null&&target&&!follow&&distance(me,target)<10)press=null;
 broadcast();airTick();world();hud();dawn()
}
space();resize();viewScale=scale;listen();openMemory();if(publicMode)arrival();world();hud();dawn();$('issue').hidden=true;
if(enabled)connect();else startPublic();setInterval(maintain,500);requestAnimationFrame(draw);
