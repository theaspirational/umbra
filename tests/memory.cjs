// SPDX-License-Identifier: MPL-2.0
const load=require('./compat.cjs'), assert=require('node:assert/strict');
const file=process.argv[2],fork=process.argv[3];
const local=new Map;
const localStorage={get length(){return local.size},key:i=>[...local.keys()][i],setItem:(k,v)=>local.set(k,v),getItem:k=>local.get(k)};
function pilot(storage=localStorage,path=file){
 const g=load(path,null,'https://player.example/',{localStorage:storage});
 g('openMemory();sector(tile(-6,2));resetFlight(0,0)');
 return g
}
// The sky file of 4.1 and earlier, written here because the game only reads it now.
const snapshot=g=>{g(`globalThis.old=()=>{let a=[...magic];for(let n of [...skies.keys()].sort((a,b)=>a-b))a.push(n>>8,n&255,...skies.get(n));let h=checkSky(a);return [...a,h>>>24,h>>>16&255,h>>>8&255,h&255]}`);return [...g('old()')]};
const a=pilot();
a('age=4;flight(.02)');
assert.equal(a('skies.size'),0);
a('steerTo({x:130,y:-20});for(let i=0;i<270;i++)flight(1/90)');
assert(a('litCount.get(stage)>0'));
assert.deepEqual(snapshot(pilot()),snapshot(a));
a('absorb(9999,new Uint8Array(512).fill(128))');
const initial=snapshot(a),bytes=data=>'Uint8Array.from(['+data+'])';
const b=pilot(null);
b('absorb(9999,new Uint8Array(512).fill(1))');
assert(b('mergeSnapshot('+bytes(initial)+')')>512);
assert.equal(b('litCount.get(9999)'),1024);
assert.equal(b('mergeSnapshot('+bytes(initial)+')'),0);
assert.equal(b('experience+archive.size+shards'),0);
const bad=initial.slice();bad[50]^=1;
const before=snapshot(b);
for(const blob of [bad,initial.slice(0,-1),[]])assert.throws(()=>b('mergeSnapshot('+bytes(blob)+')'));
assert.deepEqual(snapshot(b),before);
if(fork)assert.throws(()=>pilot(null,fork)('mergeSnapshot('+bytes(initial)+')'));
console.log('PASS companion, reload, snapshot union, checksum and separate worlds');
