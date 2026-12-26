// SPDX-License-Identifier: MPL-2.0
// Several planets of one person: nothing is counted twice, nothing is lost, and nobody is told.
const net=require('./net.cjs'),assert=require('node:assert/strict');
const file=process.argv[2],SKY='umbra/p4/rings/sky',ROOT='umbra/p3/rings/';
const earn=(g,n)=>g(`cargo=0;enterHome();shards+=${n};home.trips=(home.trips||0)+1;saveShards();saveHome()`);
const all=g=>JSON.parse(g('JSON.stringify([[home.id,home.name,shards,home.spent,home.arm],...[...others.values()].map(r=>[r.p.id,r.p.name,r.p.shards,r.p.spent,r.p.arm])].sort())'));
const names=g=>all(g).map(p=>p[1]+p[2]).sort().join();
const go=(g,name)=>g(`travelTo([...others.values()].find(r=>r.p.name===${JSON.stringify(name)}).p.id)`);
const addr=g=>g('ownKeys().address'),id=g=>g('pilotID');
const open=async(g,text)=>{const b=Buffer.from(text);await g('f=>receive(f)')({size:b.length,arrayBuffer:async()=>new Uint8Array(b).buffer})};
const near=(g,x)=>g(`sector(tile(-6,2));resetFlight(${x},0);port=0;moved=true`);
const peer=(g,n)=>g(`(()=>{const p=pilots.get(${n});return p&&{call:called(p),card:p.card||null,title:p.title||null}})()`);
async function pair(host,guest){host('startPair()');await net.until(9000,()=>host('!!pair&&lanes.has(pair.code)'),'a code');guest(`join(readCode(${JSON.stringify(host('pageLink(pair.code)'))}))`);
 await net.until(15000,()=>guest('!!link&&(!link.fresh||!!offer)'),'linked')}

