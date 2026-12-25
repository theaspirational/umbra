// SPDX-License-Identifier: MPL-2.0
// Promises between planets: the book itself, and every way to cheat it that we could think of.
const net=require('./net.cjs'),assert=require('node:assert/strict');
const file=process.argv[2],BOOK='umbra/p3/rings/promises';
const addr=g=>g('ownKeys().address');
const row=(g,h)=>JSON.parse(g(`JSON.stringify((r=>({owes:owes(r),ok:r.ok,limit:limitOf(r),room:roomFor(r),e:r.e,c:r.c,lines:totals(r.m).p+'/'+totals(r.o).p,m:r.m.length,o:r.o.length,h:r.h.length}))(rowOf('${addr(h)}')))`));
const sheets=(g,to)=>[...g(`mySheets('${to}').map(x=>x.b)`)].map(b=>Buffer.from(b));
const held=(g,h)=>[...g(`(r=>r.m.concat(r.o).map(x=>x.b))(rowOf('${addr(h)}'))`)].map(b=>Buffer.from(b));
// Hands sheets from g to h as another device would after its key was proved.
const hand=(g,h,list=sheets(g,addr(h)))=>{const r=h(`(a,v,pk,l)=>JSON.stringify(takeSheets(a,v,Uint8Array.from(pk),l.map(b=>readSheet(Uint8Array.from(b))).filter(Boolean)),(k,v)=>k==='row'?undefined:v)`)(addr(g),g('ownKeys().k.v'),[...g('dayKey().pk')],list.map(b=>[...b]));return JSON.parse(r)};
const both=(g,h)=>{for(let i=0;i<3;i++){hand(g,h);hand(h,g)}};
const trust=(g,h,n)=>assert(g(`chooseTrust('${addr(h)}',${n})`)),give=(g,h,n)=>!!g(`promiseUnits('${addr(h)}',${n})`),settle=(g,h,n)=>!!g(`settleUnits('${addr(h)}',${n})`),forgive=(g,h,n)=>!!g(`forgiveUnits('${addr(h)}',${n})`);
const clone=(g,o)=>net.open(file,{disk:net.disk(Object.fromEntries(g.disk.m)),...o});
const days=n=>{net.clock+=n*864e5};
module.exports={addr,row,hand,both,trust,give,settle,forgive};

