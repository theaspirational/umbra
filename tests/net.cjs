// SPDX-License-Identifier: MPL-2.0
// Several games in VMs, one clock, and two servers that pass messages on and keep nothing.
const load=require('./compat.cjs');
const agent={phone:'Mozilla/5.0 (Linux; Android 16; Pixel 9)',laptop:'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)',tablet:'Mozilla/5.0 (Windows NT 10.0)'};
const net=module.exports={stamp:10000,clock:Date.UTC(2026,11,25),wire:[],lose:()=>false};
const hubs=new Map,queue=[],games=new Set;
const field=(a,i)=>{const n=a[i]*256+a[i+1];return[String.fromCharCode(...a.slice(i+2,i+2+n)),i+2+n]};
class Socket{
 constructor(url){this.readyState=0;this.bufferedAmount=0;this.topics=new Set;this.url=url;
  if(!hubs.has(url))hubs.set(url,new Set);this.hub=hubs.get(url);
  queue.push(()=>{if(this.readyState)return;if(this.owner.cut){this.readyState=3;return this.onclose?.()}this.readyState=1;this.hub.add(this);this.onopen?.()})}
 close(){queue.push(()=>{if(this.readyState===3)return;this.readyState=3;this.hub.delete(this);this.onclose?.()})}
 reply(a){queue.push(()=>{if(this.readyState===1)this.onmessage?.({data:Uint8Array.from(a).buffer})})}
 send(data){
  if(this.owner.cut)return;
  const a=[...data],kind=a[0]>>4;let i=1;while(a[i++]&128);
  if(kind===1)this.reply([32,2,0,0]);
  if(kind===8){let k=i+2;while(k<a.length){const[t,n]=field(a,k);this.topics.add(t);k=n+1}this.reply([144,3,0,1,0])}
  if(kind===10)this.topics.delete(field(a,i+2)[0]);
  if(kind===12)this.reply([208,0]);
  if(kind===3){const[t,k]=field(a,i),m={from:this.owner.name,url:this.url,t,body:Buffer.from(a.slice(k))};net.wire.push(m);if(!net.lose(m))for(const p of this.hub)if(p.topics.has(t))p.reply(a)}
 }
}
const drain=()=>{while(queue.length)queue.shift()()};
net.disk=(from={})=>{const m=new Map(Object.entries(from));return{m,get length(){return m.size},key:i=>[...m.keys()][i],getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
class Day extends Date{constructor(...a){a.length?super(...a):super(net.clock)}static now(){return net.clock}}
let count=0;
net.open=async(file,{disk=net.disk(),kind='phone',url='https://pilot.example/umbra/',online=true}={})=>{
 const timers=[],global={},me={name:'game'+ ++count};
 class Own extends Socket{constructor(u){super(u)}get owner(){return me}}
 const g=load(file,null,url,{localStorage:disk,performance:{now:()=>net.stamp},WebSocket:Own,ArrayBuffer,File,window:{location:new URL(url),history:{replaceState(){}}},Date:Day,navigator:{userAgent:agent[kind]},
  setInterval:f=>{timers.push(f);return f},clearInterval:f=>{const i=timers.indexOf(f);if(i>=0)timers.splice(i,1)},addEventListener:(k,f)=>(global[k]||=[]).push(f)});
 g('document.addEventListener=()=>{};document.createElement=()=>({append(){},replaceChildren(){},style:{}});W=800;H=600;centX=400;centY=339;scale=viewScale=1;openMemory();settle()');
 if(!online)g('online=false;wires.clear()');
 g('drawCode=()=>{};hand=()=>{};wakeLink();maintain()');
 Object.assign(g,{timers,global,disk,me});games.add(g);await net.pass(240);return g
};
net.pass=async(ms,done)=>{
 for(let t=0;t<ms&&!done?.();t+=120){
  net.stamp+=120;net.clock+=120;
  for(const g of games)for(const f of [...g.timers])f();
  for(let i=0;i<3;i++){drain();await new Promise(r=>setImmediate(r))}
  await new Promise(r=>setTimeout(r,1));drain()
 }
};
net.until=async(ms,done,why)=>{await net.pass(ms,done);if(!done())throw Error('Not within '+ms+' ms: '+why)};
net.close=(g,quit=true)=>{if(quit)for(const f of g.global.pagehide||[])f();drain();games.delete(g);for(const h of hubs.values())for(const s of [...h])if(s.owner===g.me){h.delete(s);s.readyState=3}};
