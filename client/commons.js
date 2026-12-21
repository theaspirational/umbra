// SPDX-License-Identifier: MPL-2.0
// Open flight has its own identity, topics and packet types. No SDP or room keys.
const root='umbra/p3/'+WORLD+'/',roster=new Map,nearby=new Map;
const readLocal=key=>{try{return localStorage.getItem(root+key)}catch{}};
const saveLocal=(key,v)=>{try{localStorage.setItem(root+key,v);return true}catch{return false}};
const airID=new DataView(rndBytes(4).buffer).getUint32(0)||1;
let publicMode=!enabled,online=readLocal('solo')!=='1',custom=readLocal('node')||'__NODE__';
let radios=[],channel,airSeq=0,airStage=0,airDue=0,atlasDue=0,lastSignal=0;
let sectorTopic,mapTopic=utf(root+'map'),airMoving=false,airPulse=0,airAlly;
const pilotName=id=>call(id)+'·'+(id>>>24).toString(16).toUpperCase().padStart(2,'0');
const isPublic=()=>publicMode&&online&&!document.hidden;
const connected=()=>radios.some(b=>b.open);
function publicStatus(){
 if(!publicMode)return link();
 if(!online)return 'Solo flight';
 let r=radios.find(b=>b.open);
 return r?'Online · '+r.name+' · Nearby '+nearby.size:'Local flight · Connecting…'
}
function configureNode(s){
 if(!s)return true;
 try{
  const u=new URL(s);
  return !u.username&&!u.password&&!u.search&&!u.hash&&
   (u.protocol==='wss:'||u.protocol==='ws:'&&['localhost','127.0.0.1','[::1]'].includes(u.hostname))
 }catch{return false}
}
function forgetPilot(id){
 let p=nearby.get(id);
 if(p&&target===p){target=null;follow=false}
 if(airAlly===p){airAlly=null;theirs=-1e5}
 nearby.delete(id)
}
function hear(data){
 if(data[0]===5)return hearSky(data);
 if(!isPublic()||!((data.length===26&&data[0]===3)||(data.length===12&&data[0]===4)))return;
 let d=new DataView(data.buffer,data.byteOffset,data.length),id=d.getUint32(2),serial=d.getUint32(6);
 let at=d.getUint16(10),t=now(),prior=roster.get(id);
 if(!id||id===airID||!at||at>9999||!serial||serial<=(prior?.serial||0))return;
 if(!prior&&roster.size>=256){
  if(at!==stage)return;
  let cold=[...roster.values()].find(p=>p.at!==stage&&p.id);
  if(!cold)return;
  roster.delete(cold.id)
 }
 if(data[1]&2){
  roster.set(id,{serial,heard:t,at:0});forgetPilot(id);return
 }
 if(data[0]===3&&at!==stage)return;
 roster.set(id,{serial,heard:t,at,id});
 if(at!==stage){forgetPilot(id);return}
 if(data[0]===4)return;
 let p=nearby.get(id),x=cl(d.getInt16(14)/10,-2100,2100),y=cl(d.getInt16(16)/10,-2100,2100),a=d.getInt16(22)/10000;
 if(!p){
  if(nearby.size>=24)return;
  p={id,x,y,a,signal:data[13],trail:[],public:true};nearby.set(id,p);
  if(!moved&&!heading&&!bits&&!target&&distance(me,p)<98&&airID>id&&hypot(me.x,me.y)<124){
   resetFlight(-me.x,-me.y)
  }
  if(nearby.size<=3)alertMe(pilotName(id)+' nearby',2);
  airDue=0
 }
 p.heard=t;p.tx=x;p.ty=y;p.ta=a;p.boost=!!(data[1]&1);p.level=cl(data[12],1,99);
 readHit(data[24],data[25]);
 p.vx=cl(d.getInt16(18),-670,670);p.vy=cl(d.getInt16(20),-670,670);
 if(data[13]!==p.signal&&t-(p.last??-5000)>1800){
  p.signal=data[13];p.last=t;ping(p,pink);
  if(distance(p,me)<540){
   theirs=t;airAlly=p;
   if(!resonate()&&t-lastSignal>2600){alertMe(pilotName(id)+' · Scan together');lastSignal=t}
  }
 }
}
function publicPacket(kind,quit=false){
 // Start from the known coordinate layout. Keep private sequence and age out.
 let a=kind===4?new Uint8Array(12):pack(false,true),v=new DataView(a.buffer);
 a[0]=kind;a[1]=quit?2:kind===3&&me.boost?1:0;
 v.setUint32(2,airID);v.setUint32(6,++airSeq);v.setUint16(10,airStage);
 if(kind===3){a[12]=level();a[13]=airPulse;v.setUint16(24,0);if(!quit)shareHit(a)}
 return a
}
function airSend(kind,quit=false){
 const a=publicPacket(kind,quit);
 try{channel?.postMessage(a)}catch{}
 for(let b of radios)if(b.open)emit(b,packet(48,kind===4?mapTopic:sectorTopic,a))
}
function stopPublic(){
 stopMemory();
 if(airStage){airSend(3,true);airSend(4,true)}
 for(let b of radios){let ws=b.ws;b.ws=null;try{ws?.close()}catch{}}
 radios=[];airStage=0;
 try{channel?.close()}catch{}channel=null;
 for(let id of nearby.keys())forgetPilot(id);
 roster.clear();mine=theirs=-1e5;airAlly=null;resonance=0
}
function startPublic(){
 if(!isPublic())return;
 if(airStage)stopPublic();
 airStage=stage;sectorTopic=utf(root+stage);airDue=atlasDue=0;
 try{
  channel=new BroadcastChannel(root+(custom||"open"));
  channel.onmessage=e=>{if(e.data instanceof Uint8Array)hear(e.data)}
 }catch{}
 radios=(custom&&configureNode(custom)?[{url:custom,name:'Custom node'}]:brokers).map(b=>({url:b.url,name:b.name,air:true}));
 dialBroker(radios[0]);startMemory();airTick()
}
function airTick(force=false){
 if(!isPublic())return;
 if(airStage!==stage){startPublic();return}
 let t=now(),moving=!!(me.vx||me.vy);
 if(t>=atlasDue){airSend(4);atlasDue=t+5400}
 if(!force&&t<airDue&&moving===airMoving)return;
 airMoving=moving;airSend(3);
 airDue=t+(moving?(nearby.size?320:900):2400)
}
function sweep(){
 if(!isPublic())return;
 let t=now();syncSky(t);
 for(let [id,p] of nearby)if(t-p.heard>8500)forgetPilot(id);
 for(let [id,p] of roster)if(t-p.heard>16200)roster.delete(id);
 for(let [i,b] of radios.entries()){
  if(!b.ws){
   if(t>(b.retry||0)&&(!i||!radios[0].open&&t-radios[0].since>4000))dialBroker(b)
  }else if(!b.open&&t-b.since>11500||t-b.read>38000){try{b.ws.close()}catch{}}
  else if(b.open&&t-(b.probe||0)>14500){b.probe=t;emit(b,new Uint8Array([192,0]))}
 }
 airTick()
}
function crowd(dt){
 let t=now(),b=1-exp(-dt*13);
 for(let p of nearby.values()){
  let s=cl((t-p.heard)*.001,0,.34);
  p.x+=(p.tx+p.vx*s-p.x)*b;p.y+=(p.ty+p.vy*s-p.y)*b;
  p.a+=atan2(sin(p.ta-p.a),cos(p.ta-p.a))*b;
  if(stamp!==clock&&nearby.size<9&&mapMix<.04)record(p,dt);else if(nearby.size>=9)p.trail.length=0
 }
}
function meetPublic(id){
 let p=nearby.get(id);
 if(!p)return;
 panel();map=false;heading=null;follow=true;target=p;press=null;alertMe('Flying to '+pilotName(id))
}
function restorePrivate(){
 scanUntil=0;sector(1);resetFlight(0,0);moved=false;shots=[];updateSky()
}
function switchPublic(value){
 if(enabled)disconnect();
 if(!publicMode){publicMode=true;restorePrivate();arrival()}
 if(airStage)stopPublic();
 online=value;saveLocal('solo',value?'0':'1');
 if(value)startPublic();
 info()
}
