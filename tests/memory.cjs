// SPDX-License-Identifier: MPL-2.0
// The companion flies along and leaves nothing behind. What a familiar woke in 4.17 and
// earlier is neither read nor touched, and a linked device that still has it hears no contradiction.
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2],local=new Map,opened=[];
const localStorage={get length(){return local.size},key:i=>[...local.keys()][i],setItem:(k,v)=>local.set(k,String(v)),getItem:k=>local.get(k)??null};
const pilot=()=>load(file,null,'https://player.example/',{localStorage,indexedDB:{open:n=>{opened.push(n);throw Error('no')}}});
const root=pilot()('root'),key=root+'m1/77',woken=Buffer.alloc(512,3).toString('base64');
local.set(key,woken);
const a=pilot();
a('settle();sector(tile(-6,2));resetFlight(0,0);age=4;flight(.02)');
const gap=()=>a('hypot(wisp.x-me.x,wisp.y-me.y)');
assert(gap()<90);
a('steerTo({x:900,y:-20})');for(let i=0;i<60;i++){a('for(let i=0;i<6;i++)flight(1/90)');assert(gap()<140,'the companion stays near: '+gap())}
a('arrive(tile(-5,2),700,-300)');assert(gap()<50,'and is there at once after a jump');
a('for(let i=0;i<90;i++)flight(1/90);saveHome();saveRelics()');
assert.equal(local.get(key),woken);assert.deepEqual([...local.keys()].filter(k=>k.includes('m1/')),[key]);assert.deepEqual(opened,[]);
assert.equal(a('oldStars.size+experience()+archive.size'),0,'it counts for nothing');
console.log('PASS the companion flies along, and what earlier versions kept stays as it was');

// What a linked device sends is joined in any order, and one number tells when both have the same.
const b=pilot(),c=pilot(),bits=(n,v)=>`holdStars(${n},new Uint8Array(512).fill(${v}));`,marks=g=>g("skyMark()+' '+farMark()");
const bare=marks(b);b(bits(5,0));assert.equal(b('oldStars.size'),0,'a square without stars is none');assert.equal(marks(b),bare);
b(bits(5,1)+bits(5,8)+bits(1100,2)+'remember(5)');c('remember(5);'+bits(1100,2)+bits(5,8));assert.notEqual(marks(b),marks(c));
c(bits(5,1));assert.equal(marks(b),marks(c));assert.equal(b('oldStars.get(5).every(x=>x===9)'),true);
b('holdStars(9,new Uint8Array(511).fill(1))');assert.equal(b('oldStars.size'),2,'nothing of another length');
assert.equal(b('level()'),c('level()'));
console.log('PASS stars of older linked devices are handed back as they came');
