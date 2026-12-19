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

// The same button should handle both the nearest beacon and the open gate.
const pilot=start();
pilot('online=false;arrival()');
for(let i=1;i<=5;i++){
 pilot("$('course').onclick();for(let frame=0;frame<1400&&target;frame++)flight(1/90)");
 assert.equal(pilot('score()'),i);
}
assert(pilot('gate'));
pilot("$('course').onclick();for(let frame=0;frame<1400&&stage===1;frame++)flight(1/90)");
assert.equal(pilot('stage'),2);
console.log('PASS one-tap course to a relic, five beacons and the sector gate');
