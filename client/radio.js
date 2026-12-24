// SPDX-License-Identifier: MPL-2.0
// MQTT 3.1.1 over WebSocket: one clean session, QoS 0 topics, nothing retained.
// Every pilot holds both public servers at once, so no two friends can end up
// on different ones, and either server may fail. An unanswered ping means a dead link, also after a phone wakes up.
const brokers=[{url:'wss://broker.emqx.io:8084/mqtt'},{url:'wss://broker.hivemq.com:8884/mqtt'}];
const channel=`umbra/p4/${WORLD}/sky`;
let online=readLocal('solo')!=='1';
const connected=()=>brokers.some(b=>b.open);
function concat(...parts){let a=new Uint8Array(parts.reduce((s,p)=>s+p.length,0)),i=0;for(let p of parts){a.set(p,i);i+=p.length}return a}
function utf(s){let a=enc.encode(s);return concat([a.length>>8,a.length&255],a)}
// Topic to listener: the open sky, and a private one while devices are linked.
const wires=new Map(online?[[channel,hear]]:[]);
function packet(first,...parts){
 let a=concat(...parts),n=a.length,h=[first];do{let v=n%128;n>>=7;h.push(v+(n?128:0))}while(n);
 return concat(h,a)
}
function emit(b,data){
 if(b.ws?.readyState!==1||b.ws.bufferedAmount>8000)return;
 try{b.ws.send(data)}catch{}
}
function broadcast(a,to=channel){let f=packet(48,utf(to),a);for(let b of brokers)if(b.open)emit(b,f)}
function parse(b,chunk){
 let a=b.buf?concat(b.buf,chunk):chunk,off=0;b.buf=null;
 while(off<a.length){
  let i=off,head=a[i++],n=0,m=1,v;
  do{if(i>=a.length){b.buf=a.slice(off);return}v=a[i++];n+=(v&127)*m;m*=128}while(v&128&&m<2e6);
  if(n>4096)return b.ws.close();
  if(i+n>a.length){b.buf=a.slice(off);return}
  off=i+n;
  // A busy server may confirm the subscription many seconds late, and already
  // passes packets on by then. So talk at once, and greet again when it confirms.
  if(head===32){if(a[i+1])return b.ws.close();b.open=true;b.fail=0;b.ping=now();enlist(b);greet()}
  else if(head===144){if(a[i+2])return b.ws.close();b.asked=0;greet()}
  else if(head===48&&n>2){let k=i+2+a[i]*256+a[i+1];if(k<off)wires.get(String.fromCharCode(...a.subarray(i+2,k)))?.(a.subarray(k,off))}
 }
}
function enlist(b){b.asked=now();emit(b,packet(130,[0,1],...[...wires.keys()].flatMap(t=>[utf(t),[0]])))}
function connect(b){
 let ws;b.open=false;b.asked=0;b.buf=null;b.due=now();
 try{ws=b.ws=new WebSocket(b.url,'mqtt')}catch{b.ws=null;b.retry=now()+3e4;return}
 ws.binaryType='arraybuffer';
 ws.onopen=()=>{if(b.ws===ws)emit(b,packet(16,utf('MQTT'),[4,2,0,30],utf('um'+[...crypto.getRandomValues(new Uint8Array(9))].map(x=>x.toString(16).padStart(2,'0')).join(''))))};
 ws.onmessage=e=>{if(b.ws===ws&&e.data instanceof ArrayBuffer){b.due=0;parse(b,new Uint8Array(e.data))}};
 ws.onclose=()=>{if(b.ws===ws)drop(b)}
}
function drop(b){ // back off up to half a minute, a little different for everyone
 let ws=b.ws;b.ws=null;b.open=false;b.fail=min(5,(b.fail||0)+1);b.retry=now()+800*2**b.fail+random()*900;
 try{ws?.close()}catch{}
}
function maintain(){
 if(wires.size)for(let b of brokers){
  if(!b.ws){if(now()>=(b.retry||0))connect(b)}
  else if(b.due&&now()-b.due>(b.open&&!b.asked?6000:20000))drop(b)
  else if(b.asked&&now()-b.asked>9000)enlist(b); // no answer yet: ask again
  else if(b.open&&!b.due&&now()-b.ping>7000){b.due=b.ping=now();emit(b,new Uint8Array([192,0]))}
 }
}
function tune(t,f){ // listen to one more topic, or stop
 if(f)wires.set(t,f);else wires.delete(t);
 for(let b of brokers)if(b.open)emit(b,f?packet(130,[0,1],utf(t),[0]):packet(162,[0,2],utf(t)));
 if(f)maintain();else if(!wires.size)hangUp()
}
function hangUp(){for(let b of brokers){let ws=b.ws;b.ws=null;b.open=false;ws?.close()}}
function redial(){for(let b of brokers)b.fail=b.retry=b.ping=0;maintain()}
