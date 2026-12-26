// SPDX-License-Identifier: MPL-2.0
// Private messages: over servers that everybody can listen to, over a node, on linked devices.
const net=require('./net.cjs'),assert=require('node:assert/strict');
const file=process.argv[2],only=process.argv[3],url=net.vault.url,{addr,trust,give}=require('./promises.cjs');
const {near,meet,proved}=require('./parley.cjs');
const write=(g,h,text)=>g('(a,t)=>{const r=writeLetter(a,t);postNow(a);return r}')(addr(h),text);
const lines=(g,h)=>JSON.parse(g(`JSON.stringify(lettersOf('${addr(h)}').m.map(l=>[l[2]?'me':'them',l[4],l[3]]))`));
const texts=(g,h)=>lines(g,h).map(l=>l[1]),waits=(g,h)=>g(`waitingFor(lettersOf('${addr(h)}')).length`);
const got=(g,h,text)=>texts(g,h).includes(text),quiet=(g,h,n)=>g(`quietPlanet('${addr(h)}',${n})`);
const post=(g,h)=>g(`posts.has('${addr(h)}')`),far=(...all)=>all.forEach((g,i)=>g(`sector(tile(${i*4-4},-5));resetFlight(0,0);port=0;moved=true`));
const named=async(name,o)=>{const g=await net.open(file,o);g(`home.name=${JSON.stringify(name)};saveHome()`);return g};
const letters='umbra/m1/',wire=(from,f)=>net.wire.slice(from).filter(f);
const parts={
 async talk(){
  const A=await named('Solanum'),B=await named('Borshch',{kind:'laptop'}),C=await named('Chai');await meet(A,B,C);
  assert(wire(0,m=>m.t.startsWith(letters)||m.t.startsWith('umbra/k1/')&&m.body.length>1240&&m.body.length<1300).length===0,'nobody calls without a reason');
  // They fly to other ends of the disc and do not see each other any more.
  far(A,B,C);await net.pass(3000);let mark=net.wire.length;
  assert(write(A,B,'Привіт! Meet me at Dusk 🌒'));await net.until(8000,()=>got(B,A,'Привіт! Meet me at Dusk 🌒')&&!waits(A,B),'the first message');
  assert(B('notice>0&&flash').includes('writes to you for the first time'),'told, without the words');assert(!B('flash').includes('Dusk'));
  assert.equal(B('unread()'),1);assert(write(B,A,'On my way'));await net.until(3000,()=>got(A,B,'On my way')&&!waits(B,A),'the answer');
  assert.deepEqual(lines(A,B),[['me','Привіт! Meet me at Dusk 🌒',1],['them','On my way',0]]);assert.equal(A('unread()'),1);A(`markRead('${addr(B)}')`);assert.equal(A('unread()'),0);
  // Fast talk stays in order and arrives once.
  for(let i=0;i<12;i++){write(i%2?A:B,i%2?B:A,'line '+i);await net.pass(240)}await net.pass(4000);
  assert.deepEqual(texts(A,B),texts(B,A));assert.equal(texts(A,B).length,14);assert(!waits(A,B)&&!waits(B,A));
  // What servers, and C who knows both planets, can see.
  const seen=wire(mark,m=>!m.t.startsWith('umbra/p4/')),all=Buffer.concat(seen.map(m=>m.body)).toString('latin1');
  for(const s of ['Dusk','On my way','line 7','Solanum'])assert(!all.includes(s));for(const g of [A,B])assert(!all.includes(Buffer.from(g(`unspell('${addr(g)}')`)).toString('latin1'))&&!all.includes(addr(g)),'no address in the open');
  const sizes=new Set(wire(mark,m=>m.t.startsWith(letters)).map(m=>m.body.length));assert([...sizes].every(n=>[1054,4126,11630].includes(n)||n>5300&&n<5500),'sizes '+[...sizes]);
  const heard=[];C('f=>{const h=hearPostCall;hearPostCall=(a,b)=>{f(b);return h(a,b)}}')(b=>heard.push(b));C(`openDoor('${addr(B)}',b=>hearPostCall('${addr(B)}',b))`);await net.pass(500);
  A('for(const t of [...posts.values()])t.used=-1e9');await net.pass(400);write(A,B,'again');await net.until(9000,()=>got(B,A,'again')&&!waits(A,B),'a new talk');
  assert(heard.some(b=>b[0]===10)&&heard.some(b=>b[0]===11),'C hears a call');assert.equal(C('letterRows().length'),0);assert.equal(C('posts.size'),0);
  // Everything once more, in the other order: nothing changes.
  const before=[lines(A,B),lines(B,A)];for(const m of seen.reverse())for(const g of [A,B])g('(t,b)=>wires.get(t)?.(Uint8Array.from(b))')(m.t,[...m.body]);await net.pass(6000);
  assert.deepEqual([lines(A,B),lines(B,A)],before,'a replay changes nothing');
  // One talk ends, and its secret is gone.
  await net.pass(100000);assert(!post(A,B)&&!post(B,A),'the talk ends by itself');for(const g of [A,B,C])net.close(g);
  console.log('PASS from one end of the disc to the other, once, in order, and a replay changes nothing')},
 async forged(){
  const A=await named('Aster'),B=await named('Basil'),M=await named('Mallow'),N=await named('Nobody');await meet(A,B,M);far(A,B,M,N);await net.pass(2000);
  // M knows both planets. It calls B and says it is A.
  const real=addr(M);M(`globalThis.trueKeys=ownKeys;ownKeys=()=>({...trueKeys(),address:'${addr(A)}'})`);write(M,B,'I am Aster');await net.pass(12000);
  assert.equal(B('letterRows().length'),0);assert(!B(`posts.has('${addr(A)}')`));M('ownKeys=trueKeys');assert.equal(addr(M),real);
  // M answers calls for B in place of B.
  M(`openDoor('${addr(B)}',b=>{if(b[0]!==10)return;wingEnclose(b.slice(1,1217)).then(e=>seal('${addr(B)}',joined([11],sha3(b.slice(1,1217)).slice(0,16),e.box,sign(dayKey(),new Uint8Array(132)),dayKey().pk,papers())))})`);
  net.lose=m=>m.from===B.me.name&&m.t.startsWith('umbra/k1/');write(A,B,'only for Basil');await net.pass(15000);assert.equal(waits(A,B),1);assert(!A(`posts.has('${addr(B)}')`),'an answer needs the key of the house');net.lose=()=>false;
  await net.until(200000,()=>got(B,A,'only for Basil'),'the real one');
  // Old keys of B, after it got new ones: M could have found the old ones.
  // A stranger, and one that B forgot.
  N(`filePlanet('${addr(B)}','Basil',0);markShown()`);write(N,B,'buy light');await net.until(20000,()=>N(`strangers.has('${addr(B)}')`),'told that B does not know it');assert.equal(B(`lettersOf('${addr(N)}').m.length`),0);
  B(`wipeLetters('${addr(A)}');forgetPlanet('${addr(A)}')`);await net.pass(1000);write(A,B,'hello?');await net.until(30000,()=>A(`strangers.has('${addr(B)}')`),'forgotten');assert.equal(waits(A,B),1);assert.equal(texts(B,A).length,0);
  for(const g of [A,B,M,N])net.close(g);console.log('PASS a false name, a false answer, strangers and forgotten planets')},
 async rules(){
  const A=await named('Aloe'),B=await named('Broom');await meet(A,B);far(A,B);await net.pass(2000);
  // Whom you never wrote to gets three messages through.
  for(let i=0;i<6;i++)write(A,B,'ad '+i);await net.pass(9000);assert.deepEqual(texts(B,A),['ad 0','ad 1','ad 2']);assert.equal(waits(A,B),3);
  let n=net.wire.length;await net.pass(60000);n=wire(n,m=>m.t.startsWith(letters)&&m.url.includes('emqx')).length;assert(n<50,'no storm of repeats: '+n);
  B(`letWrite('${addr(A)}')`);await net.until(200000,()=>texts(B,A).length===6&&!waits(A,B),'let in');
  // Muted: it comes, without a sound. Blocked: nothing does, and nobody is told.
  quiet(B,A,1);B('notice=0');write(A,B,'psst');await net.until(9000,()=>got(B,A,'psst')&&!waits(A,B),'muted');assert.equal(B('unread()'),0);assert.equal(B('notice'),0);
  quiet(B,A,2);await net.pass(1500);write(A,B,'let me in');await net.pass(40000);assert(!got(B,A,'let me in'));assert.equal(waits(A,B),1);assert(!A(`strangers.has('${addr(B)}')`));assert(!write(B,A,'x'),'nor does the one who blocks write');
  quiet(B,A,0);await net.until(200000,()=>got(B,A,'let me in')&&!waits(A,B),'unblocked');
  // Blocking shuts the ears for bubbles too.
  near(A,0);near(B,200);await net.until(40000,()=>proved(B,A),'near again');quiet(B,A,2);await net.pass(600);assert(B(`mutes.has(${A('pilotID')})`));quiet(B,A,0);await net.pass(600);assert(!B(`mutes.has(${A('pilotID')})`));far(A,B);
  // Nobody may write at all.
  B('allowLetters(false)');await net.pass(95000);write(A,B,'closed?');await net.pass(20000);assert.equal(waits(A,B),1);assert(!got(B,A,'closed?'));B('allowLetters(true)');await net.until(200000,()=>got(B,A,'closed?')&&!waits(A,B),'open again');
  // Deleting takes back what waits, and an old copy does not bring it back.
  net.close(B);await net.pass(14000);write(A,B,'secret');A(`wipeLetters('${addr(B)}')`);assert.equal(texts(A,B).length,0);assert.equal(waits(A,B),0);
  // Long, empty, many, and characters that hide things.
  assert(write(A,B,'я'.repeat(900)));assert.equal([...texts(A,B)[0]].length,400);assert(!write(A,B,' \u200b '));for(let i=0;i<60;i++)write(A,B,'ї'.repeat(390)+i);assert.equal(waits(A,B),40);
  const B2=await net.open(file,{disk:B.disk});await net.until(60000,()=>!waits(A,B2),'forty long ones');assert.equal(texts(B2,A).filter(t=>t.startsWith('ї')).length,39);assert(!got(B2,A,'secret'));
  // No room: it is not taken, so it is not confirmed.
  const set=B2.disk.setItem;B2.disk.setItem=(k,v)=>{if(k.endsWith('letters'))throw Error('full');set(k,v)};write(A,B2,'no room');await net.pass(20000);assert.equal(waits(A,B2),1);assert(!got(B2,A,'no room'));B2.disk.setItem=set;await net.until(200000,()=>got(B2,A,'no room'),'room again');
  for(const g of [A,B2])net.close(g);console.log('PASS first contact, mute, block, a closed box, deleting, limits and a full browser')},
 async noise(){
  const A=await named('Ash'),B=await named('Beech');await meet(A,B);far(A,B);let k=0;net.lose=m=>(m.t.startsWith(letters)||m.t.startsWith('umbra/k1/'))&&++k%5<2;
  for(let i=0;i<10;i++){write(A,B,'a'+i);write(B,A,'b'+i);await net.pass(1500)}await net.until(400000,()=>!waits(A,B)&&!waits(B,A),'through the noise');net.lose=()=>false;assert.deepEqual([...texts(A,B)].sort(),[...texts(B,A)].sort());assert.equal(texts(A,B).length,20);
  // One closes the game. The message waits, also over a restart, and goes as soon as the other is back.
  net.close(B);await net.pass(14000);write(A,B,'sleep well');net.close(A);const A2=await net.open(file,{disk:A.disk});far(A2);await net.pass(300000);assert.equal(waits(A2,B),1);
  const n=net.wire.length;await net.pass(600000);const bytes=wire(n,m=>m.t.startsWith('umbra/k1/')&&m.url.includes('emqx')).reduce((s,m)=>s+m.body.length,0);assert(bytes<12000,'waiting is cheap: '+bytes+' bytes in ten minutes');
  const B2=await net.open(file,{disk:B.disk});far(B2);await net.until(12000,()=>got(B2,A2,'sleep well')&&!waits(A2,B2),'seconds after B is back');
  for(const g of [A2,B2])net.close(g);console.log('PASS a bad network, a restart, and a friend who comes back later')},
 async node(){
  const A=await named('Anise',{node:url}),B=await named('Bay',{node:url});await meet(A,B);far(A,B);write(A,B,'hi');await net.until(9000,()=>got(B,A,'hi'),'hi');write(B,A,'hey');await net.until(9000,()=>got(A,B,'hey'),'hey');await net.pass(5000);
  // They are never in the game together again.
  net.close(B);await net.pass(14000);let mark=net.wire.length;write(A,B,'first');write(A,B,'second');await net.until(20000,()=>A(`leftAtNode('${addr(B)}')`),'at the node');write(A,B,'third');await net.until(20000,()=>A(`leftAtNode('${addr(B)}')`),'the third too');
  const recorded=wire(mark,m=>m.url===url),early=net.disk(Object.fromEntries(B.disk.m));net.close(A);
  const B2=await net.open(file,{disk:B.disk});far(B2);await net.until(60000,()=>got(B2,A,'third'),'read while A is away');assert.deepEqual(texts(B2,A),['hi','hey','first','second','third']);write(B2,A,'got all three');await net.until(30000,()=>B2(`leftAtNode('${addr(A)}')`),'the answer');await net.pass(5000);net.close(B2);
  const A2=await net.open(file,{disk:A.disk});far(A2);await net.until(60000,()=>got(A2,B2,'got all three')&&!waits(A2,B2),'and back');await net.pass(40000);net.close(A2);
  const B3=await net.open(file,{disk:B2.disk});far(B3);await net.until(60000,()=>!waits(B3,A2),'B hears that it came');
  // The node put an old copy back: nothing changes, and nothing deleted comes back.
  B3(`wipeLetters('${addr(A2)}')`);for(const m of recorded)if(net.vault.boxes.has(m.t))net.vault.boxes.get(m.t).data=[...m.body.subarray(32)];await net.pass(70000);assert.equal(texts(B3,A2).length,0,'an old copy is dead');
  // Whoever recorded the copies and gets B's device now cannot open them.
  const keys=JSON.parse(B3(`JSON.stringify(lettersOf('${addr(A2)}').e.map(e=>[e.b,e.r,e.o]))`));
  const opens=async(g,m,[b,r])=>g(`async(t,body,b,n,key,who)=>{const code='letters/'+b+'/'+who.slice(0,10)+'@'+node,h=s=>crypto.subtle.digest('SHA-256',encodeText('umbra/b1/'+WORLD+'/'+s+'/'+code));
   const k=await crypto.subtle.importKey('raw',await h('key'),'AES-GCM',false,['decrypt']);let c;try{c=new Uint8Array(await crypto.subtle.decrypt({name:'AES-GCM',iv:body.slice(2,14),additionalData:encodeText(t)},k,body.slice(14)))}catch{return'not its box'}
   const at=fourAt(c,1);let key2=fromBase64(key);if(at<n)return'key gone';key2=stepOn(key2,at-n);const mk=await crypto.subtle.importKey('raw',letterKey(key2,at),'AES-GCM',false,['decrypt']);
   const d=new Uint8Array(await crypto.subtle.decrypt({name:'AES-GCM',iv:c.slice(5,17),additionalData:encodeText(code.slice(0,code.indexOf('@'))+'/'+at)},mk,c.slice(17)));return new TextDecoder().decode(d)}`)(m.t,B3('a=>Uint8Array.from(a)')([...m.body.subarray(32)]),b,r[0],r[1],addr(A2));
  const results=[];for(const m of recorded.filter(m=>m.body.length>11000))for(const k of keys)results.push(await opens(B3,m,k));assert(results.includes('key gone')&&results.every(r=>['key gone','not its box'].includes(r)),results.join());
  // With the device as it was before the letters were read it works, so the test above says something.
  const had=JSON.parse(early.getItem('umbra/p3/rings/letters')),old=Object.values(had)[0].rows[0].e.map(e=>[e.b,e.r]),then=[];for(const m of recorded.filter(m=>m.body.length>11000))for(const k of old)then.push(await opens(B3,m,k));assert(then.some(t=>t.includes('second')));
  assert(new Set(recorded.map(m=>m.body.length)).size<=2,'one size, or empty');const all=Buffer.concat(recorded.map(m=>m.body)).toString('latin1');assert(!all.includes('second'));
  net.close(B3);console.log('PASS letters through a node while the other one is away, old copies, and a thief who comes later')},
 async keys(){
  const A=await named('Alder',{node:url}),B=await named('Birch',{node:url});await meet(A,B);far(A,B);write(A,B,'hi');await net.until(9000,()=>got(B,A,'hi'),'hi');write(B,A,'hey');await net.until(9000,()=>got(A,B,'hey'),'hey');await net.pass(8000);
  // A's phone is lost. A gives new keys, B is there and hears of it. The finder flies with the copy.
  const lost=net.disk(Object.fromEntries(A.disk.m));A('changeKeys()');await net.pass(3000);write(A,B,'I lost my phone');await net.until(30000,()=>got(B,A,'I lost my phone'),'new keys, new talk');net.close(A);await net.pass(14000);
  const T=await net.open(file,{disk:lost});far(T);write(T,B,'send light');await net.pass(60000);assert(!got(B,A,'send light'),'old keys say nothing');write(B,A,'which phone?');await net.pass(30000);assert(!got(T,B,'which phone?'),'and hear nothing');net.close(T);
  const A2=await net.open(file,{disk:A.disk});far(A2);await net.until(60000,()=>got(A2,B,'which phone?'),'the owner does');
  // Two planets of one person write to one friend: nothing they send is alike.
  let mark=net.wire.length;A2(`cargo=0;makePlanet('Second')`);await net.pass(70000);near(A2,0);near(B,200);A2('showPlanet()');await net.until(40000,()=>proved(B,A2),'the second planet');B('showPlanet()');await net.until(40000,()=>proved(A2,B),'knows B');write(A2,B,'hello from the other one');await net.until(20000,()=>got(B,A2,'hello from the other one'),'written');
  assert.equal(B('letterRows().length'),2);assert.equal(A2('letterRows().length'),1);assert.equal(texts(A2,B).length,1,'each planet has its own drawer');
  for(const g of [A2,B])net.close(g);console.log('PASS new keys shut out a lost phone, and two planets of one person have nothing in common')},
 async linked(){
  const P=await named('Pine',{node:url}),L=await net.open(file,{kind:'laptop',node:url}),Q=await named('Quince',{node:url});await meet(P,Q);far(P,Q);write(P,Q,'one');await net.until(9000,()=>got(Q,P,'one'),'one');write(Q,P,'two');await net.until(9000,()=>got(P,Q,'two'),'two');
  P('startPair()');await net.until(5000,()=>P('!!pair'),'a code');L(`join(readCode(${JSON.stringify(P('pageLink(pair.code)'))}))`);await net.until(12000,()=>L('!!link&&!link.fresh'),'linked');
  await net.until(40000,()=>texts(L,Q).length===2&&L('allLettersMark()')===P('allLettersMark()'),'the laptop holds the same');
  await net.pass(3000);P('takeTurn()');await net.until(20000,()=>!P('resting()')&&L('resting()'),'the phone flies');await net.pass(2000);let n=net.wire.length;write(P,Q,'three');await net.until(12000,()=>got(L,Q,'three')&&L('allLettersMark()')===P('allLettersMark()'),'at once');await net.pass(15000);n=wire(n,m=>m.t.startsWith('umbra/s1/')&&m.url.includes('emqx')).length;assert(n<40,n+' packets for one message');
  // The laptop flies, reads and deletes. Quince writes while only the phone is open, and it rests.
  L('takeTurn()');await net.until(20000,()=>P('resting()')&&!L('resting()'),'the laptop flies');await net.pass(2000);far(L);write(Q,P,'four');await net.until(30000,()=>got(L,Q,'four')&&got(P,Q,'four'),'both have it');L(`markRead('${addr(Q)}')`);await net.until(12000,()=>!P('unread()'),'read on one is read on the other');
  assert(new Set(net.wire.filter(m=>m.t.startsWith('umbra/s1/')).map(m=>m.body.length)).size<=2,'two sizes only');
  // The phone is closed. The laptop goes on, closes, and the phone catches up from the node.
  net.close(P);write(L,Q,'five');await net.until(30000,()=>got(Q,P,'five'),'five');await net.pass(100000);net.close(L);const P2=await net.open(file,{disk:P.disk,node:url});await net.until(60000,()=>got(P2,Q,'five'),'from the node');
  // The epochs came along too: Quince leaves something while everybody else sleeps.
  net.close(P2);await net.pass(14000);write(Q,P,'six');await net.until(30000,()=>Q(`leftAtNode('${addr(P)}')`),'left');net.close(Q);const L2=await net.open(file,{disk:L.disk,kind:'laptop',node:url});far(L2);await net.until(90000,()=>got(L2,Q,'six'),'read on the laptop');
  // The file with the planet has no word of it, but it knows who is blocked.
  quiet(L2,Q,2);const f=L2('packAll()');assert(!/five|"six"/.test(f)&&f.includes('"quiet"'));assert(!L2('packHome()').includes(`"q":2`));const X=await net.open(file);X('t=>{offer=unpack(t);moveIn()}')(f);assert.equal(X('home.name'),'Pine');assert.equal(texts(X,Q).length,0);assert.equal(X(`lettersOf('${addr(Q)}').q`),2);
  for(const g of [L2,X])net.close(g);console.log('PASS linked devices share the letters, also through a node, and the file has none')},
 // What a careful reader broke in the first draft. Each of these went wrong once.
 async broken(){
  const A=await named('Acorn',{node:url}),B=await named('Berry',{node:url}),C=await named('Clove',{node:url});await meet(A,B,C);far(A,B,C);write(A,B,'hi');await net.until(9000,()=>got(B,A,'hi'),'hi');write(B,A,'hey');write(C,B,'c');write(B,C,'b');await net.pass(9000);
  // The finder of a lost phone sits in an open talk while its owner gives new keys.
  const disk=net.disk(Object.fromEntries(A.disk.m));net.close(A);await net.pass(1000);const T=await net.open(file,{disk:net.disk(Object.fromEntries(disk.m))});far(T);write(T,B,'I am still Acorn');await net.until(30000,()=>got(B,T,'I am still Acorn'),'the finder talks');
  const A2=await net.open(file,{disk});far(A2);await net.pass(3000);write(T,B,'t');await net.pass(1000);A2('changeKeys()');await net.until(9000,()=>B(`planets.get('${addr(A2)}').v`)>0,'B hears of it');write(T,B,'send light');write(B,A2,'who is this?');await net.pass(20000);assert(!got(B,A2,'send light')&&!got(T,B,'who is this?'));await net.until(200000,()=>got(A2,B,'who is this?'),'the owner hears it');net.close(T);
  // Somebody puts a lock on a box of B. Letters of others still come and go.
  net.close(A2);net.close(C);await net.pass(14000);write(C,B,'x');const name=JSON.parse(B(`JSON.stringify(lettersOf('${addr(C)}').e.map(e=>'letters/'+e.b+'/'+ownKeys().address.slice(0,10)))`));
  for(const n of name){B(`openDoor('${n}@'+node,()=>0,'umbra/b1/').then(l=>globalThis.boxName=l.name)`);await net.pass(300);const t=B('boxName');B(`closeLane('${n}@'+node)`);net.vault.boxes.set(t,{lock:Buffer.alloc(16,1),data:[8,1,...Buffer.alloc(60)]})}
  write(B,C,'never arrives there');write(B,A2,'this does');const no=net.vault.refused;await net.until(60000,()=>B(`leftAtNode('${addr(A2)}')`),'the other box');await net.pass(300000);assert(net.vault.refused-no<20,'tries '+(net.vault.refused-no));
  // The node loses everything, or another one is chosen: letters are left again.
  net.vault.boxes.clear();await net.until(700000,()=>net.vault.boxes.size>0,'left again');B(`chooseNode('wss://other.example/umbra',Date.now())`);assert(!B(`leftAtNode('${addr(A2)}')`));net.close(B);
  console.log('PASS a finder in an open talk, a box that somebody locked, and a node that forgets')},
 async crowd(){
  const A=await named('Agave',{node:url}),B=await named('Bean',{node:url});await meet(A,B);far(A,B);write(A,B,'1');await net.until(9000,()=>got(B,A,'1')&&!waits(A,B),'one');await net.pass(100000);
  // Whoever knows a planet calls at its door again and again without a name, and answers calls with nonsense.
  const M=await named('Moss');M(`filePlanet('${addr(B)}','Bean',0);filePlanet('${addr(A)}','Agave',0)`);let checks=0;B('f=>{const v=proven;proven=(...a)=>{f();return v(...a)}}')(()=>checks++);A('f=>{const v=proven;proven=(...a)=>{f();return v(...a)}}')(()=>checks++);
  M(`globalThis.found=[];const at=b=>{if(b[0]===10&&!globalThis.mineOnly?.has(b[1]+','+b[2]))for(let i=0;i<30;i++)seal('${addr(B)}',joined([11],sha3(b.slice(1,1217)).slice(0,16),new Uint8Array(1120),randomBytes(3309),dayKey().pk,papers()))};openDoor('${addr(B)}',at)`);await net.pass(500);
  M(`globalThis.mineOnly=new Set;setInterval(()=>wingPair().then(p=>{mineOnly.add(p.pk[0]+','+p.pk[1]);seal('${addr(B)}',joined([10],p.pk,randomBytes(16)))}),1)`);await net.pass(30000);assert(B('letterRows().length')===1);checks=0;write(A,B,'through the crowd');await net.until(30000,()=>got(B,A,'through the crowd'),'a friend gets in');assert(checks<150,checks+' signatures looked at');net.close(M);await net.pass(20000);
  // Three messages and no answer: the rest comes through the node too, once B says yes.
  await net.until(200000,()=>!waits(A,B),'delivered');write(A,B,'3');await net.until(200000,()=>!waits(A,B),'three');net.close(B);await net.pass(100000);for(const t of ['4','5'])write(A,B,t);await net.pass(30000);assert(A(`leftAtNode('${addr(B)}')`));net.close(A);
  const B2=await net.open(file,{disk:B.disk});far(B2);await net.pass(90000);assert.equal(texts(B2,A).length,3);B2(`letWrite('${addr(A)}')`);await net.until(90000,()=>texts(B2,A).length===5,'let in from the node');
  // A clock that is hours behind, and a conversation that is full.
  B2(`changeLetters('${addr(A)}',r=>{r.m=Array.from({length:100},(_,i)=>['old'+String(i).padStart(7,'0'),Date.now()-1000+i,1,1,'x']);return r})`);const n=B2(`takeLetters('${addr(A)}',[['slowclock0',5,'late']],[],[],null)`);assert(n.new===1&&n.here.length===1&&got(B2,A,'late'));net.close(B2);
  console.log('PASS a crowd at the door, letters that had to wait for a yes, and a slow clock')},
 async joined(){
  // Two devices have to come to the same, whatever they heard and in which order.
  const g=await net.open(file,{online:false}),r=g(`(seed=>{let s=seed,same=true;const n=k=>{s^=s<<13;s^=s>>>17;s^=s<<5;return(s>>>0)%k},pick=a=>a[n(a.length)],id=k=>'abcdefghi'+marks[k],key=k=>base64(new Uint8Array(32).fill(k)),place=spell(new Uint8Array(32).fill(7));
   const row=()=>({a:place,m:Array.from({length:n(5)},()=>{const i=n(6);return[id(i),same?i+1:1+n(9),n(2),n(2),pick(['one','two'])]}),g:Array.from({length:n(4)},()=>[id(n(6)),n(5)]),q:n(3),qt:n(3),z:n(3),k:n(2),p:[id(n(3))],pt:n(3),
    e:Array.from({length:n(4)},()=>{const i=n(3);return{i:id(i),t:i,v:0,w:0,b:place,u:'',o:[n(3),key(n(2))],c:n(3),s:pick(['','[1]']),r:[n(3),key(n(2))],x:n(3),y:n(2)?[id(1)]:[]}})});
   const clean=x=>joinLetters(x,x),j=joinLetters,k=letterMark;let bad=[];
   for(let i=0;i<3000;i++){const[a,b,c]=[clean(row()),clean(row()),clean(row())],ab=j(a,b);if(k(ab)!==k(j(b,a)))bad.push('order '+i);if(k(j(ab,b))!==k(ab)||k(j(ab,a))!==k(ab))bad.push('twice '+i);if(same&&k(j(ab,c))!==k(j(a,j(b,c))))bad.push('grouping '+i);same=i%2===0}return JSON.stringify([bad.length,bad.slice(0,5)])})`)(20261225);
  assert.equal(r,'[0,[]]');net.close(g);
  const P=await named('Plum'),L=await net.open(file,{kind:'laptop'}),Q=await named('Quinoa');await meet(P,Q);P('startPair()');await net.until(5000,()=>P('!!pair'),'a code');L(`join(readCode(${JSON.stringify(P('pageLink(pair.code)'))}))`);await net.until(12000,()=>L('!!link&&!link.fresh'),'linked');await net.pass(3000);P('takeTurn()');await net.until(20000,()=>!P('resting()')&&L('resting()'),'the phone flies');await net.pass(3000);
  P(`changeLetters('${addr(Q)}',r=>{r.k=1;r.m=Array.from({length:100},(_,i)=>['long'+String(i).padStart(6,'0'),Date.now()-1000+i,1,1,'🌒'.repeat(400)]);return r})`);await net.until(200000,()=>texts(L,Q).length===100&&L('allLettersMark()')===P('allLettersMark()'),'a long conversation on the laptop');
  const n=net.wire.length;await net.pass(60000);assert(wire(n,m=>m.t.startsWith('umbra/s1/')).length<20,'and then silence');for(const x of [P,L,Q])net.close(x);
  console.log('PASS copies of a conversation join in any order, long ones too')}
};
module.exports={write,lines,texts,waits,got,far};
if(require.main===module)(async()=>{for(const[name,f]of Object.entries(parts))if(!only||only===name)await f();process.exit()})().catch(e=>{console.error(e);process.exit(1)});
