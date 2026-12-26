// SPDX-License-Identifier: MPL-2.0
// Two packaged games in VMs and two fake servers: who sees whom, and what is said.
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2];
let stamp=10000;
const hubs=new Map,sent=[];
class Socket{
 constructor(url,protocol){
  assert.equal(protocol,'mqtt');this.url=url;this.readyState=0;this.bufferedAmount=0;this.subscribed=false;
  if(!hubs.has(url))hubs.set(url,{up:true,mute:false,peers:new Set});
  this.hub=hubs.get(url);this.deaf=this.hub.deaf;this.hub.deaf=false;Socket.queue.push(()=>{
   if(this.readyState)return;
   if(!this.hub.up)return this.end();
   this.readyState=1;this.hub.peers.add(this);this.onopen?.()
  })
 }
 end(){if(this.readyState===3)return;this.readyState=3;this.hub.peers.delete(this);this.onclose?.()}
 close(){Socket.queue.push(()=>this.end())}
 reply(a){Socket.queue.push(()=>{if(this.readyState===1&&!this.hub.mute)this.onmessage?.({data:Uint8Array.from(a).buffer})})}
 send(data){
  const a=[...data],kind=a[0]>>4;sent.push({url:this.url,a});
  if(this.hub.mute)return;
  if(kind===1)this.reply([32,2,0,0]);
  if(kind===8&&this.deaf)this.deaf=false;
  else if(kind===8){this.subscribed=true;if(!this.hub.slow)this.reply([144,3,0,1,0])}
  if(kind===12)this.reply([208,0]);
  if(kind===3)for(const p of this.hub.peers)if(p.subscribed)p.reply(a)
 }
}
Socket.queue=[];
const drain=()=>{while(Socket.queue.length)Socket.queue.shift()()};
const shelf=()=>{const m=new Map;return{m,get length(){return m.size},key:i=>[...m.keys()][i],getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
const games=[];
function pilot(localStorage=shelf(),path=file){
 const timers=[],global={};
 const g=load(path,null,'https://pilot.example/',{localStorage,performance:{now:()=>stamp},WebSocket:Socket,ArrayBuffer,
  setInterval:f=>timers.push(f),addEventListener:(k,f)=>(global[k]||=[]).push(f)});
 g('W=800;H=600;centX=400;centY=339;scale=viewScale=1;settle();maintain()');
 Object.assign(g,{timers,global,on:true});games.push(g);return g
}
function pass(ms){
 for(let t=0;t<ms;t+=120){
  stamp+=120;
  for(const g of games)if(g.on)for(const f of g.timers)f();
  drain();
  for(const g of games)if(g.on)g('clock=performance.now();crowd(.06);crowd(.06)')
 }
}
const peer=(g,o)=>g(`(()=>{let p=pilots.get(${o('pilotID')});return p&&JSON.parse(JSON.stringify(p))})()`);
const [emqx,hivemq]=['wss://broker.emqx.io:8084/mqtt','wss://broker.hivemq.com:8884/mqtt'];

const a=pilot(),b=pilot();pass(1500);
assert(peer(a,b)&&peer(b,a),'pilots meet without a code');
assert.deepEqual([...hubs.keys()].sort(),[emqx,hivemq].sort());
assert.equal(a('channel'),'umbra/p4/rings/sky');
console.log('PASS two pilots see each other within 1.5 s');

// Position, motion and look arrive. Nothing else does.
b('sector(tile(-6,2));resetFlight(300,-200);port=0;home.arm=3;cargo=120;rare=30');pass(3000);
let p=peer(a,b);
assert(Math.abs(p.x-(-6*4200+300))<1&&Math.abs(p.y-(2*4200-200))<1);
assert(p.arm===3&&p.tail===47&&p.gold===12&&p.call===b('callsign(pilotID)'));
const packetOf=g=>[...g('encode(self())')].slice(10).join();
const look=packetOf(b);
b('shards=987654;vital=.31;home.name="Vasyl home";home.grown=[{k:1,l:2}];home.spent=5000;relicPoints=9999');
assert.equal(packetOf(b),look,'private numbers never change a packet');
b('sector(tile(-6,2));resetFlight(2000,0);me.vx=240;port=0');
let worst=0;
for(let i=0;i<40;i++){b('me.x+=240*.12;crossTile()');pass(120);if(i>12){p=peer(a,b);worst=Math.max(worst,Math.hypot(p.x-b('gX()'),p.y-b('gY()')))}}
assert(b('stage')===a('tile(-5,2)')&&worst<60,'smooth across a border, worst '+worst);
b('me.vx=0');pass(1200);const quiet=sent.length;pass(12000);
assert(sent.length-quiet<=24,'resting pilots are nearly silent: '+(sent.length-quiet));
console.log('PASS place, look, motion across squares, and private numbers kept private');

// Each server alone is enough, and pilots come back by themselves.
const cut=(url,up)=>{const h=hubs.get(url);h.up=up;if(!up)for(const s of [...h.peers])s.end()};
cut(emqx,false);b('me.x=0;me.y=0');pass(5000);assert(Math.abs(peer(a,b).y-b('gY()'))<1,'one server is enough');
cut(hivemq,false);pass(16000);assert(!peer(a,b)&&!a('connected()'),'a lost friend fades');
cut(emqx,true);cut(hivemq,true);pass(36000);assert(peer(a,b)&&peer(b,a),'found again without a reload');
hubs.get(emqx).mute=hubs.get(hivemq).mute=true;pass(16000);assert(!a('connected()'),'a silent link is a dead link');
hubs.get(emqx).mute=hubs.get(hivemq).mute=false;pass(36000);assert(peer(a,b));
console.log('PASS one server down, both down, silent network, recovery');

// One server splits its guests, the other passes packets on but confirms nothing for a long time,
// as the public ones do on a busy day. A request that got lost is repeated.
for(const f of a.global.pagehide)f();a.on=false;
hubs.get(emqx).up=false;for(const x of [...hubs.get(emqx).peers])x.end();hubs.get(hivemq).slow=true;
const c=pilot();b('brokers.forEach(b=>b.ws?.close())');drain();pass(9000);assert(peer(b,c)&&peer(c,b),'a late confirmation holds nobody up');
hubs.get(hivemq).deaf=true;const d=pilot();pass(3000);assert(peer(b,d)&&!peer(d,b));pass(12000);assert(peer(d,b),'asked again');
hubs.get(emqx).up=true;hubs.get(hivemq).slow=false;for(const g of [c,d]){for(const f of g.global.pagehide)f();g.on=false}
drain();a.on=true;for(const f of a.global.pageshow)f();pass(36000);assert(peer(a,b)&&peer(b,a));
console.log('PASS a slow server, a lost subscription');

// A phone in a pocket: still there for a while, then gone.
b('document.hidden=true');pass(1200);b.on=false;pass(60000);assert(peer(a,b)?.away,'a resting pilot stays a while');
pass(100000);assert(!peer(a,b));b.on=true;b('document.hidden=false;redial()');pass(3000);assert(peer(a,b)&&!peer(a,b).away);
for(const f of b.global.pagehide)f();b('document.hidden=true');b.timers.forEach(f=>f());drain();b.on=false;pass(240);
assert(!peer(a,b),'a closed page leaves no ghost');b.on=true;b('document.hidden=false');for(const f of b.global.pageshow)f();pass(3000);assert(peer(a,b));
console.log('PASS sleeping, waking, closing and reopening');

// Strangers may send anything.
const raw=(body,g=a)=>g('hear(Uint8Array.from('+JSON.stringify([...body])+'))');
function forge(o={}){
 const d=Buffer.alloc(32);d[0]=o.kind??6;d[1]=o.flags??0;d.writeUInt32BE(o.id??77,2);d.writeUInt32BE(o.n??1,6);
 d.writeInt32BE(o.x??-250000,10);d.writeInt32BE(o.y??80000,14);d.writeInt16BE(o.vx??0,18);d[24]=o.arm??0;d[25]=o.tail??0;d[26]=o.gold??0;
 return d.subarray(0,o.size??28)
}
const count=()=>a('pilots.size'),was=count();
for(const o of [{size:27},{size:29},{size:4},{kind:3},{id:0},{n:0},{id:a('pilotID')},{x:2**31-1},{x:0,y:0},{vx:32000},{arm:5},{tail:61},{tail:2,gold:3},{flags:8}]){raw(forge(o));assert.equal(count(),was,JSON.stringify(o))}
raw(forge({n:9}));assert.equal(count(),was+1);raw(forge({n:8,x:-200000}));assert.equal(a('pilots.get(77).tX'),-25000,'old packets lose');
raw(forge({n:10,flags:2}));assert.equal(count(),was);
// The slower server may bring an older packet after the goodbye. It must not wake a ghost.
raw(forge({n:11,flags:4}));raw(forge({n:12,flags:2}));raw(forge({n:11,flags:4}));raw(forge({n:12,flags:2}));raw(forge({n:10}));assert.equal(count(),was,'no ghost after a goodbye');
raw(forge({n:13}));assert.equal(count(),was+1,'but a pilot who comes back is seen');raw(forge({n:14,flags:2}));assert.equal(count(),was);
for(let i=0;i<400;i++)raw(forge({id:1000+i}));
assert.equal(count(),a('LIMIT'));pass(200000);assert.equal(count(),was,'a crowd of ghosts leaves');
assert(peer(a,b));
console.log('PASS malformed, impossible, replayed and flooding packets');

// Chat: near only, plain text, limited, mutable.
for(const g of [a,b])g('sector(tile(-6,2));resetFlight(0,0);port=0');b('me.x=200');pass(2500);
const heard=()=>a(`pilots.get(${b('pilotID')}).line?.s`);
b('say("  Привіт,\\n друзі!\\u202e\\u200b  ")');pass(240);assert.equal(heard(),'Привіт, друзі!');
assert(!b('say("too soon")'));pass(2000);
b('say("x".repeat(500))');pass(240);assert.equal(heard().length,80);pass(2000);
b('say("<img src=x onerror=alert(1)>")');pass(240);assert.equal(heard(),'<img src=x onerror=alert(1)>');pass(2000);
const id=b('pilotID'),text=(s,n,who=id)=>Buffer.concat([forge({kind:7,size:10,id:who,n}),Buffer.isBuffer(s)?s:Buffer.from(s)]);
const next=()=>b('++serial');
raw(text(Buffer.from([0xff,0xfe,0xfd]),next()));raw(text('я'.repeat(200),next()));raw(text(' \u200b ',next()));raw(text('hi',5,123456));
assert.equal(heard(),'<img src=x onerror=alert(1)>','broken, oversized, empty and unknown lines are dropped');
a(`mutes.add(${id})`);b('say("muted")');pass(2000);assert.notEqual(heard(),'muted');a('mutes.clear()');
b('me.x=0;sector(tile(-6,3))');pass(2500);b('say("far away")');pass(2000);assert.notEqual(heard(),'far away');
b('sector(tile(-6,2))');pass(2500);a('chatOn=false');b('say("off")');pass(2000);assert.notEqual(heard(),'off');a('chatOn=true');
let shown=0;for(let i=0;i<40;i++){stamp+=1000;const k=heard();raw(text('spam '+i,next()));if(heard()!==k)shown++}
assert(shown<=40*1000/1200+6,'spam is throttled: '+shown);
console.log('PASS chat nearby, plain text, limits, mute and off switch');

// Offline means offline, now and after a restart.
const disk=shelf(),s=pilot(disk);pass(2000);assert(peer(a,s));
s('setOnline(false)');pass(400);assert(!peer(a,s),'leaving is announced');
const before=sent.length;a.on=b.on=false;pass(60000);assert.equal(sent.length,before,'silence');
const again=pilot(disk);pass(5000);assert.equal(sent.length,before,'the choice is remembered');
a.on=b.on=true;again('setOnline(true)');pass(3000);assert(peer(a,again));
console.log('PASS offline switch');

// Fly to a friend: beside them, around the heat, and after them if they move.
a('sector(tile(-6,2));resetFlight(0,0);port=0;home.arm=0;hunters=[]');b('sector(tile(6,-1));resetFlight(0,0);port=0');pass(3000);
a(`visit(pilots.get(${id}))`);assert(a('homing.id')===id);
let hot=0;for(let i=0;i<4200&&a('!!target');i++){a('hunters=[];for(let i=0;i<9;i++)flight(1/90)');if(i%2)pass(120);hot=Math.max(hot,1-a('vital'))}
assert(a(`apart(pilots.get(${id}))`)<90&&hot<.05,'arrived cool: '+a(`apart(pilots.get(${id}))`)+' '+hot);
b('sector(tile(1,0));resetFlight(0,0)');pass(3000);a(`visit(pilots.get(${id}))`);assert(!a('homing'),'too hot to follow');
console.log('PASS flight to a friend');

// Each sun has a sky of its own. Friends who cross the dark together stay together, and the first
// sky is the one that pilots of 4.1 to 4.6 know.
for(const g of games)if(g.on){for(const f of g.global.pagehide)f();g.on=false}
drain();
const topic=(a,s)=>{const n=(a[2]&127)===a[2]&&a[1]>127?3:2;return Buffer.from(a).toString('latin1').includes(s)};
const [m,o,q]=[pilot(),pilot(),pilot()],old=process.argv[3]?pilot(shelf(),process.argv[3]):null;
const spot=(g,x,y)=>g(`arrive(squareAt(${Math.round(x)},${Math.round(y)}),${(x-Math.round(x))*4200},${(y-Math.round(y))*4200});port=0;cargo=60;hunters=[]`);
const dusk=JSON.parse(m('JSON.stringify([suns[1].x+2,suns[1].y-1])'));
for(const g of [m,o,q])spot(g,-6,4);
if(old)old('sector(tile(-6,3));resetFlight(0,0);port=0');
pass(3000);assert(peer(m,o)&&peer(o,m)&&peer(q,m)&&peer(q,o));if(old)assert(peer(old,m)&&peer(m,old)&&old('pilots.size')===3);
let missing=0;const L=Math.hypot(dusk[0]+6,dusk[1]-4);
for(let i=0;i<=60;i++){const k=i/60;for(const [g,late] of [[m,0],[o,.02]]){const f=Math.max(0,k-late);spot(g,-6+(dusk[0]+6)*f,4+(dusk[1]-4)*f)}pass(480);if(!peer(m,o)||!peer(o,m))missing++}
assert(L>8&&missing===0,'two friends lose each other on the way: '+missing);
assert.equal(m('aloud'),'umbra/p4/rings/sky/1');assert(!m('wires.has(channel)')&&m("wires.has(channel+'/1')"));
pass(20000);assert(peer(m,o)&&!peer(q,m)&&!peer(q,o)&&!peer(m,q),'other suns are out of hearing: '+[!!peer(m,o),!!peer(q,m),!!peer(q,o),!!peer(m,q)]);if(old)assert.equal(old('pilots.size'),1);
const said=sent.length;m('say("hello from Dusk")');pass(240);assert.equal(o(`pilots.get(${m('pilotID')}).line?.s`),'hello from Dusk');
assert(sent.slice(said).filter(p=>p.a[0]>>4===3&&Buffer.from(p.a).includes('hello')).every(p=>topic(p.a,'umbra/p4/rings/sky/1')),'and nothing of it goes to the first sky');
for(const g of [m,o])spot(g,-6,4);pass(3000);assert(peer(q,m)&&peer(m,q));if(old)assert(peer(old,m)&&peer(m,old));
// What is heard at one sun cannot place a pilot at another.
raw(forge({id:501,x:dusk[0]*42000,y:dusk[1]*42000+90000}),m);assert(!m('pilots.has(501)'));m(`hear(Uint8Array.from(${JSON.stringify([...forge({id:502,x:-250000,y:80000})])}),1)`);assert(!m('pilots.has(502)'));
console.log('PASS a sky for each sun, a crossing together'+(old?', and older pilots at the first one':''));
