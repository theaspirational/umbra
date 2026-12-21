// SPDX-License-Identifier: MPL-2.0
const rndBytes=n=>crypto.getRandomValues(new Uint8Array(n));
const myID=new DataView(rndBytes(4).buffer).getUint32(0)||1;
const enc=new TextEncoder(),dec=new TextDecoder(),now=()=>performance.now();
const call=i=>['ORION','SOLAR','LYRA','NOVA','VEGA','ATLAS','SIRIUS','ION'][i%8]+'-'+digits(floor(i/8)%100);
const brokers=[{url:'wss://broker.emqx.io:8084/mqtt',name:'EMQX'},{url:'wss://test.mosquitto.org:8081/mqtt',name:'Mosquitto'}];
let quitIDs=new Map,group=null,bus=null,enabled=false,seq=0,nextTx=0,lastWide=-1e5,outBytes=0,inBytes=0,kbps=0,start=now(),sentMoving=false,closedOnce=false;
let rtc=null,pipe=null,rtcFlavor='',rtcTried=0,localHeard=-1e5,manualAt=0;
function active(){return brokers.some(b=>b.open)||pipe?.readyState==='open'}
function link(){
 if(!enabled)return 'Solo flight';
 let p=teammate(),t=now();
 if(p){
  if(p.direct&&t-p.direct<3400)return 'Direct · WebRTC';
  if(p.local&&t-p.local<3400)return 'Local tabs';
  return 'Via '+(p.relay||'internet')
 }
 if(brokers.some(b=>b.open))return 'Online · Waiting for a friend';
 if(!crypto.subtle)return 'Web Crypto unavailable';
 return t-start<11000?'Connecting…':'Offline · Retrying…'
}
function sendLocal(b){
 try{bus?.postMessage(b)}catch{}
 if(pipe&&pipe.readyState==='open'&&pipe.bufferedAmount<13000){try{pipe.send(b);outBytes+=b.length}catch{}}
}
function pack(quit=false,air=false){
 const b=new Uint8Array(26),d=new DataView(b.buffer);
 b[0]=2;b[1]=(me.boost?1:0)|(quit?2:0)|(moved?4:0);
 d.setUint32(2,myID);d.setUint32(6,air?0:++seq);d.setUint16(10,stage);b[12]=bits;b[13]=me.signal;
 d.setInt16(14,round(me.x*10));d.setInt16(16,round(me.y*10));d.setInt16(18,round(me.vx));d.setInt16(20,round(me.vy));d.setInt16(22,round(atan2(sin(me.a),cos(me.a))*10000));d.setUint16(24,min(65535,round((now()-start)/100)));
 return b
}
function broadcast(urgent=false){
 if(!enabled)return;
 let t=now(),other=teammate(),moving=!!(me.vx||me.vy);
 if(!urgent&&t<nextTx&&sentMoving===moving)return;
 let fast=!!other&&(t-(other.direct||-1e5)<2800||t-(other.local||-1e5)<2800);
 nextTx=t+(document.hidden?1650:!other?1150:moving?(fast?54:137):800);
 sentMoving=moving;
 let b=pack();sendLocal(b);
 if(!group||!active())return;
 let wide=t-lastWide>3200||urgent;
 if(fast&&!wide)return;
 if(wide)lastWide=t;
 let path=other?.via;
 sendNet(b,wide?null:path)
}
function leave(msg=true){
 if(!team.size)return;
 team.clear();mine=theirs=-1e5;resonance=0;if(follow){follow=false;target=null}
 closeDirect();rtcTried=0;
 if(msg)alertMe('Wingmate disconnected')
}
function receive(b,via){
 if(!enabled||b.length!==26||b[0]!==2)return;
 const v=new DataView(b.buffer,b.byteOffset,b.byteLength),id=v.getUint32(2),serial=v.getUint32(6),dest=v.getUint16(10);
 if(!id||id===myID||!dest||dest>9999||b[12]>31)return;
 let p=team.get(id),t=now();
 if(b[1]&2){if(p&&serial>p.serial){quitIDs.set(id,serial);leave()}return}
 if(serial<=(quitIDs.get(id)||0))return;
 if(!p&&team.size)return;
 let x=cl(v.getInt16(14)/10,-2100,2100),y=cl(v.getInt16(16)/10,-2100,2100),a=v.getInt16(22)/10000;
 if(p&&serial<p.serial)return;
 if(!p){
  p={x,y,a,id,signal:b[13],serial:-1,trail:[]};team.set(id,p);
  if(!moved&&!bits&&dest>=stage){
   let otherAge=v.getUint16(24)*100,delta=otherAge-(t-start);
   if((b[1]&4)||delta>480||abs(delta)<=480&&myID>id)
    resetFlight(cl(x+(x< -1850?111:-111),-2020,2020),cl(y+(y>1800?-94:94),-2020,2020))
  }
  alertMe(call(id)+' joined',2.3);bell(659,.48);bell(988,.6,.15);nextTx=0;
 }
 if(via==='rtc')p.direct=t;
 else if(via==='tab'){p.local=t;localHeard=t}
 else{
  if(!p.via||!p.via.open||t-(p.viaTime||0)>1800||via===brokers[0]){p.via=via;p.relay=via.name;p.viaTime=t}
 }
 if(p.serial===serial)return;
 p.serial=serial;p.heard=t;p.tx=x;p.ty=y;p.ta=a;p.boost=!!(b[1]&1);
 p.vx=cl(v.getInt16(18),-670,670);p.vy=cl(v.getInt16(20),-670,670);
 if(dest>stage){advance(dest);resetFlight(x>0?x-110:x+110,cl(y+74,-2020,2020))}
 if(dest===stage)newBits(b[12]);
 if(b[13]!==p.signal){p.signal=b[13];ping(p,pink);bell(523,.8);theirs=t;if(resonate())broadcast(true);else alertMe('Wingmate nearby',2.8)}
 if(via!=='tab'&&via!=='rtc'&&myID<id&&!rtcTried&&t-localHeard>4300&&t-manualAt>0&&group){
  rtcTried=id;negotiate(id)
 }
}
// MQTT 3.1.1, one clean session and one QoS 0 subscription. No retained data.
function concat(...parts){let a=new Uint8Array(parts.reduce((s,p)=>s+p.length,0)),i=0;for(let p of parts){a.set(p,i);i+=p.length}return a}
function utf(s){let a=enc.encode(s);return concat([a.length>>8,a.length&255],a)}

