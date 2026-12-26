// SPDX-License-Identifier: MPL-2.0
// Linked devices that are never open together catch up through a node.
const net=require('./net.cjs'),assert=require('node:assert/strict');
const [,,file]=process.argv,V=net.vault.url,boxes=net.vault.boxes;
const earn=(g,n)=>g(`cargo=0;enterHome();shards+=${n};home.trips=(home.trips||0)+1;saveLocal('shards',String(shards));saveHome()`);
const stars=(g,n,v)=>g(`holdStars(${n},new Uint8Array(512).fill(${v}));stir(${n});0`);
const pair=async(host,guest)=>{host('startPair()');await net.until(5000,()=>host('!!pair'),'a code');guest(`join(readCode(${JSON.stringify(host('pageLink(pair.code)'))}))`);
 await net.until(12000,()=>guest('!!link&&(!link.fresh||!!offer)'),'linked');guest("offer&&$('take').onclick()");await net.pass(4000)};
const own=g=>JSON.parse(g('JSON.stringify({name:home.name,shards,arm:home.arm,trips:home.trips,relics:[...archive].sort((a,b)=>a-b),stars:[...oldStars.values()].reduce((n,a)=>a.reduce((n,b)=>n+b.toString(2).split("1").length-1,n),0)})'));
const settled=g=>g(`!resting()&&nodeOpen()&&!!boxes.get(link.code)&&!boxes.get(link.code).put&&boxes.size===1`);
const wait=ms=>{net.stamp+=ms;net.clock+=ms};

