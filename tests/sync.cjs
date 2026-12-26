// SPDX-License-Identifier: MPL-2.0
// Linked devices in VMs, with real encryption and two fake servers that keep nothing.
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2];
let stamp=10000,clock=Date.UTC(2026,11,24);
const hubs=new Map,wire=[];let lose=()=>false;
const field=(a,i)=>{const n=a[i]*256+a[i+1];return[String.fromCharCode(...a.slice(i+2,i+2+n)),i+2+n]};
class Socket{
 constructor(url){this.url=url;this.readyState=0;this.bufferedAmount=0;this.topics=new Set;
  if(!hubs.has(url))hubs.set(url,new Set);this.hub=hubs.get(url);
  Socket.queue.push(()=>{if(this.readyState)return;if(this.owner?.cut||Socket.down){this.readyState=3;return this.onclose?.()}this.readyState=1;this.hub.add(this);this.onopen?.()})}
 close(){Socket.queue.push(()=>{if(this.readyState===3)return;this.readyState=3;this.hub.delete(this);this.onclose?.()})}
 reply(a){Socket.queue.push(()=>{if(this.readyState===1)this.onmessage?.({data:Uint8Array.from(a).buffer})})}
 send(data){
  if(this.owner?.cut||this.dead)return;
  const a=[...data],kind=a[0]>>4;let i=1;while(a[i++]&128);
  if(kind===1)this.reply([32,2,0,0]);
  if(kind===8){let k=i+2;while(k<a.length){const[t,n]=field(a,k);this.topics.add(t);k=n+1}this.reply([144,3,0,1,0])}
  if(kind===10)this.topics.delete(field(a,i+2)[0]);
  if(kind===12)this.reply([208,0]);
  if(kind===3){const[t,k]=field(a,i);wire.push({t,body:Buffer.from(a.slice(k))});if(!lose(t))for(const p of this.hub)if(p.topics.has(t)&&!p.owner?.cut)p.reply(a)}
 }
}
Socket.queue=[];
const drain=()=>{while(Socket.queue.length)Socket.queue.shift()()};
const shelf=()=>{const m=new Map;return{m,get length(){return m.size},key:i=>[...m.keys()][i],getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
const games=new Set,agent={phone:'Mozilla/5.0 (Linux; Android 16; Pixel 9)',laptop:'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)',tablet:'Mozilla/5.0 (Windows NT 10.0)'};
class Day extends Date{constructor(...a){a.length?super(...a):super(clock)}static now(){return clock}}
async function open(kind,disk=shelf(),url='https://pilot.example/umbra/'){
 const timers=[],global={},doc={},me={skew:0};
 const element=()=>({append(){},replaceChildren(){},style:{}});
 class Own extends Socket{constructor(u){super(u);this.owner=me}}
 class Mine extends Day{static now(){return clock+me.skew}}
 const g=load(file,null,url,{localStorage:disk,performance:{now:()=>stamp},WebSocket:Own,ArrayBuffer,Date:Mine,navigator:{userAgent:agent[kind]},
  setInterval:f=>{timers.push(f);return f},clearInterval:f=>{const i=timers.indexOf(f);if(i>=0)timers.splice(i,1)},addEventListener:(k,f)=>(global[k]||=[]).push(f)});
 g('document.addEventListener=()=>{};document.createElement=()=>({append(){},replaceChildren(){},style:{}});W=800;H=600;centX=400;centY=339;scale=viewScale=1;online=false;wires.clear();settle()');
 g('drawCode=()=>{};wakeLink();maintain()');
 Object.assign(g,{timers,global,disk,me,on:true});games.add(g);await pass(1);return g
}
async function pass(ms){
 for(let t=0;t<ms;t+=120){
  stamp+=120;clock+=120;
  for(const g of games)if(g.on&&!g.me.asleep)for(const f of [...g.timers])f();
  for(let i=0;i<3;i++){drain();await new Promise(r=>setImmediate(r))}
  await new Promise(r=>setTimeout(r,1));drain()
 }
}
const close=g=>{games.delete(g);for(const h of hubs.values())for(const s of [...h])if(s.owner===g.me){h.delete(s);s.readyState=3}};
const sleep=g=>{g('document.hidden=true');g.me.cut=true;g.me.asleep=true;for(const h of hubs.values())for(const s of [...h])if(s.owner===g.me){h.delete(s);s.dead=true}};
const earn=(g,n)=>g(`cargo=0;enterHome();shards+=${n};home.trips=(home.trips||0)+1;saveLocal('shards',String(shards));saveHome()`);
const look=g=>JSON.parse(g('JSON.stringify({light:shards,all:wealth(),arm:home.arm,name:home.name,id:home.id,rest:resting(),stars:[...oldStars.values()].reduce((n,a)=>a.reduce((n,b)=>n+b.toString(2).split("1").length-1,n),0),relics:archive.size,shelf:shelf().length,cargo,stage,members:link&&Object.values(link.peers).map(p=>p.name).sort(),visible})'));
// Real encryption takes real time, more of it on a busy machine.
const ready=async g=>{g('startPair()');for(let i=0;i<60&&!g('pair&&lanes.has(pair.code)');i++)await pass(240);await pass(600)};
async function pair(host,guest){await ready(host);guest(`join(readCode(${JSON.stringify(host('pageLink(pair.code)'))}))`);await pass(6000)}

(async()=>{
 // A scan, and the empty laptop plays the phone's planet.
 const phone=await open('phone');phone('home.arm=2;home.name="Solanum";holdStars(40,new Uint8Array(512).fill(7));remember(5);saveLocal("relics","[5]")');earn(phone,900);
 const laptop=await open('laptop');
 await ready(laptop);
 const code=laptop('pair.code'),shown=laptop('pageLink(pair.code)'),secret=laptop('link.code');
 assert(shown==='https://theaspirational.github.io/umbra/#'+code&&code!==secret,'the picture never holds the secret');
 assert(phone('qrCode('+JSON.stringify(shown)+').length')===37);
 phone(`join(readCode(${JSON.stringify(shown)}))`);await pass(6000);
 let p=look(phone),l=look(laptop);
 assert.deepEqual([l.light,l.arm,l.name,l.id,l.stars,l.relics],[900,2,'Solanum',p.id,1536,1]);
 assert(!p.rest&&l.rest,'the device in hand flies, the other rests');
 assert.deepEqual([p.members,l.members,p.shelf,l.shelf],[['Mac'],['Android'],0,0]);
 assert(!laptop('pair')&&!phone('pair')&&phone('link.code')===secret);
 const late=await open('tablet');late(`join('${code}')`);await pass(6000);assert(!late('link'),'a code works once');close(late);
 console.log('PASS linking by a code that works once and is not the secret');

 // Everything done on one shows on the other.
 earn(phone,100);phone('home.grown=[{k:34,l:2}];home.used=2;employ("guard",-1);employ("weaver",2);saveHome();holdStars(41,new Uint8Array(512).fill(1));stir(41);archive.add(40);saveLocal("relics","[5,40]");stir(40)');await pass(2500);
 l=look(laptop);assert(l.light===1000&&l.stars===2048&&l.relics===2&&laptop('home.grown[0].k===34&&home.crew.weaver===2&&!home.crew.guard'));
 // The flight itself moves over: place and load, once.
 phone('sector(tile(-5,2));resetFlight(300,-200);port=0;moved=true;cargo=120;rare=40;saveHome()');
 laptop('takeTurn()');await pass(1500);
 l=look(laptop);p=look(phone);
 assert(!l.rest&&p.rest&&l.cargo===120&&laptop('rare===40&&stage===tile(-5,2)&&abs(me.x-300)<2'));
 const still=phone('me.x');phone('steerTo({x:900,y:0});for(let i=0;i<90;i++)flight(1/90)');assert(phone('me.x')===still,'a resting device does not fly');
 laptop('deliver()');await pass(1500);assert(look(phone).light===1120&&look(phone).cargo===0,'the load counts once');
 console.log('PASS one planet, one flight, handed over with its load');

 // The phone sleeps in a pocket while the laptop goes on, then wakes up.
 sleep(phone);earn(laptop,80);await pass(3000);assert(look(phone).light===1120);
 const wake=async g=>{g.me.cut=g.me.asleep=false;g('document.hidden=false;redial();takeTurn()');for(const h of g('brokers'))h.ws?.readyState===3||h.ws?.close?.();await pass(9000)};
 await wake(phone);assert(look(phone).light===1200&&!look(phone).rest&&look(laptop).rest);
 assert.deepEqual([look(phone).shelf,look(laptop).shelf],[0,0]);
 // Restarts keep the link.
 close(laptop);const again=await open('laptop',laptop.disk);await pass(4000);
 assert(look(again).light===1200&&!look(again).rest&&look(phone).rest&&look(again).shelf===0);
 console.log('PASS sleep, waking up and a restart');

 // Both flew apart: the later flight counts, the other copy waits on the shelf, light never adds up.
 const flyApart=async(first,second)=>{
  Socket.down=true;for(const g of [first,second])sleep(g);await pass(500);
  for(const g of [first,second]){g.me.cut=g.me.asleep=false;g('document.hidden=false;takeTurn()')}
  earn(first,300);first('holdStars(50,new Uint8Array(512).fill(2));stir(50)');await pass(30000);earn(second,40);second('holdStars(51,new Uint8Array(512).fill(4));stir(51)');await pass(12000);
  Socket.down=false;await pass(60000)
 };
 await flyApart(phone,again);p=look(phone);l=look(again);
 assert(p.light===1240&&l.light===1240,'later flight: '+[p.light,l.light]);assert(p.stars===l.stars&&p.stars===2048+1024);
 assert(p.shelf===1&&l.shelf===0&&JSON.parse(phone('unpack(shelf()[0]).planet.shards'))===1500,'the earlier flight is on the shelf of its device');
 assert(p.rest!==l.rest,'one flies');
 const w=wire.length;for(const g of [phone,again])if(!look(g).rest)for(let i=1;i<4;i++){earn(g,1);await pass(1500)}
 assert(look(phone).light===1243&&look(again).light===1243&&look(phone).shelf===1&&look(again).shelf===0,'a settled argument stays settled');
 // And from the shelf it can come back, for both.
 phone('offer=unpack(shelf()[0]);moveIn()');await pass(4000);
 assert(look(phone).light===1500&&look(again).light===1500&&!look(phone).rest);
 // A load on the way is not dropped without a trace either.
 const [fly,rest]=look(phone).rest?[again,phone]:[phone,again];
 Socket.down=true;for(const g of [fly,rest])sleep(g);for(const g of [fly,rest]){g.me.cut=g.me.asleep=false;g('document.hidden=false;takeTurn()')}
 await pass(9000);fly('sector(tile(-5,2));resetFlight(0,0);port=0;moved=true;cargo=90;saveHome()');await pass(3000);
 earn(rest,64);await pass(3000);Socket.down=false;await pass(60000);
 assert(look(phone).light===1564&&look(again).light===1564);assert(JSON.parse(fly('JSON.stringify(shelf().map(t=>unpack(t).planet.at[0]))')).includes(90),'the load waits on the shelf');
 rest('takeTurn()');await pass(9000);earn(rest,-64);await pass(3000);
 console.log('PASS two flights apart, stars add up, light does not, and the way back');

 // Two people-sized planets meet: nothing happens without a choice, and either can be flown from.
 for(const keep of [false,true]){
  const a=await open('laptop'),b=await open('phone');a('home.name="Alpha"');earn(a,500);b('home.name="Beta"');earn(b,70);
  await pair(a,b);assert(look(a).light===500&&look(b).light===70&&b('offer.chain')&&b("visible==='carry'&&!$('swap').hidden"),'a choice first');
  assert(b("$('mine').textContent.startsWith('Beta')&&$('theirs').textContent.startsWith('Alpha')"));
  b(keep?"$('keep').onclick()":"$('take').onclick()");await pass(4000);
  const want=keep?['Beta',70]:['Alpha',500];
  for(const g of [a,b])assert.deepEqual([look(g).name,look(g).light],want);
  // The other planet is nobody's loss: it waits on both devices, with its light.
  for(const g of [a,b])assert.deepEqual([look(g).shelf,g('[...others.values()].map(r=>r.p.name+r.p.shards).join()')],[0,keep?'Alpha500':'Beta70']);close(a);close(b)
 }
 const a=await open('laptop'),b=await open('phone');earn(a,500);earn(b,70);await pair(a,b);b('panel()');await pass(3000);
 assert(!b('link')&&look(b).light===70&&look(a).light===500,'closing the question links nothing');
 console.log('PASS a choice between two planets, and a no');

 // Three devices, then one is lost: a new secret shuts it out.
 const third=await open('tablet');await pair(again,third);await pass(3000);
 for(const g of [phone,again,third])assert(look(g).light===1500);assert.equal([phone,again,third].filter(g=>!look(g).rest).length,1);
 const old=phone('link.code');
 again('leave()');phone('leave()');await pass(1500);assert(!phone('link')&&look(phone).light===1500&&!look(phone).rest,'the planet stays');
 await pair(again,phone);phone("offer.chain&&$('take').onclick()");await pass(3000);
 assert(phone('link.code')===again('link.code')&&phone('link.code')!==old&&!('Windows' in look(phone).members));
 earn(phone,5);await pass(2500);assert(look(again).light===1505&&look(third).light===1500,'the lost device hears nothing');
 third('takeTurn()');earn(third,1e6);await pass(4000);assert(look(phone).light===1505&&look(again).light===1505,'and moves nothing');
 console.log('PASS three devices, leaving and a lost one');

 // What servers and strangers see.
 const lanes=wire.filter(m=>m.t.startsWith('umbra/s1/'));assert(lanes.length>200);
 assert(lanes.every(m=>/^umbra\/s1\/rings\/[0-9a-f]{32}$/.test(m.t)&&m.body[0]===8&&m.body[1]===1));
 assert(new Set(lanes.map(m=>m.body.length)).size<=2,'two sizes only');
 const all=Buffer.concat(lanes.map(m=>m.body)).toString('latin1');
 for(const s of ['Solanum','Android','"Mac"','shards',secret,code,look(phone).id,String(phone('pilotID'))])assert(!all.includes(s),s);
 assert(new Set(lanes.map(m=>m.body.subarray(2,14).toString('hex'))).size>=lanes.length/2,'no nonce is used again');
 // Replays, damage and junk change nothing.
 const was=JSON.stringify([look(phone),look(again)]),t=phone('lanes.get(link.code).name'),mine=lanes.filter(m=>m.t===t);
 for(const m of mine.slice(0,40))for(const g of [phone,again]){const c=Buffer.from(m.body);
  const give=x=>g(`x=>wires.get('${t}')(Uint8Array.from(x))`)([...x]);give(c);g('known.clear()');give(c);c[c.length>>1]^=1;give(c);give(c.subarray(0,30));give([8,1]);give(Buffer.alloc(3000,8))}
 await pass(2500);assert.equal(JSON.stringify([look(phone),look(again)]),was,'old and broken messages');
 // Lost packets heal at the next meeting.
 lose=x=>x===t&&Math.random()<.5;earn(phone,7);phone('for(let n=60;n<75;n++){holdStars(n,new Uint8Array(512).fill(9));stir(n)}');await pass(4000);lose=()=>false;
 again('hail()');await pass(8000);again('hail()');await pass(6000);assert(look(again).light===1512&&look(again).stars===look(phone).stars,'healed '+[look(again).light,look(again).stars,look(phone).stars]);
 console.log('PASS sealed messages, replays, damage and lost packets');

 // Codes, addresses and a clock that is wrong by a year.
 for(const [text,ok] of [[code.toUpperCase().match(/.{4}/g).join('-'),1],[shown,1],[code.replace(/0/g,'O').replace(/1/g,'l'),1],[code.slice(0,-1),0],[(code[0]==='x'?'y':'x')+code.slice(1),0],['',0]])assert.equal(phone(`readCode(${JSON.stringify(text)})`),ok?code:'',text);
 const c1=await open('laptop'),c2=await open('phone');earn(c1,50);c2.me.skew=-365*864e5;await pair(c1,c2);
 for(const g of [c2,c1,c2]){g('takeTurn()');await pass(1500);assert(!look(g).rest);earn(g,10);await pass(1500)}
 assert(look(c1).light===80&&look(c2).light===80&&look(c1).rest&&look(c1).shelf+look(c2).shelf===0);
 // No room for the present planet: nothing is replaced.
 const full=await open('phone');earn(full,33);full('home.name="Kept"');const host=await open('laptop');earn(host,500);await pair(host,full);
 const set=full.disk.setItem;full.disk.setItem=(k,v)=>{if(/shelf|estate/.test(k))throw Error('quota');set(k,v)};full("$('take').onclick()");await pass(1500);
 assert(look(full).name==='Kept'&&look(full).light===33&&!full('link'));
 // The file never carries the secret.
 assert(!phone('packAll()').includes(phone('link.code')));
 console.log('PASS codes, a wrong clock, no room, and a file without the secret');process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