function packet(first,...parts){
 let a=concat(...parts),n=a.length,h=[first];do{let v=n%128;n=n>>7;h.push(v+(n?128:0))}while(n);
 return concat(h,a)
}
function emit(b,data){
 let ws=b.ws;if(ws?.readyState===1&&ws.bufferedAmount<32000){
  try{ws.send(data);outBytes+=data.length;b.wrote=now()}catch{}
 }
}
async function sendNet(b,only=null,closing=false){
 if(!enabled||!group||!brokers.some(v=>v.open))return;
 try{
  let sinks=closing?brokers.filter(v=>v.open).map(v=>v.ws):null;
  let iv=rndBytes(12),payload=new Uint8Array(await crypto.subtle.encrypt({name:'AES-GCM',iv},group,b));
  let frame=packet(48,topic,iv,payload);
  if(sinks){for(let ws of sinks)if(ws?.readyState===1)ws.send(frame);return}
  if(!enabled)return;
  for(let channel of brokers)if(channel.open&&(!only?.open||only===channel))emit(channel,frame)
 }catch{}
}
async function openNet(a,b){
 if(!group||a.length<30||a.length>16500)return;
 try{
  const originalKey=group,p=new Uint8Array(await crypto.subtle.decrypt({name:'AES-GCM',iv:a.subarray(0,12)},group,a.subarray(12)));
  if(!enabled||originalKey!==group)return;
  if(p[0]===2)receive(p,b);
  else if(p[0]===123&&p.length<15900)await handleSignal(JSON.parse(dec.decode(p)))
 }catch{}
}
function parse(b,chunk){
 let a=b.buf?.length?concat(b.buf,chunk):chunk;
 if(a.length>100000){b.ws.close();return}
 let off=0;
 while(off<a.length){
  let i=off,header=a[i++],kind=header>>4,n=0,m=1,v;
  do{if(i>=a.length){b.buf=a.slice(off);return}v=a[i++];n+=(v&127)*m;m*=128;if(m>268435456||n>64000){b.ws.close();return}}while(v&128);
  if(i+n>a.length)break;
  off=i+n;
  if(kind===2&&n===2){
   if(a[i+1]){b.ws.close();return}
   emit(b,b.memory?packet(130,[0,1],b.topic,[0]):b.air?packet(130,[0,1],sectorTopic,[0],mapTopic,[0]):packet(130,[0,1],topic,[0]))
  }else if(kind===9&&n>=3){
   if(a[i+2]===128||b.memory&&n!==3||b.air&&!b.memory&&(n!==4||a[i+3]===128)){b.ws.close();return}
   b.open=true;b.fail=0;
   if(b.memory)sendSky(true);else if(b.air){atlasDue=0;airTick(true)}else broadcast(true)
  }else if(b.memory){
   if(header===48&&n===b.topic.length+524&&b.topic.every((u,k)=>a[i+k]===u))hearSky(a.subarray(i+b.topic.length,off))
  }else if(b.air){
   if(kind===3&&header===48){
    for(let [topicBytes,size] of [[sectorTopic,26],[mapTopic,12]])
     if(n===topicBytes.length+size&&topicBytes.every((u,k)=>a[i+k]===u))hear(a.subarray(i+topicBytes.length,off))
   }
  }else if(kind===3&&n>=topic.length&&topic.every((u,k)=>a[i+k]===u)){
   openNet(a.subarray(i+topic.length,off),b)
  }
 }
 b.buf=off===a.length?null:a.slice(off)
}
function dialBroker(b){
 if((b.air?!isPublic():!enabled)||b.ws)return;
 b.since=b.read=b.wrote=now();b.open=false;b.buf=null;
 let ws;
 try{ws=b.ws=new WebSocket(b.url,'mqtt')}catch{b.retry=now()+30000;return}
 ws.binaryType='arraybuffer';
 ws.onopen=()=>{if(b.ws===ws)emit(b,packet(16,utf('MQTT'),[4,2,0,30],utf('umb'+Array.from(rndBytes(9),digitsHex).join(''))))};
 ws.onmessage=e=>{
  if(b.ws!==ws||!(e.data instanceof ArrayBuffer))return;
  b.read=now();inBytes+=e.data.byteLength;parse(b,new Uint8Array(e.data))
 };
 ws.onerror=()=>{try{ws.close()}catch{}};
 ws.onclose=()=>{if(b.ws!==ws)return;b.ws=null;b.open=false;b.fail=min(5,(b.fail||0)+1);b.retry=now()+min(32000,1300*(2**b.fail))+Math.random()*1300}
}
function disconnect(){
 let bye=pack(true);sendLocal(bye);
 if(teammate()&&group)sendNet(bye,null,true);
 enabled=false;try{bus?.close()}catch{}bus=null;leave(false);closeDirect();
 for(let b of brokers){let last=b.ws;b.ws=null;b.open=false;b.fail=0;b.retry=0;if(last)setTimeout(()=>{try{last.close()}catch{}},80)}
}
async function connect(){
 if(!enabled)return;
 try{
  bus?.close();bus=new BroadcastChannel(route);
  bus.onmessage=e=>{if(e.data instanceof Uint8Array)receive(e.data,'tab')}
 }catch{}
 try{
  let current=pass;
  if(!group){const g=await crypto.subtle.importKey('raw',Uint8Array.from(atob(raw),x=>x.charCodeAt(0)),{name:'AES-GCM'},false,['encrypt','decrypt']);
  if(current!==pass)return;group=g}
  if(enabled)dialBroker(brokers[0])
 }catch{}
}
function maintain(){
 let t=now(),p=teammate();
 if(p&&t-p.heard>10500)leave();
 if(enabled&&group){
  for(let b of brokers){
   if(!b.ws){
    if(t>(b.retry||0)&&(b===brokers[0]||t-start>3600&&(!p||!brokers[0].open||t-p.heard>3200)))dialBroker(b)
   }else if((!b.open&&t-b.since>12000)||t-b.read>37000){
    try{b.ws.close()}catch{}
   }else if(b.open&&t-b.wrote>12500)emit(b,new Uint8Array([192,0]))
  }
 }
 sweep();broadcast();info()
}
// A direct data channel is an upgrade. MQTT remains usable behind restrictive NAT.
function closeDirect(){
 let old=rtc;rtc=null;pipe=null;rtcFlavor='';
 try{old?.close()}catch{}
}
function attach(ch,pc){
 if(pc!==rtc)return;ch.binaryType='arraybuffer';
 ch.onopen=()=>{if(pc===rtc){pipe=ch;broadcast(true);$('directstate').textContent='Direct link open.';info()}};
 ch.onmessage=e=>{if(pc===rtc&&e.data instanceof ArrayBuffer){inBytes+=e.data.byteLength;receive(new Uint8Array(e.data),'rtc')}};
 ch.onerror=()=>{};ch.onclose=()=>{if(ch===pipe){pipe=null;nextTx=0}}
}
function peer(manual=false){
 closeDirect();
 let pc=rtc=new RTCPeerConnection({iceServers:[{urls:'stun:stun.cloudflare.com:3478'}]});
 rtcFlavor=manual?'manual':'auto';
 pc.ondatachannel=e=>attach(e.channel,pc);
 pc.onconnectionstatechange=()=>{
  if(pc!==rtc)return;
  if(pc.connectionState==='failed'){if(manual)$('directstate').textContent='Direct link failed. Try another network.';closeDirect()}
 };
 return pc
}
async function description(remote=null,manual=false){
 let pc=peer(manual);
 if(remote)await pc.setRemoteDescription({type:'offer',sdp:remote});
 else attach(pc.createDataChannel('flight',{ordered:false,maxRetransmits:0}),pc);
 await pc.setLocalDescription(remote?await pc.createAnswer():await pc.createOffer());
 await new Promise(ok=>{
  if(pc.iceGatheringState==='complete')return ok();
  pc.onicegatheringstatechange=()=>{if(pc.iceGatheringState==='complete')ok()};
  setTimeout(ok,4200)
 });
 if(pc!==rtc)throw Error('stale');
 return pc.localDescription.sdp
}
async function negotiate(id){
 if(!window.RTCPeerConnection||rtcFlavor==='manual')return;
 try{
  const sdp=await description();
  if(teammate()?.id===id)sendNet(enc.encode(JSON.stringify({from:myID,to:id,sdp,type:'offer'})))
 }catch{}
}
async function handleSignal(m){
 let p=teammate();
 if(!p||m.from!==p.id||m.to!==myID||rtcFlavor==='manual'||pipe||typeof m.sdp!=='string'||!m.sdp.includes('m=application ')||/m=(audio|video)/.test(m.sdp))return;
 if(m.type==='offer'&&p.id<myID&&!rtc){
  const sdp=await description(m.sdp);
  if(teammate()?.id===p.id)sendNet(enc.encode(JSON.stringify({from:myID,to:p.id,sdp,type:'answer'})))
 }else if(m.type==='answer'&&p.id>myID&&rtc?.signalingState==='have-local-offer'){
  await rtc.setRemoteDescription({type:'answer',sdp:m.sdp})
 }
}
async function manualLink(create){
 let state=$('directstate'),out=$('outcode'),input=$('incode');
 if(!enabled){state.textContent='Enable private flight first.';return}
 if(!window.RTCPeerConnection){state.textContent='This browser lacks WebRTC support.';return}
 if(pipe){state.textContent='Already connected.';return}
 manualAt=now()+120000;
 try{
  let req=create?null:JSON.parse(atob(input.value.replace(/\s/g,'')));
  if(!create&&(!req||req.v!==route||!['a','o'].includes(req.t)||!req.s.includes('m=application ')||/m=(audio|video)/.test(req.s)))throw Error();
  if(req?.t==='a'){
   if(rtcFlavor!=='manual'||rtc?.signalingState!=='have-local-offer')throw Error();
   await rtc.setRemoteDescription({type:'answer',sdp:req.s});state.textContent='Reply accepted. Connecting…';return
  }
  state.textContent='Creating code…';
  let s=await description(req?.s||null,true);
  out.value=btoa(JSON.stringify({v:route,t:req?'a':'o',s}));$('codebox').hidden=false;
  state.textContent=req?'Send this reply to the first pilot.':'Send the invite, then paste the reply here.'
 }catch{state.textContent='Connection failed. Check the code or create a new invite.'}
}