(async()=>{
 // ---------- one more planet, there and back ----------
 const a=await net.open(file,{online:false});a('home.name="Solanum"');earn(a,900);a('port=home.n;forge()');
 a('home.moons=null;remember(5);remember(40);saveRelics()');                 // as before 4.8
 a('cargo=9;port=0');a('makePlanet("Café")');assert(a('others.size===0&&shards===820'),'not with a load');a('cargo=0');
 a('makePlanet("  Café\\n ")');assert(a('home.name==="Café"&&shards===0&&home.arm===0&&home.trips===0&&port===home.n&&others.size===1'));
 assert(a('home.n!==[...others.values()][0].p.n'),'a square of its own');
 assert(a('archive.size===2&&moons().length===0&&experience()>0'),'relics are yours, moons belong to a planet');
 earn(a,30);assert.equal(names(a),'Café30,Solanum820');go(a,'Solanum');
 assert(a('shards===820&&home.arm===1&&moons().length===2&&port===home.n&&!!([...others.values()][0].p.shards===30)'));
 a('cargo=5');go(a,'Café');assert(a('home.name==="Solanum"&&cargo===5'),'not from the list');a('cargo=0');
 // From far away too, and the same rocks stay broken: a planet cannot be milked by coming and going.
 a('belt(home.n)[0].hp=0;belt(home.n)[0].reset=age+99');near(a,0);go(a,'Café');go(a,'Solanum');assert(a('port===home.n&&belt(home.n)[0].hp===0'));
 a('rename("Tomato  \\u202e")');assert(a('home.name==="Tomato"'));a('rename("  ")');assert(a('home.name==="Tomato"'));
 const b=await net.open(file,{disk:a.disk,online:false});assert.equal(JSON.stringify(all(b)),JSON.stringify(all(a)),'the same after a restart');
 for(let i=0;i<20;i++)b(`makePlanet("P${i}")`);assert(b('others.size===11'));assert.equal(b('new Set([home.n,...[...others.values()].map(r=>r.p.n)]).size'),12);
 for(const g of [a,b])net.close(g);
 console.log('PASS another planet, there and back, with nothing in the hands');

 // ---------- the page may close after any single write ----------
 const c=await net.open(file,{online:false});c('home.name="One"');earn(c,1000);c(`filePlanet('${'0'.repeat(51)}g','Friend',0)`);const f1=c('planets.size');
 c('makePlanet("Two")');earn(c,7);
 let cuts=0;const seen=new Set,check=disk=>{const g=net.disk(disk);return net.open(file,{disk:g,online:false}).then(x=>{const n=names(x);assert.equal(n,'One1000,Two7',n+' after '+cuts);
  if(x('home.name')==='One')assert.equal(x('planets.size'),f1);else assert.equal(x('planets.size'),0);seen.add(x('home.name'));net.close(x)})};
 for(const to of ['One','Two']){
  const shots=[],set=c.disk.setItem;c.disk.setItem=(k,v)=>{set(k,v);shots.push(Object.fromEntries(c.disk.m))};go(c,to);c.disk.setItem=set;assert(shots.length>4);
  for(const s of shots){cuts++;await check(s)}
 }
 assert.equal(seen.size,2);
 // The same with a load that goes along through a gate: at any moment it is in one place, and there it is whole.
 // nextFire: a rock or a creature beside the planet would give the companion light of its own, and the sum is what counts here.
 const owned=g=>all(g).reduce((s,p)=>s+p[2],0)+g('cargo+[...others.values()].reduce((s,r)=>s+(r.p.at?r.p.at[0]:0),0)'),gated=(g,name)=>g(`travelTo([...others.values()].find(r=>r.p.name===${JSON.stringify(name)}).p.id,true)`);
 let loads=0;
 for(const [to,n] of [['One',50],['Two',70]]){
  c(`port=0;moved=true;sector(tile(-6,2));resetFlight(0,0);cargo=${n};rare=8;home.from=6;saveHome()`);const sum=owned(c);
  const shots=[],set=c.disk.setItem;c.disk.setItem=(k,v)=>{set(k,v);shots.push(Object.fromEntries(c.disk.m))};gated(c,to);c.disk.setItem=set;
  assert(c(`home.name==='${to}'&&cargo===${n}&&rare===8&&home.from===6&&port===0&&stage===home.n&&![...others.values()][0].p.at&&![...others.values()][0].p.from`),'it comes along');
  for(const s of shots){loads++;const x=await net.open(file,{disk:net.disk(s),online:false});assert.equal(owned(x),sum,'after a cut '+loads);assert(x(`cargo===${n}&&rare===8&&home.from===6`),'with the planet at home, whichever that is');
   x('for(let i=0;i<9&&home.name!=="'+to+'";i++)travelTo([...others.values()].find(r=>r.p.name==="'+to+'").p.id,true);nextFire=1e9;for(let i=0;i<30;i++)flight(1/30)');assert(x('cargo===0')&&owned(x)===sum,'and comes off once');net.close(x)}
  c('nextFire=1e9;for(let i=0;i<30;i++)flight(1/30)');assert(c('cargo===0&&home.from===0&&port===home.n')&&owned(c)===sum);
 }
 assert.equal(names(c),'One1050,Two77');c('shards=7;home.trips=1;saveShards();saveHome()');go(c,'One');c('shards=1000;saveShards();saveHome()');go(c,'Two');
 // Without room nothing moves at all, and the load neither.
 {const set=c.disk.setItem;c('port=0;cargo=9;home.from=2;saveHome()');c.disk.setItem=(k,v)=>{if(k===ROOT+'estate')throw Error('quota');set(k,v)};gated(c,'One');assert(c('home.name==="Two"&&shards===7&&cargo===9&&home.from===2'));c.disk.setItem=set;c('saveHome()');
  const x=await net.open(file,{disk:net.disk(Object.fromEntries(c.disk.m)),online:false});assert(x('home.name==="Two"&&cargo===9'));net.close(x);c('cargo=0;home.from=0;enterHome();saveHome()')}
 const set=c.disk.setItem;c.disk.setItem=(k,v)=>{if(k===ROOT+'estate')throw Error('quota');set(k,v)};go(c,'One');assert(c('home.name==="Two"&&shards===7'));c('makePlanet("Three")');assert.equal(names(c),'One1000,Two7');c.disk.setItem=set;
 // Junk in the list costs only the junk.
 for(const junk of ['x','null','7','{"list":[{},null,{"p":{"n":9999}}]}']){const d=net.disk(Object.fromEntries(c.disk.m));d.setItem(ROOT+'estate',junk);const g=await net.open(file,{disk:d,online:false});assert.equal(names(g),'Two7');net.close(g)}
 net.close(c);console.log('PASS '+cuts+' interrupted moves, '+loads+' of them with a load, a full browser and a broken list');

 // ---------- others are not told ----------
 const A=await net.open(file),B=await net.open(file,{kind:'laptop'});A('home.name="Mine"');B('home.name="Olena"');near(A,0);near(B,300);await net.pass(3000);
 A('showPlanet()');B('showPlanet()');await net.until(15000,()=>peer(B,id(A))?.title&&peer(A,id(B))?.title,'friends');
 const was=id(A),door=a=>A(`(()=>{const l=lanes.get('${a}');return l&&l.name})()`),mineDoor=door(addr(A)),herDoor=door(addr(B)),mark=net.wire.length;
 assert(mineDoor&&herDoor);const guests=A("[...wires.keys()].find(t=>t.startsWith('umbra/v1/'))");assert(guests);const words=net.wire.filter(m=>m.from===A.me.name&&m.body[0]===9).map(m=>m.body.subarray(10).toString('hex'));
 A('panel("planets");makePlanet("Kiosk")');near(A,0);const now=id(A);assert(now!==was);await net.pass(18000);
 assert(!B(`pilots.has(${was})`)&&!B(`pilots.has(${now})`),'one is gone and nobody has come');
 A('say("hello?")');await net.pass(500);
 const mine=net.wire.slice(mark).filter(m=>m.from===A.me.name);
 assert(mine.length&&mine.every(m=>m.t===SKY&&m.body.readUInt32BE(2)===was&&m.body[1]===2),'only a goodbye');
 await net.pass(45000);const p=peer(B,now);assert(p&&!p.card&&p.call===B(`callsign(${now})`),'somebody new');await net.pass(15000);
 // Knocking at her door would tell her who that is. So the new planet does not know hers.
 assert(!peer(A,id(B)).card&&A('planets.size')===0&&A('doors.size')===0);
 const later=net.wire.slice(mark).filter(m=>m.from===A.me.name);
 assert(later.every(m=>m.t===SKY&&(m.body[0]===6)),'no word, no card, no knock');
 // A server sees a new connection that never asks for the doors of the first planet.
 A('showPlanet()');await net.until(15000,()=>peer(B,now)?.title==='Kiosk','shown');assert.equal(B('planets.size'),2);
 assert(!A(`[...wires.keys()].some(t=>t==='${mineDoor}')`)&&A(`!wires.has('${guests}')&&[...wires.keys()].filter(t=>t.startsWith('umbra/v1/')).length===1&&wires.size===3`));
 const said=net.wire.slice(mark).filter(m=>m.from===A.me.name&&m.body[0]===9).map(m=>m.body.subarray(10).toString('hex'));assert(!said.some(w=>words.includes(w)));
 const text=Buffer.concat(net.wire.slice(mark).filter(m=>m.from===A.me.name).map(m=>m.body)).toString('latin1');for(const s of ['Mine','Kiosk'])assert(!text.includes(s),s);
 // Back home the old friend is known again, under a third callsign.
 go(A,'Mine');near(A,0);assert(id(A)!==was&&id(A)!==now);await net.until(90000,()=>peer(B,id(A))?.title==='Mine'&&peer(A,id(B))?.title,'known again');
 assert(A(`(()=>{openCard([...others.keys()].map(i=>addressOf(keysOf(i)))[0]);return planets.size===1})()`),'your own card is no acquaintance');
 for(const g of [A,B])net.close(g);
 console.log('PASS a new callsign after a silence, friends and doors of its own');

 // ---------- in files ----------
 const d=await net.open(file,{online:false});d('home.name="Uno"');earn(d,500);d('remember(5);saveRelics()');const single=JSON.parse(d('packAll()'));assert.equal(single.umbra,1);
 d('makePlanet("Due")');earn(d,60);const older=d('packAll()');earn(d,5);d('port=home.n');const both=d('packAll()'),o=JSON.parse(both);
 assert(o.umbra===2&&o.planets.map(p=>p.name).join()==='Due,Uno'&&o.keys.length===2&&new Set(o.keys.map(k=>k.g)).size===2);
 const e=await net.open(file,{online:false});earn(e,3);const own=e('home.name');await open(e,both);assert(e("!$('swap').hidden&&$('theirs').textContent.includes('and another planet')"));e('moveIn()');
 assert.equal(names(e),['Due65','Uno500',own+3].sort().join());go(e,'Uno');assert.equal(addr(e),d('addressOf(keysOf([...others.keys()][0]))'),'with its keys');
 // An older file next to newer planets: the one at home is what the person chose, the others only move forward.
 earn(e,40);await open(e,older);e('moveIn()');assert.equal(names(e),['Due60','Uno540',own+3].sort().join());assert.equal(e('unpack(shelf()[0]).planet.shards'),65);
 // One planet for somebody else says nothing about the rest.
 go(d,'Uno');d(`filePlanet('${'0'.repeat(51)}g','Pal',0)`);go(d,'Due');const one=d('packHome()'),q=JSON.parse(one);
 assert(q.umbra===1&&q.planets.length===1&&q.friends.length===0&&q.relics.length===0&&q.stars.length===0);
 for(const s of ['"Uno"','"Pal"',d('[...others.keys()][0]'),d('localStorage.getItem("'+ROOT+'maker")')])assert(!one.includes(s),s);
 const forge=change=>{const x=JSON.parse(both);delete x.sum;change(x);return d('o=>JSON.stringify({...o,sum:sumOf(o)})')(x)},before=names(e);
 for(const bad of [forge(x=>{x.planets.pop()}),forge(x=>{x.planets[1]=x.planets[0]}),forge(x=>{x.planets[1].n=9999}),both.replace('"shards":500','"shards":900')]){await open(e,bad);assert(e("$('carried').textContent.includes('Nothing has changed')&&!offer"));assert.equal(names(e),before)}
 await open(e,forge(x=>{delete x.counts[0].v;x.keys[1]=7;x.friends[1]='x'}));e('offer&&moveIn()');assert.equal(e('others.size'),2);
 for(const g of [d,e])net.close(g);
 console.log('PASS files with several planets and with one');

 // ---------- linked devices ----------
 const P=await net.open(file),L=await net.open(file,{kind:'laptop'});P('home.name="Home"');earn(P,100);P('makePlanet("Shop")');earn(P,20);L('home.name="Lab"');earn(L,7);
 const s0=net.wire.length;await pair(P,L);assert(L('offer&&offer.chain'));L("$('take').onclick()");
 const same=async(w,...gs)=>{await net.until(25000,()=>gs.every(g=>names(g)===w)&&new Set(gs.map(g=>g('home.id+estateMark()'))).size===1,w+' but '+gs.map(names))};
 await same('Home100,Lab7,Shop20',P,L);assert(P('home.name')==='Shop'&&P('shelf().length')+L('shelf().length')===0);
 const keys=g=>JSON.parse(g('JSON.stringify([home.id,...others.keys()].sort().map(i=>addressOf(keysOf(i))))'));assert.deepEqual(keys(P),keys(L));
 // A move, a new planet and a friend on one, and the other follows.
 L('takeTurn()');await net.pass(1500);go(L,'Home');earn(L,11);L(`filePlanet('${'0'.repeat(51)}g','Pal',0)`);await same('Home111,Lab7,Shop20',P,L);
 L('makePlanet("Four")');await same('Four0,Home111,Lab7,Shop20',P,L);await net.until(9000,()=>P('[...others.values()].find(r=>r.p.name==="Home").f.length===1&&planets.size===0'),'the friend stays with the planet that met him');
 // Both without a connection: one flies from the shop, the other from the lab and then makes a planet. All of it counts.
 const cut=v=>{for(const g of [P,L]){g.me.cut=v;if(v)g('brokers.forEach(b=>b.ws?.close())');else g('redial()')}};
 cut(true);await net.pass(500);P('takeTurn()');L('takeTurn()');go(P,'Shop');earn(P,1);go(L,'Lab');earn(L,2);L('makePlanet("Five")');earn(L,3);await net.pass(12000);cut(false);
 await same('Five3,Four0,Home111,Lab9,Shop21',P,L);assert.equal(P('shelf().length')+L('shelf().length'),0,'nothing was in the way');
 // Both from the same planet: the later flight counts, the other copy waits on the shelf of its device.
 for(const g of [P,L]){g('takeTurn()');await net.pass(1500);if(g('home.name')!=='Home')go(g,'Home');await net.pass(2000)}
 cut(true);await net.pass(500);P('takeTurn()');earn(P,50);go(P,'Shop');await net.pass(12000);L('takeTurn()');earn(L,8);go(L,'Lab');await net.pass(12000);cut(false);
 await same('Five3,Four0,Home119,Lab9,Shop21',P,L);assert.equal(P('shelf().map(t=>unpack(t).planet).map(p=>p.name+p.shards).join()'),'Home161');assert.equal(L('shelf().length'),0);
 const sizes=new Set(net.wire.slice(s0).filter(m=>m.t.startsWith('umbra/s1/')).map(m=>m.body.length));assert(sizes.size<=3,'sizes '+[...sizes]); // two, and the names in Cyrillic or accents
 // A lost device held them all, so all get new keys, and friends of two planets see no common moment.
 const old=keys(P);P('takeTurn()');P("panel('carry');$('newKeys').onclick();$('newKeys').onclick()");await net.until(9000,()=>P('!link&&[home.id,...others.keys()].every(i=>keysOf(i).v>0&&keysOf(i).u!=="")'),'new keys for all');
 assert.deepEqual(keys(P),old);const v=JSON.parse(P('JSON.stringify([home.id,...others.keys()].map(i=>keysOf(i).v))'));assert.equal(new Set(v).size,5);
 await net.pass(1000);L('leave()');await net.pass(500);await pair(P,L);L("offer&&$('take').onclick()");await net.until(40000,()=>L('[home.id,...others.keys()].every(i=>keysOf(i).v>0&&keysOf(i).u!=="")'),'and their proofs on the other device');
 assert.equal(JSON.stringify(all(P)),JSON.stringify(all(L)));
 console.log('PASS linked devices share all planets, also after flying apart');

 // A load that goes from planet to planet is on one device and on one planet, whoever flies next.
 {const X=await net.open(file),Y=await net.open(file,{kind:'laptop'});X('home.name="Aa"');earn(X,100);X('makePlanet("Bb")');earn(X,20);await pair(X,Y);Y("offer&&$('take').onclick()");
  const agree=async w=>net.until(25000,()=>[X,Y].every(g=>names(g)===w)&&X('home.id+estateMark()')===Y('home.id+estateMark()'),w+' but '+[X,Y].map(names));await agree('Aa100,Bb20');
  const loads=g=>g('cargo+[...others.values()].reduce((s,r)=>s+(r.p.at?r.p.at[0]:0),0)'),fly1=g=>g('nextFire=1e9;for(let i=0;i<30;i++)flight(1/30)');
  X('takeTurn()');await net.pass(2500);
  for(const [to,shut,w] of [['Aa',false,'Aa150,Bb20'],['Bb',true,'Aa150,Bb70']]){
   X('port=0;moved=true;sector(tile(-6,2));resetFlight(0,0);cargo=50;saveHome()');await net.pass(12000);assert(Y('resting()&&cargo===50'),'the other one knows of the load');
   if(shut)Y.me.cut=true,Y('brokers.forEach(b=>b.ws?.close())');
   X(`travelTo([...others.values()].find(r=>r.p.name==='${to}').p.id,true)`);fly1(X);assert.equal(names(X),w);await net.pass(3000);
   if(shut){Y.me.cut=false;Y('takeTurn();redial()')} // it wakes up, and believes for a moment that it has the load
   await agree(w);await net.pass(8000);assert.equal(loads(X)+loads(Y),0,'nothing is left behind');
   for(const g of [Y,X]){g('takeTurn()');await net.pass(2500);const other=g('[...others.values()][0].p.name');go(g,other);fly1(g);assert(g('cargo===0'),'and the old planet gives it out no second time');await agree(w)}
   if(X('home.name')!==(to==='Aa'?'Aa':'Bb'))go(X,to);await agree(w)
  }
  for(const g of [X,Y])net.close(g)}
 console.log('PASS a load between planets on linked devices');

 // ---------- promises belong to the planet that made them ----------
 const {addr:me,row,trust,give,both:swap}=require('./promises.cjs'),{near:close,meet,talk,wish}=require('./parley.cjs');
  {const D=await net.open(file),B=await net.open(file,{online:false});D('home.name="Uno"');trust(B,D,10);give(D,B,3);swap(D,B);const uno=me(D);
  D('makePlanet("Due")');const due=me(D);assert(due!==uno&&D('rowsKept().length')===0,'a new planet owes nothing');assert.equal(row(B,D).owes,0);
  trust(B,D,10);give(D,B,4);swap(D,B);assert.deepEqual([row(D,B).owes,row(B,D).ok],[-4,4]);
  const D2=await net.open(file,{disk:D.disk});net.close(D);assert.equal(row(D2,B).owes,-4);go(D2,'Uno');assert.deepEqual([row(D2,B).owes,me(D2)],[-3,uno]);
  const E=await net.open(file);await open(E,D2('packAll()'));E('offer&&moveIn()');for(const [n,x] of [['Uno',-3],['Due',-4]]){if(E('home.name')!==n)go(E,n);assert.equal(row(E,B).owes,x,'in a file with several planets')}
  const F=await net.open(file);await open(F,D2('packHome()'));F('offer&&moveIn()');assert.equal(row(F,B).owes,-3);assert(!D2('packHome()').includes(due),'one planet says nothing of the other debt');
  // Two linked devices: what one promises for a planet that waits on the other gets there, and both lines count.
  net.close(E);net.close(F);const M=await net.open(file,{kind:'laptop'});await pair(D2,M);M("offer&&$('take').onclick()");
  const owe=(g,n)=>g(`(id,a)=>inBook(id,()=>owes(rowOf(a)))`)(g(`[home.id,...others.keys()].find(i=>addressOf(keysOf(i))==='${n}')`),me(B));
  const agree=(u,d)=>net.until(60000,()=>[D2,M].every(g=>owe(g,uno)===u&&owe(g,due)===d),'both books '+[D2,M].map(g=>[owe(g,uno),owe(g,due)]));
  await agree(-3,-4);D2('takeTurn()');await net.pass(1500);if(D2('home.name')!=='Due')go(D2,'Due');give(D2,B,1);go(D2,'Uno');give(D2,B,2);await agree(-5,-5);
  for(const g of [D2,M]){g.me.cut=true;g('brokers.forEach(b=>b.ws?.close())')}await net.pass(500);M('takeTurn()');D2('takeTurn()');give(D2,B,1);go(M,'Due');give(M,B,7);go(M,'Uno');give(M,B,1);await net.pass(3000);for(const g of [D2,M]){g.me.cut=false;g('redial()')}
  await agree(-7,-12);for(const g of [D2,M,B])net.close(g)}
 // A talk ends when its planet is left. Whoever was in it hears nothing from the next one.
 {const D=await net.open(file),B=await net.open(file);D('home.name="Uno"');await meet(D,B);trust(B,D,10);wish(D,B);await net.until(20000,()=>talk(D,B)&&talk(B,D),'a talk');const uno=me(D),code=D(`talks.get('${me(B)}').code`);
  give(D,B,2);D(`deliverSheets('${me(B)}')`);await net.until(6000,()=>row(B,D).ok===2,'heard');const mark=net.wire.length;D('cargo=0;makePlanet("Due")');
  assert(D('talks.size===0&&wished===null')&&!D(`lanes.has('${code}')`));B(`deliverSheets('${uno}')`);await net.pass(15000);assert(D('rowsKept().length===0'));
  assert(net.wire.slice(mark).every(m=>m.from!==D.me.name||!m.t.startsWith('umbra/c1/')),'nothing more in the old talk');
  // Leaving in the middle of a call.
  go(D,'Uno');const m2=net.wire.length;B(`wished='${uno}'`);close(D,100);D('showPlanet()');
  await net.until(110000,()=>net.wire.slice(m2).some(m=>m.t.startsWith('umbra/k1/')&&m.body.length>1185&&m.body.length<1300),'a call');D('cargo=0;travelTo([...others.keys()][0])');await net.pass(9000);
  assert.equal(D('talks.size'),0);assert.equal(D('rowsKept().length'),0);assert(!B(`talks.has('${me(D)}')`)&&!B(`planets.has('${me(D)}')`));for(const g of [D,B])net.close(g)}
 console.log('PASS every planet keeps its own promises, in files and on linked devices too, and talks end with a journey');process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
