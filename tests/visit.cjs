// SPDX-License-Identifier: MPL-2.0
// Friends visit a planet: while its owner is here, and from the copy at a node while the owner is away.
const net=require('./net.cjs'),assert=require('node:assert/strict');
const [,,file]=process.argv,SKY='umbra/p4/rings/sky',V=net.vault.url;
const addr=g=>g('ownKeys().address'),id=g=>g('pilotID');
const near=(g,x,y=0)=>g(`sector(tile(-6,2));resetFlight(${x},${y});port=0;moved=true`);
const look=(g,a)=>JSON.parse(g(`JSON.stringify(looks.get('${a}')||null)`));
const key=(g,a)=>g(`planets.get('${a}')?.w||''`);
const topics=(since,part)=>net.wire.slice(since).filter(m=>m.t.startsWith(part));
const rich=g=>g(`home.name='Solanum';home.spent=340;shards=520;home.shown=860;home.used=9;home.crew={guard:3,courier:2,lamplighter:1,gardener:2,weaver:1};home.grown=[{k:34,l:3},null,{k:0,l:1}];remember(5);remember(40);remember(77);home.moons=[5,40,77];saveHome()`);
const quiet=g=>g("say=()=>false;0");
const fly=(g,seconds)=>{for(let i=0;i<seconds*30&&!g('!!guest');i++){net.stamp+=33;g('flight(1/30)')}};

