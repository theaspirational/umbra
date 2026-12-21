// SPDX-License-Identifier: MPL-2.0
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2];
let stamp=10000;
const saved=new Map,storage={getItem:k=>saved.get(k),setItem:(k,v)=>saved.set(k,v)};
const start=()=>load(file,null,'https://pilot.example/',{localStorage:storage,performance:{now:()=>stamp}});
const a=start(),b=start(),c=start();
for(let game of [a,b,c])game('arrival();startPublic()');
function frame(sender,kind=3){return 'Uint8Array.from(['+[...sender('publicPacket('+kind+')')]+'])'}
function deliver(source,dest,kind){dest('hear('+frame(source,kind)+')')}
deliver(a,b);deliver(c,b);deliver(b,a);
assert.equal(b('nearby.size'),2);
assert.equal(a('nearby.size'),1);
const first=frame(b);
b('me.x=53;bits=31');deliver(b,a);
a('hear('+first+')');
assert(a('Array.from(nearby.values())[0].tx===53&&bits===0'));
assert(a('roster.size===1&&team.size===0'));
b("jump(503)");deliver(b,a,4);deliver(b,a);
assert(a('stage===1&&nearby.size===0&&[...roster.values()][0].at===503'));
stamp+=17000;a('sweep()');assert(a('roster.size===0'));
a('jump(9999);jump(1);pulse()');
assert(a('findable()&&stage===1'));
a("$('course').onclick();for(let i=0;i<400;i++)flight(1/90)");
assert.equal(a('archive.size'),1);assert(a('!findable()'));
a('me.cd=0;pulse();salvage()');assert.equal(a('archive.size'),1);
a('jump(2);pulse();me.x=artifact.x;me.y=artifact.y;salvage()');
assert.equal(a('level()'),2);
assert.equal(start()('experience'),a('experience'));
assert(a('new Set(Array.from({length:9999},(_,i)=>relic(i+1).grade)).size===5'));
a('switchPublic(false)');assert.equal(start()('online'),false);
b('enablePlay()');assert(b('!publicMode&&enabled&&!airStage&&stage===1'));
deliver(c,b);assert.equal(b('nearby.size'),0);
const copy=load(file,b('roomFile()'));
assert(copy('!publicMode&&enabled&&airStage===0'));
assert(!copy("configureNode('ws://server.example/mqtt')"));
assert(copy("configureNode('wss://server.example/mqtt')"));
console.log('PASS public discovery, expiry, isolation, travel, salvage, progression and storage');
assert(a('(()=>{for(let n=1;n<=9999;n++){let p=relic(n);if(beacons(n).some(q=>distance(q,p)<95))return false}return true})()'));
console.log('PASS artifact and beacon clearance in all 9999 sectors');

// Private p1 rooms still follow the five-beacon course.
const pilot=start();
pilot('online=false;enablePlay()');
for(let i=1;i<=5;i++){
 pilot("$('course').onclick();for(let frame=0;frame<1400&&target;frame++)flight(1/90)");
 assert.equal(pilot('score()'),i);
}
assert(pilot('gate'));
pilot("$('course').onclick();for(let frame=0;frame<1400&&stage===1;frame++)flight(1/90)");
assert.equal(pilot('stage'),2);
console.log('PASS one-tap course to a relic, five beacons and the sector gate');

// Public and solo games share a seamless, wrapped coordinate system.
const play=()=>load(file,null,'https://pilot.example/',{performance:{now:()=>stamp},localStorage:storage});
const g=play();
g('online=false;resetFlight(0,0);W=800;H=600;centX=400;centY=339;scale=viewScale=1');
assert(g(`(()=>{
 for(let n=1;n<=9999;n++){
  let x=gx(n),y=gy(n);
  if(tile(x,y)!==n||zone(n)===zone(tile(x+1,y))||zone(n)===zone(tile(x,y+1)))return false
 }
 return new Set([1,2,tile(-1,0),tile(0,-1),tile(0,1)].map(zone)).size===5
})()`));
g('aim(623,339);for(let i=0;i<920;i++)flight(1/90)');
assert(g('heading&&stage===2&&me.x<0&&globalPos()[0]>2400&&me.vx>247&&!gate&&!bits'));
stamp+=12000;
g('resetFlight(2050,0);aim(530,339);for(let i=0;i<12;i++)flight(1/90)');
stamp+=148;
g('aim(535,341);keys.add("ShiftLeft");for(let i=0;i<240;i++)flight(1/90);keys.clear()');
assert(g('stage===3&&me.x===-2020&&abs(me.y)<1e-6&&!target&&!heading&&me.vx===0&&me.vy===0'));
g('sector(tile(50,49));resetFlight(2101,2102);crossTile()');
assert(g('gx(stage)===-50&&gy(stage)===-49&&me.x===-2099&&me.y===-2098'));
g('steerTo({x:-2105,y:-2107});for(let i=0;i<120;i++)flight(1/90)');
assert(g('gx(stage)===50&&gy(stage)===49&&me.x===2095&&me.y===2093&&!target'));
g('routeTo(tile(-50,49))');
assert(g('gx(stage)===50&&target.x===4200'));
g('for(let i=0;i<1400&&target;i++)flight(1/90)');
assert(g('gx(stage)===-50&&me.x===0&&!target&&!atGate()'));
g('flyToGoal();for(let i=0;i<900&&target;i++)flight(1/90)');
assert(g('atGate()&&!bits'));
g('routeTo(1)');
assert(g('stage===1&&warp===1&&!target&&!heading&&!atGate()'));
console.log('PASS grid bijection and edges, cruise, double tap, corner wrap, autopilot and gate');
const miner=play(),other=play();
for(const run of [miner,other])run('online=true;startPublic();resetFlight(0,0)');
miner('flight(.01)');
assert(miner('!beam&&belt(1)[0].hp===4'));
miner('age=2.2;flight(.01)');
assert(miner('beam&&beam.p.hp===3&&drops.length===0'));
deliver(miner,other);
assert.equal(other('belt(1)[0].hp'),3);
miner('for(let i=0;i<84;i++)flight(1/90)');
assert(miner('!belt(1)[0].hp&&drops.length===5&&sparks.length===13'));
deliver(miner,other);
assert(other('!belt(1)[0].hp&&drops.length===0'));
other('readHit(1,4);readHit(255,0)');
assert.equal(other('belt(1)[0].hp'),0);
miner('let initialShards=shards;steerTo(belt(1)[0]);for(let i=0;i<180;i++)flight(1/90)');
assert(miner('shards===initialShards+5&&!drops.length'));
assert.equal(play()('shards'),miner('shards'));
miner('age+=49;flight(.01)');
assert(miner('belt(1)[0].hp>0'));
for(const run of [miner,other]){
 run('resetFlight(2099,0);heading={x:1,y:0};for(let i=0;i<18;i++)flight(1/90)');
 assert(run('stage===2&&airStage===2&&nearby.size===0&&heading.x===1'));
}
deliver(miner,other);deliver(other,miner);
assert(miner('nearby.size===1')&&other('nearby.size===1'));
other('steerTo(belt(2)[0]);for(let i=0;i<920;i++)flight(1/90)');
assert(other('!belt(2)[0].hp&&!drops.length'));
console.log('PASS familiar, shared asteroid HP, shard rewards, respawn, paired crossing and reef');
