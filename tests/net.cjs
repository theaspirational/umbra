// SPDX-License-Identifier: MPL-2.0
// Several games in VMs, one clock, and two servers that pass messages on and keep nothing.
const load=require('./compat.cjs');
const agent={phone:'Mozilla/5.0 (Linux; Android 16; Pixel 9)',laptop:'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)',tablet:'Mozilla/5.0 (Windows NT 10.0)'};
const net=module.exports={stamp:10000,clock:Date.UTC(2026,11,25),wire:[],lose:()=>false};
const hubs=new Map,queue=[],games=new Set;
// What node/vault.py does: the last message of a box, a lock on it, and an echo when it is kept.
const hash16=b=>require('node:crypto').createHash('sha256').update(b).digest().subarray(0,16);
net.vault={url:'wss://vault.example/umbra',boxes:new Map,down:false,asked:[],refused:0};
const field=(a,i)=>{const n=a[i]*256+a[i+1];return[String.fromCharCode(...a.slice(i+2,i+2+n)),i+2+n]};
class Socket{
 constructor(url){this.readyState=0;this.bufferedAmount=0;this.topics=new Set;this.url=url;
  if(!hubs.has(url))hubs.set(url,new Set);this.hub=hubs.get(url);
  queue.push(()=>{if(this.readyState)return;if(this.owner.cut||url===net.vault.url&&net.vault.down){this.readyState=3;return this.onclose?.()}this.readyState=1;this.hub.add(this);this.onopen?.()})}
 close(){queue.push(()=>{if(this.readyState===3)return;this.readyState=3;this.hub.delete(this);this.onclose?.()})}
 reply(a){queue.push(()=>{if(this.readyState===1)this.onmessage?.({data:Uint8Array.from(a).buffer})})}
 send(data){
  if(this.owner.cut)return;
  const a=[...data],kind=a[0]>>4;let i=1;while(a[i++]&128);
  if(kind===1)this.reply([32,2,0,0]);
  const keeps=this.url===net.vault.url,boxes=net.vault.boxes,frame=(head,t,b)=>{const v=[t.length>>8,t.length&255,...Buffer.from(t),...b],n=v.length;return[head,...(n<128?[n]:[n&127|128,n>>7]),...v]};
  if(kind===8){let k=i+2;const asked=[];while(k<a.length){const[t,n]=field(a,k);this.topics.add(t);asked.push(t);k=n+1}this.reply([144,3,0,1,0]);
   if(keeps)for(const t of asked){net.vault.asked.push({from:this.owner.name,t});this.reply(frame(49,t,boxes.get(t)?.data||[]))}}
  if(kind===10)this.topics.delete(field(a,i+2)[0]);
  if(kind===12)this.reply([208,0]);
  if(kind===3&&keeps){const[t,k]=field(a,i),b=Buffer.from(a.slice(k)),old=boxes.get(t);if(a[0]!==49||!t.startsWith('umbra/b1/'))throw Error('Not for a vault: '+t);
   net.wire.push({from:this.owner.name,url:this.url,t,body:b});if(net.lose({t,url:this.url}))return;
   if(old&&!hash16(b.subarray(0,16)).equals(old.lock))return void net.vault.refused++;
   boxes.set(t,{lock:Buffer.from(b.subarray(16,32)),data:[...b.subarray(32)]});for(const p of this.hub)if(p.topics.has(t))p.reply(frame(48,t,b.subarray(32)));return}
  if(kind===3){if(a[0]!==48)throw Error('Public servers keep nothing');const[t,k]=field(a,i),m={from:this.owner.name,url:this.url,t,body:Buffer.from(a.slice(k))};net.wire.push(m);if(!net.lose(m))for(const p of this.hub)if(p.topics.has(t))p.reply(a)}
 }
}
const drain=()=>{while(queue.length)queue.shift()()};
net.disk=(from={})=>{const m=new Map(Object.entries(from));return{m,get length(){return m.size},key:i=>[...m.keys()][i],getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
class Day extends Date{constructor(...a){a.length?super(...a):super(net.clock)}static now(){return net.clock}}
let count=0;
net.open=async(file,{disk=net.disk(),kind='phone',url='https://pilot.example/umbra/',online=true,node=''}={})=>{
 const timers=[],global={},me={name:'game'+ ++count};
 // net.real is the address of a node that really runs (node/vault.cjs).
 class Own extends Socket{constructor(u,p){if(u===net.real)return new WebSocket(u,p);super(u)}get owner(){return me}}
 const g=load(file,null,url,{localStorage:disk,performance:{now:()=>net.stamp},WebSocket:Own,ArrayBuffer,File,window:{location:new URL(url),history:{replaceState(){}}},Date:Day,navigator:{userAgent:agent[kind]},
  setInterval:f=>{timers.push(f);return f},clearInterval:f=>{const i=timers.indexOf(f);if(i>=0)timers.splice(i,1)},addEventListener:(k,f)=>(global[k]||=[]).push(f)});
 g('document.addEventListener=()=>{};document.createElement=()=>({append(){},replaceChildren(){},style:{}});W=800;H=600;centX=400;centY=339;scale=viewScale=1;openMemory();settle()');
 if(node&&!disk.getItem('umbra/p3/rings/node'))disk.setItem('umbra/p3/rings/node',JSON.stringify([node,1]));
 if(!online)g('online=false;wires.clear()');
 g('drawCode=()=>{};hand=()=>{};if(typeof wakeLooks!=="undefined"){wakeLooks();wakeNode()}wakeLink();maintain()');
 Object.assign(g,{timers,global,disk,me});games.add(g);await net.pass(240);return g
};
net.pass=async(ms,done)=>{
 for(let t=0;t<ms&&!done?.();t+=120){
  net.stamp+=120;net.clock+=120;
  for(const g of games)for(const f of [...g.timers])f();
  for(let i=0;i<3;i++){drain();await new Promise(r=>setImmediate(r))}
  await new Promise(r=>setTimeout(r,net.real?6:1));drain()
 }
};
net.until=async(ms,done,why)=>{await net.pass(ms,done);if(!done())throw Error('Not within '+ms+' ms: '+why)};
net.close=(g,quit=true)=>{if(quit)for(const f of g.global.pagehide||[])f();drain();games.delete(g);for(const h of hubs.values())for(const s of [...h])if(s.owner===g.me){h.delete(s);s.readyState=3}};
