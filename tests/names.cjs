// SPDX-License-Identifier: MPL-2.0
// The name of a player goes to friends who were added by hand, and to nobody else.
const net=require('./net.cjs'),assert=require('node:assert/strict');
// Another edition may take the place of one side: OTHER is the test build of an older game.
const file=process.argv[2],only=process.argv[3],other=process.env.OTHER||file,url=net.vault.url,{addr}=require('./promises.cjs');
const {near,meet,proved}=require('./parley.cjs'),{write,texts,waits,far}=require('./letters.cjs');
const named=async(planet,o={})=>{const g=await net.open(o.file||file,o);g(`home.name=${JSON.stringify(planet)};saveHome()`);return g};
const add=(g,h,on=true)=>g(`(()=>{const r=befriend('${addr(h)}',${on});postNow('${addr(h)}');return r})()`),call=(g,name)=>g(`callMyself(${JSON.stringify(name)})`);
const title=(g,h)=>g(`titleFor(planets.get('${addr(h)}')||{a:'${addr(h)}',n:'?'})`),label=(g,h)=>g(`(()=>{const p=[...pilots.values()].find(p=>p.planet&&p.card==='${addr(h)}');return p?called(p):''})()`);
const owed=(g,h)=>JSON.parse(g(`JSON.stringify(owedTo('${addr(h)}')||null)`)),wire=(from,f=()=>1)=>net.wire.slice(from).filter(f);
const link=async(P,L)=>{P('startPair()');await net.until(5000,()=>P('!!pair'),'a code');L(`join(readCode(${JSON.stringify(P('pageLink(pair.code)'))}))`);await net.until(12000,()=>L('!!link&&!link.fresh'),'linked');await net.pass(3000);P('takeTurn()');await net.until(20000,()=>!P('resting()')&&L('resting()'),'the phone flies')};
const parts={
 async friends(){
  const A=await named('Solanum'),B=await named('Borshch',{kind:'laptop'}),C=await named('Chai');await meet(A,B,C);await net.pass(3000);
  const quiet=net.wire.length;assert(call(A,'  Василь ⌂ П '));assert.equal(A('myName()'),'Василь П');await net.pass(9000);
  assert(!wire(quiet,m=>m.t.startsWith('umbra/m1/')).length&&!owed(A,B),'a name alone goes to nobody');
  // B is added, C is not. All three know each other's planets.
  let mark=net.wire.length;add(A,B);await net.until(9000,()=>title(B,A)==='Василь П ⌂ Solanum','the friend sees it');await net.until(9000,()=>!owed(A,B),'A knows that it is there');
  await net.pass(20000);assert.equal(label(B,A).replace(' · new',''),'Василь П ⌂ Solanum','under the spirit');assert.equal(label(C,A).replace(' · new',''),'⌂ Solanum');assert.equal(title(C,A),'Solanum');assert.equal(title(A,B),'Borshch','it is one way');
  assert(!C('localStorage.getItem("umbra/p3/rings/names")')?.includes('Василь'));
  // What passes through the servers, and what C can open: it knows both planets and listens at their doors.
  const all=Buffer.concat(wire(mark).map(m=>m.body));for(const s of ['Василь П','Василь'])for(const e of ['utf8','utf16le'])assert(!all.includes(Buffer.from(s,e)));assert(!all.toString('latin1').includes(encodeURIComponent('Василь')));
  assert(wire(mark,m=>m.t==='umbra/p4/rings/sky').every(m=>[6,9,10,11].includes(m.body[0])),'the open sky has the same packets as before');
  const sizes=new Set(wire(mark,m=>m.t.startsWith('umbra/m1/')).map(m=>m.body.length));assert([...sizes].every(n=>n===1054||n>5300&&n<5500),'sizes '+[...sizes]);
  // Then silence: nobody calls again and again.
  await net.pass(100000);mark=net.wire.length;await net.pass(60000);assert(!wire(mark,m=>m.t.startsWith('umbra/m1/')).length&&!A('posts.size'));
  // A new name reaches the same one friend, wherever both are, and a new launch with a new callsign keeps it.
  far(A,B,C);await net.pass(2000);call(A,'Vasyl');A('friendsHere().forEach(postNow)');await net.until(12000,()=>title(B,A)==='Vasyl ⌂ Solanum'&&!owed(A,B),'renamed');assert.equal(title(C,A),'Solanum');
  net.close(A);await net.pass(14000);mark=net.wire.length;const A2=await net.open(file,{disk:A.disk});near(A2,0);near(B,200);near(C,400);await net.until(30000,()=>proved(B,A2)&&proved(C,A2),'back');assert.equal(label(B,A2),'Vasyl ⌂ Solanum');assert.equal(label(C,A2),'⌂ Solanum');
  await net.pass(9000);assert(!wire(mark,m=>m.t.startsWith('umbra/m1/')).length,'nothing to tell again');
  // B was away while the name changed.
  net.close(B);await net.pass(14000);call(A2,'Vasylko');await net.pass(9000);const B2=await net.open(file,{disk:B.disk,kind:'laptop'});far(B2);await net.until(60000,()=>title(B2,A2)==='Vasylko ⌂ Solanum','heard later');
  // No friend any more: the name goes, and later ones do not come.
  add(A2,B2,false);await net.until(12000,()=>title(B2,A2)==='Solanum'&&!owed(A2,B2),'taken back');assert(!B2.disk.getItem('umbra/p3/rings/names').includes('Vasyl'));call(A2,'Secret');await net.pass(9000);assert(!owed(A2,B2)&&title(B2,A2)==='Solanum');
  add(A2,B2);await net.until(12000,()=>title(B2,A2)==='Secret ⌂ Solanum','added again');call(A2,'');await net.pass(500);A2('friendsHere().forEach(postNow)');await net.until(12000,()=>title(B2,A2)==='Solanum','no name');
  for(const g of [A2,B2,C])net.close(g);console.log('PASS a name reaches the friend who was added, not the one who only knows the planet, and can be taken back')},
 async liars(){
  const A=await named('Aster'),B=await named('Basil'),M=await named('Mallow');await meet(A,B,M);far(A,B,M);await net.pass(2000);call(A,'Vasyl');add(A,B);await net.until(12000,()=>title(B,A)==='Vasyl ⌂ Aster','heard');await net.pass(100000);
  // M knows both planets. It calls B and says that it is A, with another name for A.
  M(`globalThis.trueKeys=ownKeys;ownKeys=()=>({...trueKeys(),address:'${addr(A)}'})`);call(M,'Mallory');add(M,B);await net.pass(20000);assert.equal(title(B,A),'Vasyl ⌂ Aster');M('ownKeys=trueKeys');
  // M calls A, whom it added, and hears no name, because A did not add M.
  await net.until(200000,()=>title(B,M)==='Mallory ⌂ Mallow','under its own keys it may');add(M,A);await net.until(60000,()=>title(A,M)==='Mallory ⌂ Mallow','A hears M');await net.pass(5000);assert.equal(title(M,A),'Aster');assert(!M.disk.getItem('umbra/p3/rings/names').includes('Vasyl'));
  // A planet and a name that try to look like somebody else, too long, or no text at all.
  B(`filePlanet('${addr(M)}','⌂ Aster',0)`);assert(!/⌂.*⌂/.test(title(B,M)));
  const hear=(h,i)=>B(`hearWords('${addr(M)}',${h},${JSON.stringify(i)})?.name??null`),name=()=>B(`personOf('${addr(M)}')`);let t=Date.UTC(2027,1,1);
  for(const [said,is] of [['Vasyl ⌂ Aster','Vasyl Aster'],['x'.repeat(5000),'x'.repeat(16)],['a\u202e\u0000b\n\nc','a b c'],['Z'+'\u0301'.repeat(50),name=>name.length<5],[{},''],[null,''],[7,''],['🌒'.repeat(40),'🌒'.repeat(16)]]){assert.equal(hear(0,[said,++t]),'answer');typeof is==='string'?assert.equal(name(),is):assert(is(name()))}
  for(const bad of [[],['x'],['x',-1],['x',NaN],['x',1e99],['x','later'],'text',{},7]){const was=name();hear(0,bad);assert.equal(name(),was,JSON.stringify(bad))}
  assert.equal(hear(0,['older',5]),'answer');assert.notEqual(name(),'older','an older word changes nothing');assert.equal(hear(undefined,['x',t+9]),'old');
  // A crowd of planets that name themselves does not push out a friend.
  B(`(()=>{befriend('${addr(A)}',true);for(let i=0;i<700;i++)hearWords(spell(sha3(four(i))),0,['crowd'+i,${t}+i])})()`);assert(B('friendsHere().length')===1&&title(B,A)==='Vasyl ⌂ Aster');assert(JSON.parse(B.disk.getItem('umbra/p3/rings/names'))[B('home.id')].r.length<=300);
  // Forgotten: the name goes from the device, and mine is owed back to them.
  M(`dropPerson('${addr(A)}');forgetPlanet('${addr(A)}')`);assert.equal(M(`friendsHere().includes('${addr(A)}')`),false);assert(!title(M,A).includes('⌂'));
  // No room in the browser: nothing changes, and nothing is said to have changed.
  A.disk.setItem=()=>{throw Error('full')};assert.equal(call(A,'Other'),false);assert.equal(add(A,M),false);assert(A('myName()')==='Vasyl'&&!A(`friend('${addr(M)}')`));
  for(const g of [A,B,M])net.close(g);console.log('PASS false names, odd ones, a crowd and a full browser')},
 async planets(){
  // Two planets of one person: names and friends do not mix.
  const A=await named('First'),B=await named('Bay');await meet(A,B);call(A,'Vasyl');add(A,B);await net.until(12000,()=>title(B,A)==='Vasyl ⌂ First','heard');const first=addr(A);await net.pass(3000);
  A(`cargo=0;makePlanet('Second')`);assert.equal(A('myName()'),'');assert.equal(A('friendsHere().length'),0);let mark=net.wire.length;await net.pass(70000);near(A,0);near(B,200);A('showPlanet()');await net.until(40000,()=>proved(B,A),'the second planet');B('showPlanet()');await net.until(40000,()=>proved(A,B),'knows B');await net.pass(20000);
  assert.equal(title(B,A),'Second');assert(!wire(mark,m=>m.t.startsWith('umbra/m1/')).length,'nothing is owed from here');call(A,'Cafe');add(A,B);await net.until(12000,()=>title(B,A)==='Cafe ⌂ Second','another name');assert.equal(B(`titleFor(planets.get('${first}'))`),'Vasyl ⌂ First');
  A(`cargo=0;travelTo([...others.keys()][0])`);assert.equal(A('myName()'),'Vasyl');assert(A('friendsHere().length')===1);for(const g of [A,B])net.close(g);console.log('PASS each planet has a name and friends of its own')},
 async older(){
  // One side knows nothing of names. Letters go on, and nobody calls all the time.
  const A=await named('Anise'),B=await named('Bean',{file:other});if(other===file)B('wordsFor=()=>null;hearWords=()=>"old"');await meet(A,B);far(A,B);await net.pass(2000);call(A,'Vasyl');add(A,B);await net.until(12000,()=>A(`behindUs.has('${addr(B)}')`),'an older game');
  assert(owed(A,B));await net.pass(100000);let mark=net.wire.length;await net.pass(120000);assert(!wire(mark,m=>m.t.startsWith('umbra/m1/')||m.t.startsWith('umbra/k1/')&&m.body.length>1240&&m.body.length<1300).length,'it is left alone');
  write(A,B,'hi');await net.until(20000,()=>texts(B,A).includes('hi')&&!waits(A,B),'a letter there');write(B,A,'hey');await net.until(20000,()=>texts(A,B).includes('hey')&&!waits(B,A),'and back');assert(!JSON.stringify([...B.disk.m]).includes('Vasyl'));
  // It gets the new version, and the name comes with the next talk.
  net.close(B);await net.pass(14000);const B2=await net.open(file,{disk:B.disk});far(B2);await net.pass(3000);write(B2,A,'new here');await net.until(200000,()=>title(B2,A)==='Vasyl ⌂ Anise','after the update');assert.deepEqual(texts(B2,A),['hi','hey','new here']);for(const g of [A,B2])net.close(g);
  console.log('PASS a friend with an older game gets letters as before, and the name after an update')},
 async linked(){
  const P=await named('Pine',{node:url}),L=await net.open(file,{kind:'laptop',node:url}),Q=await named('Quince',{node:url});await meet(P,Q);far(P,Q);call(P,'Vasyl');add(P,Q);call(Q,'Olha');add(Q,P);await net.until(20000,()=>title(P,Q)==='Olha ⌂ Quince'&&title(Q,P)==='Vasyl ⌂ Pine','both');
  await link(P,L);const same=()=>L('namesMark()')===P('namesMark()')&&L('myName()')===P('myName()');await net.until(40000,()=>same()&&title(L,Q)==='Olha ⌂ Quince','the laptop knows the same');assert.equal(L('friendsHere().length'),1);
  await net.pass(20000);let mark=net.wire.length;call(P,'Vas');P('friendsHere().forEach(postNow)');await net.until(12000,()=>same()&&title(Q,P)==='Vas ⌂ Pine','at once');await net.pass(20000);assert(wire(mark,m=>m.t.startsWith('umbra/s1/')&&m.url.includes('emqx')).length<16);
  mark=net.wire.length;await net.pass(60000);assert(wire(mark,m=>m.t.startsWith('umbra/s1/')&&m.url.includes('emqx')).length<6,'and then silence');
  // The phone is closed. The laptop changes the name, and the phone hears of it from the node.
  L('takeTurn()');await net.until(20000,()=>P('resting()')&&!L('resting()'),'the laptop flies');await net.pass(2000);net.close(P);far(L);call(L,'Laptop');await net.pass(100000);net.close(L);await net.pass(14000);const P2=await net.open(file,{disk:P.disk,node:url});await net.until(90000,()=>P2('myName()')==='Laptop','from the node');
  // In a file with all planets, and not in the one for somebody else. An older file has none.
  const f=P2('packAll()'),one=P2('packHome()');assert(f.includes('Laptop')&&!one.includes('Laptop')&&!one.includes('Olha'));const X=await net.open(file);X('t=>{offer=unpack(t);moveIn()}')(f);assert.equal(X('myName()'),'Laptop');assert.equal(title(X,Q),'Olha ⌂ Quince');
  const Y=await net.open(file);Y('t=>{offer=unpack(t);moveIn()}')(one);assert(Y('home.name')==='Pine'&&Y('myName()')===''&&!Y('friendsHere().length'));
  const Z=await net.open(file);Z(`cargo=0;makePlanet('Zwei')`);call(Z,'Two');Z(`cargo=0;travelTo([...others.keys()][0])`);call(Z,'One');const z=Z('packAll()'),W=await net.open(file);W('t=>{offer=unpack(t);moveIn()}')(z);assert.equal(W('myName()'),'One');W(`cargo=0;travelTo([...others.keys()].find(i=>others.get(i).p.name==='Zwei'))`);assert.equal(W('myName()'),'Two');
  for(const g of [P2,Q,X,Y,Z,W])net.close(g);console.log('PASS linked devices, a node and the file have the same name and friends')},
 async mixed(){
  // A linked device with another edition: both settle, and neither sends for ever.
  const P=await named('Plum'),L=await net.open(other,{kind:'laptop'}),Q=await named('Quinoa');if(other===file)L('namesMark=()=>undefined;adoptNames=()=>false;sayNames=()=>0');await meet(P,Q);far(P,Q);call(P,'Vasyl');add(P,Q);await net.until(20000,()=>title(Q,P)==='Vasyl ⌂ Plum','heard');await link(P,L);
  await net.pass(30000);let mark=net.wire.length;await net.pass(60000);assert(wire(mark,m=>m.t.startsWith('umbra/s1/')&&m.url.includes('emqx')).length<8,'silence '+wire(mark,m=>m.t.startsWith('umbra/s1/')).length);
  L('takeTurn()');await net.until(20000,()=>P('resting()')&&!L('resting()'),'the older one flies');L('shards+=5;saveHome()');await net.pass(5000);P('takeTurn()');await net.until(20000,()=>!P('resting()')&&L('resting()'),'and back');assert(P('shards')===L('shards')&&P('shards')>=5);assert.equal(P('myName()'),'Vasyl');assert.equal(P('friendsHere().length'),1);
  for(const g of [P,L,Q])net.close(g);console.log('PASS a linked device with an older game keeps up and loses nothing for the newer one')},
 async joined(){
  // Two copies come to the same, whatever they heard and in which order.
  const a=await net.open(file,{online:false}),b=await net.open(file,{online:false,disk:net.disk(Object.fromEntries(a.disk.m))});let s=20261226;const n=k=>{s^=s<<13;s^=s>>>17;s^=s<<5;return(s>>>0)%k},who=[0,1,2].map(i=>a(`spell(sha3(four(${i})))`)),id=a('home.id');
  const book=()=>[['','Vasyl','Vas'][n(3)],n(4),who.filter(()=>n(3)).map(w=>[w,n(2),n(4),['','Ann','Bob'][n(3)],n(4)])],say=(g,v)=>g(`!!adoptNames('${id}',${JSON.stringify(v)})`),show=g=>g(`JSON.stringify(shareNames('${id}'))`),empty=g=>g("books=null;localStorage.setItem('umbra/p3/rings/names','')");
  for(let i=0;i<400;i++){empty(a);empty(b);const v=[book(),book(),book()];for(const k of [0,1,2,1])say(a,v[k]);for(const k of [2,1,0])say(b,v[k]);assert.equal(show(a),show(b),JSON.stringify(v));assert(!say(a,JSON.parse(show(b))||['',0,[]]),'nothing new in it')}assert(show(a).length>40);
  for(const g of [a,b])net.close(g);console.log('PASS copies of names and friends join in any order')}
};
if(require.main===module)(async()=>{for(const[name,f]of Object.entries(parts))if(!only||only===name)await f();process.exit()})().catch(e=>{console.error(e);process.exit(1)});
