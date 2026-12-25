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
 B(`forgetPlanet('${addr(C)}')`);C('talks.clear()');await net.pass(500);wish(C,B);await net.until(20000,()=>C(`talks.get('${addr(B)}')?.unknown`),'C hears that B does not know it');assert(!B(`talks.has('${addr(C)}')`));wish(C,null);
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
 console.log('PASS an old copy and an empty book catch up from the other side');

 // ---------- what others say ----------
 {const V=await net.open(file),F=await net.open(file),X=await net.open(file),S=await net.open(file);await meet(V,F,X,S);
  trust(V,F,10);trust(F,X,10);trust(S,X,10);const deal=async(a,b,n)=>{wish(a,b);await net.until(20000,()=>talk(a,b),'a talk');give(a,b,n);say(a,b);await net.until(9000,()=>row(b,a).ok===n,'owed');settle(b,a,n);say(b,a);await net.until(9000,()=>row(a,b).owes===0,'back');await net.pass(1500);wish(a,null)};
  await deal(F,V,6);await deal(X,F,8);await deal(X,S,9);
  assert.equal(X('rowsKept().filter(r=>r.w).length'),2,'X holds the words of F and S');assert.equal(row(V,X).e,0);
  const m=net.wire.length;wish(X,V);await net.until(20000,()=>talk(X,V)&&talk(V,X),'X and V talk');assert.equal(X(`showStanding('${addr(V)}')`),2);await net.pass(4000);
  assert.deepEqual(JSON.parse(V(`JSON.stringify(rowOf('${addr(X)}').r.map(w=>[w[0],w[1]]))`)),[[addr(F),8]],'V hears only of F, whom it knows from its own dealings');
  assert.equal(V(`standingOf(rowOf('${addr(X)}'))`).score,3,'half of what F gave back itself');assert(!V(`book.rows.has('${addr(S)}')`));
  // A flood of messages from somebody we know costs little.
  let checked=0;V('f=>{const g=takeSheets;takeSheets=(a,b,c,d)=>{f();return g(a,b,c,d)}}')(()=>checked++);
  for(let i=0;i<200;i++)X(`talks.get('${addr(V)}').out.push(joined([2],new Uint8Array(24),...rowOf('${addr(V)}').m.map(x=>x.b)))`);await net.pass(9000);assert(checked<45,checked+' of 200 looked at');
  for(const g of [V,F,X,S])net.close(g)}
 console.log('PASS words of others reach only those who know the speaker, and a flood is ignored');

 // ---------- side by side, without any server ----------
 const off=()=>net.open(file,{online:false}),show=(g,to)=>[...g(to?`noteFor('${addr(to)}')`:'cardNote()')],see=(g,b)=>JSON.parse(g('b=>JSON.stringify(takeNote(Uint8Array.from(b)))')(b),(k,v)=>k==='row'?undefined:v);
 {const X=await off(),Y=await off(),Z=await off();X('home.name="Xenon"');Y('home.name="Yarrow"');const w=net.wire.length;
  assert.equal(see(Y,show(X)).address,addr(X));assert.equal(Y(`planets.get('${addr(X)}').n`),'Xenon','a card held out makes us known');trust(Y,X,10);
  assert.equal(see(X,show(Y,X)).address,addr(Y));give(X,Y,4);const n=show(X,Y);let r=see(Y,n);assert.equal(r.news.counted,4);assert(n.length<5700,'one message, '+n.length+' bytes');
  assert.equal(see(Y,n).news.change,0,'the same picture twice');assert.equal(see(X,n).own,true);assert.equal(see(Z,n).other,true,'a promise for somebody else');
  settle(Y,X,1);see(X,show(Y,X));assert.equal(row(X,Y).owes,-3);
  for(const at of [0,1,30,60,900,2030,2100,2300,3900]){const bad=[...n];bad[at]^=1;const before=row(Y,X);see(Y,bad);assert.deepEqual(row(Y,X),before)}for(const l of [0,1,2,33,58,59,2000,2200])assert(!see(Y,n.slice(0,l))||l>32);
  // X lost its book. Y sees that from its message and gives the sheet back with its own.
  X.disk.setItem('umbra/p3/rings/promises','{}');net.close(X);const X2=await net.open(file,{disk:X.disk,online:false});see(Y,show(X2,Y));see(X2,show(Y,X2));assert.equal(row(X2,Y).owes,-3);
  assert.equal(net.wire.length,w,'not one byte went over a server');for(const g of [X2,Y,Z])net.close(g)}
 console.log('PASS side by side: cards, promises, a lost book, and no server');

 // ---------- linked devices ----------
 {const P=await net.open(file),L=await net.open(file,{kind:'laptop'}),Q=await net.open(file,{online:false});P('home.name="Pine"');P('shards=50;saveShards();saveHome()');
  see(P,show(Q));see(Q,show(P));trust(P,Q,10);P('choosePot(100)');give(P,Q,2);give(Q,P,9);see(P,show(Q,P));
  P('startPair()');await net.until(5000,()=>P('!!pair'),'a code');L(`join(readCode(${JSON.stringify(P('pageLink(pair.code)'))}))`);await net.until(12000,()=>L('!!link&&!link.fresh'),'linked');
  await net.until(40000,()=>row(L,Q).owes===7&&L('bookMark()')===P('bookMark()'),'the laptop holds the same promises');assert.equal(L('book.pot'),100);
  // The laptop flies now, and the phone hears what it does.
  L('takeTurn()');await net.pass(2000);settle(L,Q,3);give(L,Q,6);await net.until(40000,()=>L('bookMark()')===P('bookMark()'),'the phone too');assert.equal(row(P,Q).owes,-2);
  assert(new Set(net.wire.filter(m=>m.t.startsWith('umbra/s1/')).map(m=>m.body.length)).size<=2,'two sizes only');for(const g of [P,L,Q])net.close(g)}
 console.log('PASS linked devices hold one book, and the servers cannot tell it from stars');process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