if(require.main===module)(async()=>{
 const A=await net.open(file),B=await net.open(file),C=await net.open(file);
 // ---------- promise, give back, let go ----------
 assert.deepEqual(row(A,B),{owes:0,ok:0,limit:0,room:0,e:0,c:0,lines:'0/0',m:0,o:0,h:0});
 trust(B,A,10);assert(give(A,B,3));assert.equal(row(A,B).owes,-3);let r=hand(A,B);assert(r.theirs&&r.change===3&&r.counted===3);
 assert.equal(row(B,A).owes,3);assert.equal(row(B,A).room,7);both(A,B);
 const told=g=>JSON.parse(g(`JSON.stringify((x=>({room:x.room,ok:x.ok,P:x.P}))(latest(rowOf('${addr(B)}').o)))`));
 assert.deepEqual(told(A),{room:7,ok:3,P:3},'A hears that it counts and how much is left');
 assert(!settle(A,B,1)&&!forgive(A,B,1),'nobody but the creditor can end a debt');assert(!settle(B,A,4)&&!give(A,B,0)&&!give(A,B,1.5)&&!give(A,B,-1)&&!give(A,B,101));
 assert(settle(B,A,2));both(A,B);assert.equal(row(A,B).owes,-1);assert.equal(row(B,A).e,2);
 assert(forgive(B,A,1));both(A,B);assert.equal(row(A,B).owes,0);assert.equal(row(B,A).e,2,'what is let go was not given back');
 // B takes something from A: the debt of A goes first, and that counts as given back.
 give(A,B,5);both(A,B);trust(A,B,10);give(B,A,7);both(A,B);assert.equal(row(A,B).owes,2);assert.equal(row(B,A).owes,-2);assert.equal(row(B,A).e,7);assert.equal(row(A,B).e,0);
 assert(settle(A,B,2));both(A,B);assert.equal(row(B,A).owes,0);
 const again=await clone(B);net.close(B);assert.deepEqual(row(again,A),row(B,A),'the book stays after a restart');
 console.log('PASS promise, give back, let go, and both books agree');

 // ---------- any order, any number of times ----------
 {const P=await net.open(file),Q=await net.open(file),all=[];trust(Q,P,10);trust(P,Q,10);
  for(let i=0;i<14;i++){const p=i%3?P:Q,q=i%3?Q:P;if(!(i%4===3&&settle(q,p,1)))give(p,q,1+i%3);both(P,Q);all.push(...held(P,Q),...held(Q,P))}
  const want=row(P,Q).owes;assert.equal(row(Q,P).owes,-want);
  let s=5;const rnd=n=>(s=s*48271%2147483647)%n;
  for(let round=0;round<4;round++){const X=await clone(P);X.disk.setItem(BOOK,'{}');net.close(X);const Y=await net.open(file,{disk:X.disk});
   const mix=[...all,...all].sort(()=>rnd(3)-1);for(let i=0;i<mix.length;i+=5)hand(Q,Y,mix.slice(i,i+5));
   assert.equal(row(Y,Q).owes,want,'the order does not matter');net.close(Y)}
  for(const b of all.slice(0,12))hand(Q,P,[b]);assert.equal(row(P,Q).owes,want,'an old sheet changes nothing');
  net.close(P);net.close(Q)}
 console.log('PASS sheets in any order, twice, or long after');

 // ---------- sheets that somebody made up ----------
 {const s=sheets(A,addr(C))[0]||0;trust(C,A,10);give(A,C,4);const good=sheets(A,addr(C)).at(-1),before=row(C,A);
  for(const at of [4,8,16,48,80,84,88,99,103,107,127,128,2000,3436]){const bad=Buffer.from(good);bad[at]^=1;hand(A,C,[bad]);assert.deepEqual(row(C,A),before,'one bit at '+at)}
  const D=await net.open(file);give(D,C,4);const other=sheets(D,addr(C)).at(-1);hand(A,C,[other]);assert.deepEqual(row(C,A),before,'the sheet of another planet');
  // A sheet for C shown to D, and a sheet of A signed by D.
  hand(A,D,[good]);assert.equal(row(D,A).owes,0);
  const forged=D(`(to,from)=>{const b=writeSheet(to,{ver:0,line:1,n:1,t:1,p:4,s:0,f:0,P:0,S:0,F:0,room:0,ok:0});const m=b.slice(0,128);m.set(unspell(from),16);return joined(m,sign(dayKey(),m))}`)(addr(C),addr(A));
  hand(A,C,[Buffer.from(forged)]);assert.deepEqual(row(C,A),before);
  // Absurd numbers of a planet that signs them itself.
  const huge=(p,s,f,n)=>Buffer.from(D(`(to,p,s,f,n)=>writeSheet(to,{ver:0,line:7,n,t:9,p,s,f,P:0,S:0,F:0,room:0,ok:0})`)(addr(C),p,s,f,n));
  for(const h of [huge(4e9,0,0,1),huge(1e9,0,0,2),huge(0,0,2e6,3)])hand(D,C,[h]);assert.equal(row(C,D).owes,0);
  hand(D,C,[huge(5e5,0,0,4)]);assert.equal(row(C,D).owes,5e5);assert.equal(row(C,D).ok,0,'a promise that nobody trusts does not count');
  assert(good.length===3437&&s!==undefined);hand(A,C,[good]);assert.equal(row(C,A).ok,4);net.close(D)}
 console.log('PASS changed, borrowed, forged and absurd sheets');

 // ---------- a limit protects ----------
 {const P=await net.open(file),Q=await net.open(file);trust(Q,P,10);give(P,Q,8);both(P,Q);give(P,Q,8);const r=hand(P,Q);
  assert.deepEqual([r.change,r.counted],[8,2]);assert.deepEqual([row(Q,P).owes,row(Q,P).ok],[16,10],'over the limit it is kept and does not count');
  hand(Q,P);assert.equal(P(`latest(rowOf('${addr(Q)}').o).ok`),10,'and P hears of it');
  assert(forgive(Q,P,6));both(P,Q);assert.deepEqual([row(P,Q).owes,row(Q,P).owes,row(Q,P).ok],[-10,10,10]);
  // Trust that is taken back later does not touch what counted.
  trust(Q,P,0);assert.equal(row(Q,P).ok,10);assert.equal(row(Q,P).room,0);give(P,Q,1);hand(P,Q);assert.deepEqual([row(Q,P).owes,row(Q,P).ok],[11,10]);
  assert(Q(`countAll('${addr(P)}')`));assert.equal(row(Q,P).ok,11,'the player may say so');
  // Letting go beyond a debt is a promise by another name, and has the same limit.
  const sly=Buffer.from(P(`to=>{const s=lineState(rowOf(to).m,book.line);return writeSheet(to,{ver:0,line:book.line,n:s.n+1,t:9e9,p:s.p,s:s.s,f:s.f+500,P:0,S:0,F:0,room:0,ok:0})}`)(addr(Q)));hand(P,Q,[sly]);
  assert.equal(row(Q,P).ok,11);assert.equal(row(Q,P).owes,511);net.close(P);net.close(Q)}
 // Silence: after 30 days with a debt nothing new counts.
 {const P=await net.open(file),Q=await net.open(file);trust(Q,P,10);give(P,Q,2);both(P,Q);days(31);assert.equal(row(Q,P).room,0);give(P,Q,1);both(P,Q);assert.equal(row(Q,P).ok,2);
  settle(Q,P,1);both(P,Q);assert(row(Q,P).room>0,'something came back');net.close(P);net.close(Q)}
 console.log('PASS limits: nothing over them counts, and silence stops new debts');

 // ---------- many fresh planets of one person ----------
 {const V=await net.open(file);let got=0;const crowd=[];for(let i=0;i<9;i++){const S=await net.open(file);crowd.push(S);trust(V,S,10);give(S,V,10);hand(S,V);got+=row(V,S).ok}
  assert.equal(got,30,'nine planets get what three would');
  assert.equal(Math.max(...V(`choicesFor(rowOf('${addr(crowd[0])}'))`)),10,'a new planet cannot be trusted with more');
  // One of them gives everything back day after day, then takes as much as it can.
  const S=crowd[0];let paid=0,most=0;for(let d=0;d<40;d++){const o=row(V,S).owes;if(o>0){settle(V,S,o);paid+=o}both(V,S);days(1);const c=Math.max(...V(`choicesFor(rowOf('${addr(S)}'))`));trust(V,S,c);both(V,S);const room=row(V,S).room;if(room)give(S,V,room);both(V,S);most=Math.max(most,row(V,S).ok);
   const owed=V('rowsKept().reduce((n,r)=>n+r.ok,0)'),back=V('rowsKept().reduce((n,r)=>n+r.e,0)');assert(owed<=back+30,'never more than was given back and 30')}
  assert(most===100&&paid>=300,`${most} after ${paid}`);
  // Going round in circles in one day counts once.
  const T=await net.open(file);trust(V,T,10);V('choosePot(300)');for(let i=0;i<12;i++){give(T,V,10);both(T,V);settle(V,T,10);both(T,V)}assert.equal(row(V,T).e,10,'120 units back and forth in a day count as 10');
  net.close(T);for(const g of [V,...crowd])net.close(g)}
 console.log('PASS many fresh planets, and trust that takes time');
 // ---------- copies, old and new ----------
 {const P=await net.open(file),Q=await net.open(file);trust(Q,P,10);give(P,Q,2);both(P,Q);
  const line=g=>g('openBook().line'),copy=async(g,own)=>{const X=await net.open(file);X('f=>propose(unpack(f))')(g('pack([...skies])'));X('offer&&moveIn()');if(own)X(`book.line=${line(g)}`);return X};
  // The planet of P on two devices that do not hear of each other. Both promise something, to two devices of Q.
  const P2=await copy(P),Q2=await copy(Q);assert(addr(P2)===addr(P)&&line(P2)!==line(P)&&row(P2,Q).owes===-2,'the book travels in the file');
  give(P,Q,3);hand(P,Q);give(P2,Q2,4);hand(P2,Q2);assert.deepEqual([row(Q,P).owes,row(Q2,P).owes],[5,6]);
  const share=(a,b)=>b('(rows,pot,pt)=>adoptRows(JSON.parse(rows))')(a('JSON.stringify(rowsKept().map(r=>shareRow(r.a)))'));share(Q,Q2);share(Q2,Q);
  assert.deepEqual([row(Q,P).owes,row(Q2,P).owes],[9,9],'nothing is lost: 2 + 3 + 4');assert.equal(Q('bookMark()')===Q2('bookMark()'),true,'both devices hold the same book');
  // The same on purpose with one line on both devices, as a copied browser profile would have it.
  const R=await net.open(file),V=await net.open(file);trust(V,R,10);const V2=await copy(V),R2=await copy(R,true);
  give(R,V,5);hand(R,V);give(R2,V2,3);hand(R2,V2);share(V,V2);share(V2,V);assert.equal(row(V,R).owes,5,'the greatest number of one line counts, the 3 are lost');
  assert(V(`splitLine(rowOf('${addr(R)}').o)`)||row(V,R).o===1);
  // Twenty more times from both: never more than the limit is counted.
  for(let i=0;i<6;i++){give(R,V,2);hand(R,V);give(R2,V,2);hand(R2,V)}assert(row(V,R).ok<=10);
  for(const g of [P,Q,P2,Q2,R,R2,V,V2])net.close(g)}
 // New keys: what was promised stays, the lost device can promise nothing new.
 {const P=await net.open(file),Q=await net.open(file);trust(Q,P,10);give(P,Q,2);both(P,Q);const thief=await clone(P);
  P("panel('carry');$('newKeys').onclick();$('newKeys').onclick()");await net.until(5000,()=>P('ownKeys().k.v>0'),'new keys');
  both(P,Q);assert.equal(row(Q,P).owes,2,'the debt outlives the keys');assert.equal(P(`rowOf('${addr(Q)}').m[0].ver`),P('ownKeys().k.v'),'and is signed again');
  // The other side of the game proves keys against the planets it knows, see parley.cljs.
  Q(`filePlanet('${addr(P)}','P',${P('ownKeys().k.v')})`);give(thief,Q,5);const papers=[...thief('papers()')];
  assert(!Q(`(a,pk,l)=>proven(a,Uint8Array.from(pk),Uint8Array.from(l))`)(addr(P),[...thief('dayKey().pk')],papers),'old keys prove nothing');
  assert(Q(`(a,pk,l)=>proven(a,Uint8Array.from(pk),Uint8Array.from(l))`)(addr(P),[...P('dayKey().pk')],[...P('papers()')]));
  // Q brings a sheet that the thief signed: it does not count for the owner.
  hand(Q,P,sheets(thief,addr(Q)));assert.equal(row(P,Q).owes,-2);for(const g of [P,Q,thief])net.close(g)}
 console.log('PASS two devices apart, copied devices, and new keys');

 // ---------- what others say ----------
 {const V=await net.open(file),F=await net.open(file),X=await net.open(file);const word=(q,x)=>[...q(`writeReference(rowOf('${addr(x)}'))`)],hear=(v,x,w)=>!!v('(a,b)=>weighWord(a,Uint8Array.from(b))')(addr(x),w);
  const score=(v,x)=>v(`standingOf(rowOf('${addr(x)}'))`).score;
  trust(V,F,10);trust(F,X,10);for(let i=0;i<3;i++){give(X,F,10);both(X,F);settle(F,X,10);both(X,F);days(1)}assert.equal(row(F,X).e,30);
  assert(!hear(V,X,word(F,X)),'a word of somebody who never dealt with me weighs nothing');assert.equal(score(V,X),0);
  give(F,V,8);both(F,V);settle(V,F,8);both(F,V);assert(hear(V,X,word(F,X)));assert.equal(score(V,X),4,'30 units, but F itself gave back 8, and a word is worth half');
  // A changed word, a word about another planet, a word that X signs for itself.
  const w=word(F,X);w[90]^=1;assert(!hear(V,X,w));assert(!hear(V,F,word(F,X)));assert(!hear(V,X,word(X,X)));
  // A circle of friends: forty planets of one person praise each other. All of it goes through the one that dealt with V.
  const ring=[];for(let i=0;i<6;i++)ring.push(await net.open(file));for(const a of ring)for(const b of ring)if(a!==b)a(`(r=>{r.e=1e6;keepRow(r)})(rowOf('${addr(b)}'))`);
  for(const a of ring)for(const b of ring)if(a!==b)hear(V,b,word(a,b));assert(ring.every(g=>score(V,g)===0),'praise among strangers weighs nothing');
  F(`${JSON.stringify(ring.map(addr))}.forEach(a=>{const r=rowOf(a);r.e=1e6;keepRow(r)})`);let got=0;for(const g of ring){assert(hear(V,g,word(F,g)));assert.equal(score(V,g),4);trust(V,g,10);give(g,V,10);hand(g,V);got+=row(V,g).ok}
  assert.equal(got,30,'and with a friend who lies for them, they still get no more than the pot');
  days(200);assert.equal(score(V,X),0,'a word fades');for(const g of [V,F,X,...ring])net.close(g)}
 console.log('PASS words of others weigh what their speakers do, and circles of praise weigh nothing');
 process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
