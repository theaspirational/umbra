// SPDX-License-Identifier: MPL-2.0
const load=require('./compat.cjs'), assert=require('node:assert/strict');
const file=process.argv[2],fork=process.argv[3];
const local=new Map;
const localStorage={get length(){return local.size},key:i=>[...local.keys()][i],setItem:(k,v)=>local.set(k,v),getItem:k=>local.get(k)};
function pilot(storage=localStorage,path=file){
 const g=load(path,null,'https://player.example/',{localStorage:storage});
 g('openMemory();online=false;resetFlight(0,0)');
 return g
}
const a=pilot();
a('age=4;flight(.02)');
assert.equal(a('skies.size'),0);
a('target={x:130,y:-20};for(let i=0;i<270;i++)flight(1/90)');
assert(a('litCount.get(1)>0'));
assert.deepEqual([...pilot()('snapshot()')],[...a('snapshot()')]);
a('absorb(9999,new Uint8Array(512).fill(128))');
const initial=[...a('snapshot()')],bytes=data=>'Uint8Array.from(['+data+'])';
const b=pilot(null);
b('absorb(9999,new Uint8Array(512).fill(1))');
assert(b('mergeSnapshot('+bytes(initial)+')')>512);
assert.equal(b('litCount.get(9999)'),1024);
assert.equal(b('mergeSnapshot('+bytes(initial)+')'),0);
assert.equal(b('bits+experience+archive.size'),0);
const bad=initial.slice();bad[50]^=1;
const before=[...b('snapshot()')];
for(const blob of [bad,initial.slice(0,-1),[]])assert.throws(()=>b('mergeSnapshot('+bytes(blob)+')'));
assert.deepEqual([...b('snapshot()')],before);
if(fork)assert.throws(()=>pilot(null,fork)('mergeSnapshot('+bytes(initial)+')'));
const c=pilot(null);
c('online=true;startPublic()');
c('let msg=new Uint8Array(524);msg[0]=5;msg[2]=1;msg[6]=1;msg[11]=2;msg[12]=128;msg');
c('hearSky(msg);msg[11]=1;msg[0]=4;hearSky(msg)');
assert.equal(c('skies.size'),0);
c('msg[0]=5;hearSky(msg);hearSky(msg)');
assert.equal(c('litCount.get(1)'),1);
c('switchPublic(false);msg[12]=1;hearSky(msg)');
assert.equal(c('litCount.get(1)'),1);
c('enablePlay();hearSky(msg);wander(.5)');
assert.equal(c('litCount.get(1)'),1);
assert.equal(c('memRadio'),null);
console.log('PASS companion, reload, snapshot union, checksum, fork, sector, solo and private isolation');