(async()=>{
 // The phone is told of a node, and the laptop hears of it over the link.
 const phone=await net.open(file),laptop=await net.open(file,{kind:'laptop'});phone('home.name="Solanum"');earn(phone,500);await pair(phone,laptop);
 assert(!net.wire.some(m=>m.url===V));phone(`$('nodeUrl').value='vault.example';$('nodeForm').onsubmit({preventDefault(){}})`);await net.until(6000,()=>laptop('node')===V,'the address of the node');
 for(const [text,url] of [['wss://vault.example/umbra',V],['vault.example',V],['https://vault.example',''],['ws://vault.example',''],['ws://localhost:8766','ws://localhost:8766/umbra'],['wss://a:b@vault.example',''],['vault',''],['javascript:alert(1)',''],['','']])assert.equal(phone('readNode')(text),url,text);
 net.close(laptop);phone('takeTurn()');await net.pass(1000);
 // The phone goes on alone: light, armour, stars, relics, a planet it met, a load on the way.
 earn(phone,750);phone('home.arm=2;remember(77);remember(5);saveRelics()');stars(phone,5,255);stars(phone,200,170);stars(phone,21,1);
 phone(`filePlanet('${'0'.repeat(52)}','Zero',0);keepGuestKey('${'0'.repeat(52)}','${'a'.repeat(26)}');sector(tile(-5,2));resetFlight(300,-200);port=0;moved=true;cargo=37;rare=9;saveHome()`);
 await net.pass(70000);await net.until(60000,()=>settled(phone),'all kept');const was=own(phone);assert(boxes.size>=5);
 const sizes=new Set([...boxes.values()].map(b=>b.data.length));assert.deepEqual([...sizes].sort(),[11630,2430],'two sizes');
 const all=net.wire.filter(m=>m.url===V).map(m=>m.body.toString('latin1')+m.t).join();for(const s of ['Solanum','Zero',phone('link.code'),phone('ownKeys().address')])assert(!all.includes(s));
 net.close(phone);wait(3.6e6);
 const mac=await net.open(file,{disk:laptop.disk,kind:'laptop'});await net.until(12000,()=>mac('shards')===was.shards,'the light');await net.until(30000,()=>own(mac).stars===was.stars&&mac('archive.size')===2&&mac('planets.size')===1,'stars, relics and planets');
 assert.deepEqual(own(mac),was);assert(mac('!resting()&&cargo===37&&rare===9&&stage===tile(-5,2)'),'it goes on where the phone stopped');assert.equal(mac('shelf().length'),0);
 assert.equal(mac(`planets.get('${'0'.repeat(52)}').w`),'a'.repeat(26));assert.match(mac("Object.values(link.peers).map(p=>p.name).join()"),/Android/);assert(mac('Date.now()-Object.values(link.peers)[0].at')>3e6,'the phone was seen an hour ago, not now');
 console.log('PASS the laptop catches up with a phone that is gone: light, load, place, stars, relics, planets');

 // And back, with a few turns. The one who opens has the latest each time.
 let disks={phone:phone.disk,laptop:mac.disk},open=mac,kind='laptop',light=was.shards;
 for(let i=0;i<4;i++){await net.pass(2000);earn(open,10+i);light+=10+i;stars(open,40+i,1<<i);await net.pass(50000);await net.until(40000,()=>settled(open),'kept');net.close(open);wait(6e5);
  kind=kind==='phone'?'laptop':'phone';open=await net.open(file,{disk:disks[kind],kind});await net.until(12000,()=>open('shards')===light,'turn '+i);await net.until(30000,()=>open(`!!oldStars.get(${40+i})`),'stars of turn '+i);assert(open('!resting()&&shelf().length===0'))}
 console.log('PASS four turns there and back');

 // Without the node both fly on. Later one flight goes on, the other planet is on the shelf.
 await net.until(60000,()=>settled(open),'kept');net.vault.down=true;net.close(open);const P=await net.open(file,{disk:disks.phone,kind:'phone'});earn(P,1000);await net.pass(3000);net.close(P);wait(1e6);
 const L=await net.open(file,{disk:disks.laptop,kind:'laptop'});earn(L,2000);await net.pass(3000);net.close(L);net.vault.down=false;wait(1e6);
 const L2=await net.open(file,{disk:disks.laptop,kind:'laptop'});await net.pass(60000);await net.until(60000,()=>settled(L2),'kept');const later=own(L2).shards;net.close(L2);wait(1e6);
 const P2=await net.open(file,{disk:disks.phone,kind:'phone'});await net.until(20000,()=>P2('shards')===later&&P2('shelf().length')===1,'the later flight goes on');assert.equal(P2('unpack(shelf()[0]).planet.shards'),light+1000,'nothing is lost');
 console.log('PASS two flights without the node: one goes on, the other waits on the shelf');

 // Both open: no fight over the turn, and the flight changes hands as before.
 const L3=await net.open(file,{disk:disks.laptop,kind:'laptop'});await net.pass(6000);assert(P2('resting()')&&L3('!resting()'));P2('takeTurn()');await net.pass(20000);assert(L3('resting()')&&P2('!resting()'));earn(P2,5);await net.pass(5000);assert.equal(L3('shards'),P2('shards'));
 // The public servers are gone, the node alone carries the news of planets.
 net.close(L3);
 // The node lost its disk. The copy comes back by itself.
 boxes.clear();P2('chooseNode("",Date.now()+1);0');await net.pass(500);P2(`chooseNode('${V}',Date.now()+2);0`);await net.pass(60000);await net.until(60000,()=>settled(P2)&&boxes.size>=5,'filled again');
 // New keys leave the link and its boxes behind. The next link has its own.
 const names=new Set(boxes.keys());P2('changeKeys()');await net.until(6000,()=>P2('ownKeys().k.v>0&&!link'),'new keys');await net.pass(2000);assert.equal(P2('boxes.size'),0);
 const N=await net.open(file,{kind:'tablet',node:V});await pair(P2,N);net.close(N);P2('takeTurn()');await net.pass(60000);await net.until(60000,()=>settled(P2),'kept');assert([...boxes.keys()].filter(n=>!names.has(n)).length>=5);
 const u=P2('ownKeys().k.u');net.close(P2);const N2=await net.open(file,{disk:N.disk,kind:'tablet'});await net.until(30000,()=>N2('ownKeys().k.u')===u&&!N2('unproven()'),'the proof of the change');
 console.log('PASS both open, an empty node, new keys');
 // Promises go along, however long the book is. What two devices signed apart from each other adds up.
 {const book=g=>JSON.parse(g('JSON.stringify([bookMark(),book.pot,rowsKept().map(r=>[r.a,owes(r)]).sort()])'));let N3=N2;N3('takeTurn();choosePot(100)');await net.pass(500);const all=[];
  for(let i=0;i<9;i++){const F=await net.open(file),a=F('ownKeys().address');all.push(a);N3(`filePlanet('${a}','Friend ${i}',0);chooseTrust('${a}',10)`);const s=[...F(`(to=>{promiseUnits(to,2);settleUnits(to,1);return mySheets(to).map(x=>[...x.b])})`)(N3('ownKeys().address'))].map(b=>[...b]);
   N3(`(a,pk,l)=>{takeSheets(a,0,Uint8Array.from(pk),l.map(b=>readSheet(Uint8Array.from(b))));promiseUnits(a,1)}`)(a,[...F('dayKey().pk')],s);net.close(F)}
  await net.pass(3000);await net.until(90000,()=>settled(N3)&&N3('book.rows.size')===9,'promises kept');await net.pass(50000);await net.until(60000,()=>settled(N3),'kept');const was=book(N3);assert(was[2].every(r=>r[1]===1));
  assert.deepEqual([...new Set([...boxes.values()].map(b=>b.data.length))].sort(),[11630,2430]);net.close(N3);wait(1e6);
  const M=await net.open(file,{disk:disks.phone,kind:'phone'});await net.until(40000,()=>String(book(M))===String(was),'the book of promises');await net.pass(5000);M('takeTurn()');M(`promiseUnits('${all[0]}',1)`);await net.pass(60000);await net.until(60000,()=>settled(M),'kept');net.close(M);wait(1e6);
  N3=await net.open(file,{disk:N3.disk,kind:'tablet'});N3(`promiseUnits('${all[1]}',1)`);await net.until(60000,()=>book(N3)[2].filter(r=>r[1]===0).length===2,'both promises');console.log('PASS promises, '+[...boxes.keys()].length+' boxes')
  N3('takeTurn()');await net.pass(3000);var N4=N3}
 // Your other planets go along too, each with its light, keys, friends, guests and promises.
 {const all=g=>g(`(()=>{const f=i=>{const r=others.get(i),k=keysOf(i),b=shareBook(i);return [i,r?r.p.name:home.name,r?r.p.shards:shards,k.g,k.v,k.w||'',k.l,k.u.length,(r?r.f:rowsNow()).map(x=>x.a[0]+x.n+x.w).sort().join(),b.rows.map(x=>x.a[0]+x.m.length).sort().join()].join('|')};return [home.id,...others.keys()].map(f).sort().join('\\n')})()`);
  const known=(g,c,n)=>g(`filePlanet('${c.repeat(51)}0','${n}',0);keepGuestKey('${c.repeat(51)}0','${c.repeat(26)}')`);
  N4('makePlanet("Second")');await net.pass(500);earn(N4,60);known(N4,'2','Two');N4(`readyGuests();markShown();promiseUnits('${'2'.repeat(51)}0',3)`);await net.pass(500);
  N4('makePlanet("Third")');await net.pass(500);earn(N4,7);known(N4,'3','Three');assert.equal(N4('home.name+others.size'),'Third2');await net.pass(60000);await net.until(90000,()=>settled(N4),'kept');
  const was=all(N4);assert(was.includes('|Second|60|')&&was.includes('2Two22222222222222222222222222')&&was.includes('|21')&&!was.includes('undefined'));net.close(N4);wait(1e6);
  let M=await net.open(file,{disk:disks.phone,kind:'phone'});await net.until(60000,()=>all(M)===was,'all planets');assert(M('home.name')==='Third'&&M('!resting()')&&M('shelf().length')===1);
  assert(M(`!planets.has('${'2'.repeat(51)}0')&&planets.size===1`),'friends of one planet stay with it');
  // From there to another planet, whose door is closed now. The first device follows.
  M(`travelTo([...others.values()].find(r=>r.p.name==='Second').p.id)`);await net.pass(3000);earn(M,5);M("$('welcome').checked=false;$('welcome').onchange()");await net.pass(60000);await net.until(60000,()=>settled(M),'kept');const now=all(M);assert(now.includes('|Second|65|')&&now!==was);net.close(M);wait(1e6);
  N4=await net.open(file,{disk:N4.disk,kind:'tablet'});await net.until(60000,()=>all(N4)===now,'back again');assert(N4('home.name')==='Second'&&N4('!welcoming()'));
  assert.deepEqual([...new Set([...boxes.values()].map(b=>b.data.length))].filter(Boolean).sort(),[11630,2430]);console.log('PASS several planets, '+boxes.size+' boxes')}
 // A long journey with 4.15: stars around every sun. Those take several boxes for one shelf.
 {N4("for(let i=0;i<4;i++)for(let k=2;k<232;k++)holdStars(i*361+k,new Uint8Array(512).fill(1<<(k+i)%8));remember(1100);saveRelics();0");await net.pass(60000);await net.until(200000,()=>settled(N4),'kept');net.close(N4);wait(1e6);
  const M=await net.open(file,{disk:disks.phone,kind:'phone'});await net.until(90000,()=>M('archive.has(1100)&&[0,1,2,3].every(i=>Array.from({length:230},(_,j)=>j+2).every(k=>oldStars.get(i*361+k)?.every(b=>b&1<<(k+i)%8)))'),'all stars');net.close(M);wait(1e6);N4=await net.open(file,{disk:N4.disk,kind:'tablet'});await net.pass(9000);console.log('PASS stars of four suns, '+boxes.size+' boxes')}
 // Turned off, nothing goes there any more.
 N4(`$('nodeUrl').value='';$('nodeForm').onsubmit({preventDefault(){}})`);await net.pass(1000);const n=net.wire.length,asked=net.vault.asked.length;earn(N4,5);await net.pass(60000);assert(!net.wire.slice(n).some(m=>m.url===V)&&net.vault.asked.length===asked&&N4('boxes.size')===0);
 console.log('PASS switched off');process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
