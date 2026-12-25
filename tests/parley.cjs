// SPDX-License-Identifier: MPL-2.0
// Two planets talk about what they owe each other, over servers that everybody can listen to.
const net=require('./net.cjs'),assert=require('node:assert/strict');
const {addr,row,trust,give,settle,forgive}=require('./promises.cjs');
const file=process.argv[2],near=(g,x)=>g(`sector(tile(-6,2));resetFlight(${x},0);port=0;moved=true`);
const talk=(g,h)=>g(`!!talks.get('${addr(h)}')`),say=(g,h)=>g(`deliverSheets('${addr(h)}')`);
const proved=(g,h)=>g(`[...pilots.values()].some(p=>p.planet&&p.card==='${addr(h)}')`);
const wish=(g,h)=>g(`wished=${h?`'${addr(h)}'`:null}`);
async function meet(...all){all.forEach((g,i)=>{near(g,i*200);g('showPlanet()')});await net.until(30000,()=>all.every(g=>all.every(h=>g===h||proved(g,h))),'everyone knows everyone')}
module.exports={near,meet,talk,proved,wish};

if(require.main===module)(async()=>{
 const A=await net.open(file),B=await net.open(file,{kind:'laptop'}),C=await net.open(file);
 A('home.name="Solanum"');B('home.name="Borshch"');C('home.name="Chai"');await meet(A,B,C);
 assert(net.wire.every(m=>!m.t.startsWith('umbra/c1/')),'nobody talks without a reason');
 let mark=net.wire.length;trust(B,A,10);wish(A,B);await net.until(9000,()=>talk(A,B)&&talk(B,A),'a talk');wish(A,null);
 await net.pass(1500);assert.equal(A(`latest(rowOf('${addr(B)}').o).room`),10,'A hears how far it is trusted');
 give(A,B,3);say(A,B);await net.until(3000,()=>row(B,A).ok===3,'the promise');await net.until(3000,()=>!A(`waiting(rowOf('${addr(B)}'))`),'B has it');
 settle(B,A,3);say(B,A);await net.until(3000,()=>row(A,B).owes===0,'given back');
 // What the servers and C could see.
 // The sky carries the cards that everybody just showed on purpose.
 const seen=net.wire.slice(mark).filter(m=>m.t!=='umbra/p4/rings/sky'),all=Buffer.concat(seen.map(m=>m.body)).toString('latin1');
 for(const g of [A,B])for(const s of [g('ownKeys().k.d'),addr(g)])assert(!all.includes(s));
 for(const g of [A,B])assert(!all.includes(Buffer.from(g(`unspell('${addr(g)}')`)).toString('latin1')),'no address in the open');
 const doors=C(`lanes.get('${addr(B)}').name`);assert(seen.some(m=>m.t===doors&&m.body.length>6000),'C can hear that somebody called B');
 assert.equal(C('talks.size'),0);assert.equal(C('book.rows.size'),0);
 // C repeats everything it heard at the door and on the sealed topics.
 const was=[row(A,B),row(B,A)];for(const m of seen)for(const g of [A,B])g('(t,b)=>wires.get(t)?.(Uint8Array.from(b))')(m.t,[...m.body]);
 await net.pass(4000);assert.deepEqual([row(A,B),row(B,A)],was,'a replay changes nothing');
 console.log('PASS a private talk: the caller has no name at the door, and a replay changes nothing');

 // C calls B and says it is A.
 const realC=addr(C);C(`globalThis.trueKeys=ownKeys;ownKeys=()=>({...trueKeys(),address:'${addr(A)}'})`);wish(C,B);const calls=()=>net.wire.filter(m=>m.from===C.me.name&&m.t.startsWith('umbra/c1/')).length,c0=calls();
 await net.until(9000,()=>calls()>c0,'C introduces itself');await net.pass(2000);assert(!B(`[...talks.values()].some(t=>t.seen===undefined&&t.address==='${addr(A)}')`)&&!B(`talks.has('${realC}')`));C('ownKeys=trueKeys;talks.clear()');await net.pass(20000);
 {wish(C,B);await net.until(40000,()=>talk(C,B)&&talk(B,C),'C talks');wish(C,null);
  // Its sheets carry the name of A, signed by C.
  const before=row(B,A);C(`(b,a)=>{const s=writeSheet(b,{ver:0,line:1,n:9,t:9,p:9,s:9,f:9,P:0,S:0,F:0,room:0,ok:0}),m=s.slice(0,128);m.set(unspell(a),16);const x=joined(m,sign(dayKey(),m));talks.get(b).out.push(joined([2],new Uint8Array(24),x))}`)(addr(B),addr(A));
  await net.pass(3000);assert.deepEqual(row(B,A),before)}
 // Someone B forgot, or never met, is told so.
 B(`forgetPlanet('${addr(C)}')`);C('talks.clear()');await net.pass(500);wish(C,B);await net.pass(15000);assert(!B(`talks.has('${addr(C)}')`));wish(C,null);
 console.log('PASS a name has to be proved in the talk too, and strangers are turned away');

 // Signed while apart: it is delivered at the next meeting, by itself.
 near(A,0);net.close(B);await net.pass(20000);assert(!talk(A,B));give(A,B,4);assert(!say(A,B));assert(A(`waiting(rowOf('${addr(B)}'))`));
 const B2=await net.open(file,{disk:B.disk});near(B2,150);await net.until(40000,()=>row(B2,A).ok===4,'delivered later');await net.pass(3000);assert(!A(`waiting(rowOf('${addr(B2)}'))`));
 // A bad network loses two of three messages.
 let k=0;net.lose=m=>m.t.startsWith('umbra/c1/')&&++k%3!==0;give(A,B2,2);say(A,B2);await net.until(30000,()=>row(B2,A).ok===6,'through the noise');net.lose=()=>false;
 console.log('PASS promises made apart arrive at the next meeting, also over a bad network');

 // ---------- an old copy, a lost book, two devices ----------
 await net.pass(3000);
 const old=net.disk(Object.fromEntries(A.disk.m));give(A,B2,3);say(A,B2);await net.until(5000,()=>row(B2,A).ok===9,'nine');net.close(A);
 // A goes back to a copy from before the last promise, on a new device: B gives the missing sheet back.
 {const o=JSON.parse(old.getItem('umbra/p3/rings/promises'));for(const b of Object.values(o))b.line=0;old.setItem('umbra/p3/rings/promises',JSON.stringify(o))}
 const A2=await net.open(file,{disk:old});assert.equal(row(A2,B2).owes,-6);near(A2,0);
 give(A2,B2,1);await net.until(40000,()=>row(A2,B2).owes===-10&&row(B2,A2).ok===10,'the old copy catches up');
 // All is lost but the keys.
 const bare=net.disk(Object.fromEntries(A2.disk.m));bare.setItem('umbra/p3/rings/promises','{}');net.close(A2);const A3=await net.open(file,{disk:bare});near(A3,0);assert.equal(row(A3,B2).owes,0);
 wish(A3,B2);await net.until(40000,()=>row(A3,B2).owes===-10,'the other side remembers the debt');wish(A3,null);
 // The creditor went back to an old copy: an honest debtor returns the promises, and trust that was given stays given.
 trust(B2,A3,10);const b3=net.disk(Object.fromEntries(B2.disk.m));b3.setItem('umbra/p3/rings/promises','{}');net.close(B2);const B3=await net.open(file,{disk:b3});near(B3,150);
 assert.equal(row(B3,A3).owes,0);wish(B3,A3);await net.until(40000,()=>row(B3,A3).owes===10,'the debtor brings it');await net.pass(3000);assert.equal(row(B3,A3).ok,10,'what counted before counts again');
 net.close(A3);net.close(B3);net.close(C);
 console.log('PASS an old copy and an empty book catch up from the other side');process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