(async()=>{
 // ---------- both are here, and no node is known ----------
 const A=await net.open(file),B=await net.open(file,{kind:'laptop'}),C=await net.open(file,{kind:'tablet'});
 rich(A);near(A,0);near(B,300);C('sector(tile(3,-6));resetFlight(0,0);port=0;moved=true');await net.pass(4000);
 assert.equal(A('guestKey()'),'','no key for guests before the planet is shown');
 assert(!topics(0,'umbra/v1/').length&&!topics(0,'umbra/b1/').length);
 A("$('showPlanet').onclick()");await net.until(15000,()=>look(B,addr(A)),'a look at the planet');
 const seen=look(B,addr(A)),w=A('guestKey()');assert.match(w,/^[0-9a-hjkmnp-tv-z]{26}$/);assert.equal(key(B,addr(A)),w);
 assert.deepEqual(Object.keys(seen.o).sort(),['at','crew','glow','grown','idle','moons','n','name','size','suns'],'this and nothing more');
 assert.deepEqual([seen.name,seen.n,seen.crew.guard,seen.crew.weaver,seen.idle,seen.grown.filter(Boolean).length,seen.moons.length],['Solanum',A('home.n'),3,1,1,2,3]);
 assert.deepEqual([...seen.o.at],JSON.parse(A('JSON.stringify([planetAt(home.n).x,planetAt(home.n).y])')));
 const said=JSON.stringify({...seen.o,at:0});for(const secret of ['520','860','340',A('home.id')])assert(!said.includes(secret),secret+' is private');
 assert(seen.r%4===0&&seen.life===.5);
 // Whoever listens to the servers gets the address with the card, but not the key.
 const open=Buffer.concat(net.wire.map(m=>m.body)).toString('latin1');for(const s of [w,'Solanum','lamplighter'])assert(!open.includes(s));
 C('globalThis.heard=[];doorMore=(a,b)=>{heard.push([...b])};0');C(`filePlanet('${addr(A)}','',0)`);await net.pass(22000);A('showPlanet()');await net.pass(9000);
 assert(C('heard.some(b=>b[0]===9)')&&!C('heard').some(b=>Buffer.from(b).toString('latin1').includes(w)),'the key is sealed for one guest');
 assert.equal(key(C,addr(A)),'');
 // And who only claims to be near is not let in.
 C(`(async()=>{const h=await crypto.subtle.generateKey({name:'ECDH',namedCurve:'P-256'},false,['deriveBits']);seal('${addr(A)}',joined([6],four(pilotID),new Uint8Array(await crypto.subtle.exportKey('raw',h.publicKey))))})();0`);
 const mark7=C('heard.filter(b=>b[0]===9).length');await net.pass(3000);assert.equal(C('heard.filter(b=>b[0]===9).length'),mark7);
 C(`forgetPlanet('${addr(A)}');0`);
 console.log('PASS a planet shown in flight is on the map of those who were near, and only of those');

 // ---------- the visit ----------
 // A planet stands in any quiet square, and next door one flies: so from the other side.
 B(`sector(tile(gx(${seen.n})<0?6:-6,2));resetFlight(300,0);port=0;moved=true`);
 B('W=800;H=600;cargo=0');B(`goThere(looks.get('${addr(A)}'))`);B('flight(.1)');
 assert(B(`guest?.a==='${addr(A)}'&&stage===${seen.n}&&port===0`),'an empty spirit takes the gates');
 for(let i=0;i<90;i++)B('flight(1/30)');assert(B('Math.hypot(me.x-guest.x,me.y-guest.y)>guest.r+60&&!!guest'),'and rests beside it');
 near(B,300);B('flight(.1)');assert(B('!guest'));B('cargo=40');B(`goThere(looks.get('${addr(A)}'))`);assert(B('!guest&&!!homing'),'with a load it is a flight');fly(B,400);
 assert(B(`guest?.a==='${addr(A)}'`),'that arrives '+B('JSON.stringify([stage,me.x,me.y,target,!!homing,cargo,vital,looks.get("'+addr(A)+'")])'));
 // Any gate leads there with the load, which stays the guest's own.
 near(B,300);B('flight(.1);globalThis.listOf=[];planetRow=(...a)=>(listOf.push(a),{});cargo=40;shards=3;steerTo(waygate(stage))');for(let i=0;i<400&&!B('atGate()');i++)B('flight(1/30)');
 const way=()=>B(`(()=>{openGate();listOf=[];$('gateList').textContent='';showWays();return 0})()`);way();
 B(`$('gateList').replaceChildren=(...a)=>{globalThis.rowCount=a.length};cargo=41;panel();shards=4;openGate()`);assert(B(`rowCount===2&&listOf.at(-1)[0]==='Solanum'&&listOf.at(-1)[3]==='Visit'&&!listOf.at(-1)[2]`),B('JSON.stringify(listOf)'));
 B('hunters=[];cargo=41;nextFire=1e9;listOf.at(-1)[4]()');assert(B(`guest?.a==='${addr(A)}'&&stage===${seen.n}&&cargo===41&&shards===4&&port===0`),'with a load through the gate');B('for(let i=0;i<30;i++)flight(1/30)');assert(B(`guest&&cargo===41&&shards===4`),'and it does not come off there');B('nextFire=0');
 B('saveHome()');{const x=await net.open(file,{disk:net.disk(Object.fromEntries(B.disk.m)),online:false,kind:'laptop'});assert(x(`cargo===41&&stage===${seen.n}`));net.close(x)}
 // Too hot for the armour is too hot through a gate as well, and what was forgotten on the way leads nowhere.
 near(B,300);B(`flight(.1);globalThis.kept=looks.get('${addr(A)}');kept.n=tile(1,0);panel();openGate()`);assert(B('/too hot/.test(listOf.at(-1)[1])&&!listOf.at(-1)[4]'));B(`kept.n=${seen.n};panel();openGate();steerTo(waygate(stage));listOf.at(-1)[4]();looks.delete('${addr(A)}')`);
 for(let i=0;i<400&&B('pendingGate');i++)B('flight(1/30)');assert(B('!guest&&!pendingGate&&cargo===41'));B(`looks.set('${addr(A)}',kept);cargo=0;hunters=[]`);
 // A planet known by its card alone is only counted. With the key of its door, one may ask.
 B(`filePlanet('${addr(C)}','Card',0);panel();openGate()`);assert(B(`rowCount===2&&!$('gateRest').hidden`));B(`planets.get('${addr(C)}').w='${w}';panel();openGate()`);assert(B(`rowCount===3&&$('gateRest').hidden&&listOf.some(r=>r[0]==='Card'&&r[3]==='Ask the way')`));B(`panel();planets.delete('${addr(C)}');goThere(looks.get('${addr(A)}'));flight(.1)`);assert(B('!!guest'));
 // The planet changes under the eyes of the guest.
 B('look=()=>0;0');await net.pass(6000);
 A("enterHome();shards+=900;home.shown=2400;home.used=20;home.name='Solanum II';saveHome()");await net.until(12000,()=>look(B,addr(A)).name==='Solanum II','news');
 assert(look(B,addr(A)).life===1&&look(B,addr(A)).r>seen.r&&B('guest.name')==='Solanum II');assert(B("howOld(guest)")==='as it is now');
 B('guest=null;steerTo({x:-1500,y:0})');for(let i=0;i<300;i++)B('flight(1/30)');assert(B('!guest'),'and leaves');near(B,300);
 const sizes=new Set(topics(0,'umbra/v1/').map(m=>m.body.length));assert.equal(sizes.size,2,'questions of one size, answers of another');
 console.log('PASS the way there, a rest beside the planet, and news of it');

 // ---------- what cannot be made up ----------
 const a=addr(A),good=JSON.parse(A(`JSON.stringify([...makePortraitForTest()])`.replace('makePortraitForTest()','(()=>{const s=joined(head(7,1),place,unspell(ownKeys().address),four(ownKeys().k.v),four(Math.floor(Date.now()/1000)+5),encodeText(myLook()));const p=papers(),o=new Uint8Array(11600);o.set(joined([2,s.length>>8,s.length&255],s,sign(dayKey(),s),dayKey().pk,p.slice(0,110),[(p.length-110)>>8,(p.length-110)&255],p.slice(110)));return o})()')));
 const read=(b,after=0,v=0)=>{net.stamp+=3000;return B(`(b,t,v)=>{const r=readPortrait('${a}',Uint8Array.from(b),t,{v});return r&&r.look.name}`)(b,after,v)};
 assert.equal(read(good),'Solanum II');
 for(const at of [0,1,3,8,20,52,55,70,400,3600,5400,5500]){const b=[...good];b[at]^=1;assert(!read(b),'one bit at '+at)}
 const time=Buffer.from(good).readUInt32BE(3+52);assert(!read(good,time)&&read(good,time-1),'an older portrait does not replace a newer one');assert(!read(good,0,1),'nor one with keys that were replaced');
 assert(!read(good.slice(0,-1))&&!read([2,...Array(11599).fill(255)]));
 // Another planet signs properly, but it is another planet. Impossible looks are cut to what can be drawn.
 assert(!B(`b=>readPortrait('${addr(B)}',Uint8Array.from(b),0,{v:0})`)(good));
 const odd=o=>JSON.parse(B(`o=>JSON.stringify(lookOf('${a}',1,JSON.parse(o))||null)`)(JSON.stringify(o)));
 assert.equal(odd({n:1}),null);assert.equal(odd({n:9999}),null);assert.equal(odd({n:'52'}),null);
 const wild=odd({n:52,at:[1e99,'x'],name:'\u202e<b>'+'x'.repeat(99),size:-4,glow:77,crew:{guard:1e9,weaver:5,thief:9},idle:1e9,grown:[[34,99],['x',1],7,[99,1]],moons:Array(99).fill(9),later:{a:1}});
 assert(wild.x===2000&&wild.y===-2000&&wild.name.length<=16&&wild.r===20&&wild.life===1&&wild.crew.guard===100&&wild.crew.weaver===0&&!('thief' in wild.crew)&&wild.idle===0&&wild.grown.filter(Boolean).length===1&&wild.moons.length===8&&wild.moons[0]===4);
 console.log('PASS changed, old, foreign and impossible portraits');

 // ---------- the owner decides ----------
 const G=await net.open(file),link=A('pageLink(myCard())');G(`openCard(readCard(${JSON.stringify(link)}),readInvitation(${JSON.stringify(link)}))`);
 await net.until(9000,()=>look(G,a),'a visit by invitation');assert.equal(G("cardOf('"+a+"')").length,54);
 A("$('newLock').onclick()");assert.equal(A('guestKey()'),w,'not by one tap');A("$('newLock').onclick()");const w2=A('guestKey()');assert.notEqual(w2,w);
 A("home.name='After';saveHome()");await net.pass(1500);G(`lookAt('${a}',30)`);await net.pass(20000);assert.equal(look(G,a).name,'Solanum II','an earlier guest sees no more news');
 near(A,0);near(G,200);await net.pass(2000);A('showPlanet()');await net.until(20000,()=>look(G,a).name==='After','let in again');assert.equal(key(G,a),w2);
 A("$('welcome').checked=false;$('welcome').onchange()");const quietFrom=net.wire.length;A("home.name='Closed';saveHome()");G(`lookAt('${a}',30)`);await net.pass(20000);
 assert.equal(look(G,a).name,'After');assert(!topics(quietFrom,'umbra/v1/').some(m=>m.from===A.me.name));assert.equal(A('readInvitation(cardOf(ownKeys().address))'),'');assert.equal(A('myCard()').length,54);
 A("$('welcome').checked=true;$('welcome').onchange()");G(`lookAt('${a}',30)`);await net.until(20000,()=>look(G,a).name==='Closed','open again');
 // Another launch knows the planet from the start. Forgetting it takes it off the map.
 net.close(G);const G2=await net.open(file,{disk:G.disk});assert.equal(look(G2,a).name,'Closed');G2(`forgetPlanet('${a}')`);await net.pass(300);assert.equal(look(G2,a),null);net.close(G2);
 const G3=await net.open(file,{disk:G.disk});assert.equal(look(G3,a),null);net.close(G3);
 // Offline nothing is asked and nothing is answered.
 B('setOnline(false)');const off=net.wire.length;await net.pass(15000);assert(!net.wire.slice(off).some(m=>m.from===B.me.name));B('setOnline(true)');
 console.log('PASS invitations, a new lock, a closed door, forgetting, offline');

 // Two planets in one square do not cover each other.
 B(`keepLook(lookOf('${'0'.repeat(51)+'0'}',5,{n:home.n,at:[planetAt(home.n).x,planetAt(home.n).y],name:'Twin',size:80}));keepLook(lookOf('${'0'.repeat(50)+'10'}',5,{n:home.n,at:[planetAt(home.n).x,planetAt(home.n).y],name:'Third',size:118}))`);
 const spots=JSON.parse(B('JSON.stringify([planetAt(home.n),...[...looks.values()].filter(l=>l.n===home.n),waygate(home.n)].map(p=>[p.x,p.y]))'));
 for(const p of spots)for(const q of spots)if(p!==q)assert(Math.hypot(p[0]-q[0],p[1]-q[1])>370&&Math.abs(p[0])<2000&&Math.abs(p[1])<2000);
 assert(!net.wire.some(m=>m.t.startsWith('umbra/b1/')||m.url===V)&&!net.vault.asked.length,'no node, no word to one');
 for(const g of [A,B,C])net.close(g);
 console.log('PASS neighbours in one square, and not a word to any node');

 // ---------- the owner is away, a node has the copy ----------
 const O=await net.open(file,{node:V}),F=await net.open(file,{node:V,kind:'laptop'});rich(O);near(O,0);near(F,200);await net.pass(3000);
 O('showPlanet()');await net.until(15000,()=>look(F,addr(O)),'shown');await net.until(9000,()=>net.vault.boxes.size===1,'the copy');
 const o=addr(O),[name,box]=[...net.vault.boxes][0];assert.match(name,/^umbra\/b1\/rings\/[0-9a-f]{32}$/);assert.equal(box.data.length,11600+30);
 net.close(F);O("enterHome();home.name='Later';shards=4000;home.shown=4400;saveHome()");await net.pass(4000);await net.until(9000,()=>!O('boxes.size'),'kept and closed');net.close(O);await net.pass(5000);
 const F2=await net.open(file,{node:V,disk:F.disk});assert(['Solanum','Later'].includes(look(F2,o).name),'known from the start');net.stamp+=7.2e6;net.clock+=7.2e6;F2(`lookAt('${o}',30)`);await net.until(6000,()=>look(F2,o).name==='Later','the copy at the node');
 assert.equal(F2(`howOld(looks.get('${o}'))`),'as it was 2 h ago');
 // What the node could tell somebody.
 const all=Buffer.concat(net.wire.filter(m=>m.url===V).map(m=>m.body)).toString('latin1')+net.vault.asked.map(x=>x.t).join();for(const s of ['Later','Solanum',o,O('guestKey()'),String(id(O))])assert(!all.includes(s),s);
 // A guest can read, not write. Neither can somebody who saw the token at another node.
 const refused=net.vault.refused,was=box&&net.vault.boxes.get(name).data.join();
 F2(`(()=>{const w=planets.get('${o}').w;openBox('guests/'+w,'a guess',()=>{},null);putInBox('guests/'+w,new Uint8Array(11600))})()`);await net.pass(9000);assert(net.vault.refused>refused&&net.vault.boxes.get(name).data.join()===was,'a guest cannot spoil the copy');
 // Nobody has to wait for a node that is down.
 net.vault.down=true;net.close(F2);const F3=await net.open(file,{node:V,disk:F.disk});near(F3,0);await net.pass(4000);assert(F3('connected()')&&look(F3,o).name==='Later');net.vault.down=false;
 console.log('PASS a visit while the owner is away, and what a node can see and do');

 // New keys: the copy moves on with them, and a friend who was not there learns of it.
 const thief=net.disk(Object.fromEntries(O.disk.m)),O2=await net.open(file,{node:V,disk:O.disk});await net.pass(3000);
 O2("panel('carry');$('newKeys').onclick();$('newKeys').onclick()");await net.until(5000,()=>O2('ownKeys().k.v>0'),'new keys');O2("panel();enterHome();home.name='Safe';saveHome()");await net.pass(12000);net.close(O2);
 const L=await net.open(file,{node:V,disk:thief});L("home.name='Stolen';saveHome()");const no=net.vault.refused;await net.pass(40000);assert(net.vault.refused>no,'the lost phone cannot change the copy');net.close(L);
 F3(`lookAt('${o}',90)`);await net.until(60000,()=>look(F3,o).name==='Safe','the safe one');assert.equal(F3(`planets.get('${o}').v`),O2('ownKeys().k.v'));
 // A new lock empties the old box.
 const O3=await net.open(file,{node:V,disk:O.disk});await net.pass(3000);O3("panel('journey');$('newLock').onclick();$('newLock').onclick();panel()");await net.until(12000,()=>net.vault.boxes.get(name).data.length===0&&net.vault.boxes.size===2,'the old box is empty');
 await net.pass(9000);assert(O3('boxes.size')===0&&!O3('nodeOpen()'),'the line to the node is not kept open for nothing');
 for(const g of [F3,O3])net.close(g);
 console.log('PASS new keys and a new lock at the node');

 // Two planets of one person, and nobody learns that. The one that was left can still be visited.
 {const P=await net.open(file,{node:V}),Q=await net.open(file,{node:V}),R=await net.open(file,{node:V}),go=(g,n)=>g(`travelTo([...others.values()].find(r=>r.p.name==='${n}').p.id)`);
  const card=(g,h)=>g("readyGuests();markShown();0")||h(`openCard(${JSON.stringify(g('ownKeys().address'))},${JSON.stringify(g('guestKey()'))})`);
  rich(P);P("home.name='One';readyGuests();markShown();saveHome()");const one=addr(P);await net.pass(500);card(P,Q);await net.until(20000,()=>look(Q,one)?.name==='One','the first planet');
  card(Q,P);const q=addr(Q);Q("home.name='Friend';saveHome()");await net.until(20000,()=>look(P,q),'their planet');await net.pass(9000);
  const live=P("[...wires.keys()].find(t=>t.startsWith('umbra/v1/')&&lanes.get(guestKey()).name===t)");assert(live);P('makePlanet("Two")');await net.pass(500);
  assert(P('home.name')==='Two'&&P('looks.size')===0&&!P(`wires.has('${live}')`),'friends of the first planet are not on the map of the second');
  await net.pass(90000);P('readyGuests();markShown()');const two=addr(P);await net.pass(500);card(P,R);await net.until(30000,()=>look(R,two)?.name==='Two','the second planet');
  assert(!P(`[...lanes.keys()].some(k=>k===(keysOf([...others.keys()][0]).w))`),'nobody answers for the planet that waits');
  Q(`lookAt('${one}',30)`);await net.pass(9000);assert(look(Q,one).name==='One'&&Q('looks.size')===1&&R('looks.size')===1);
  net.close(P);const S=await net.open(file,{node:V});S(`openCard('${one}','${key(Q,one)}')`);await net.until(20000,()=>look(S,one)?.name==='One','from the node, while its owner is somewhere else');
  const back=await net.open(file,{node:V,disk:P.disk});assert.equal(back('looks.size'),0);go(back,'One');await net.pass(500);assert.equal(look(back,q)?.name,'Friend','and there they are again');for(const g of [Q,R,S,back])net.close(g);
  console.log('PASS two planets of one person, each with a door and friends of its own')}

 process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
