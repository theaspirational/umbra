// SPDX-License-Identifier: MPL-2.0
// Friends help to hold a wave: the owner's device decides everything, a guest only says where it is.
//   python3 cljs.py tests && node tests/aid.cjs .dev/tests.html [an older edition that visits too]
const net=require('./net.cjs'),assert=require('node:assert/strict');
const [,,file,older]=process.argv,addr=g=>g('ownKeys().address');
const step=(g,ms)=>g(`for(let i=0;i<${Math.round(ms/40)};i++)flight(.04)`);
const both=async(ms,...games)=>{for(let t=0;t<ms;t+=120){for(const g of games)step(g,120);await net.pass(120)}};
// A slow machine seals and opens letters later than the clock of the game thinks, so nothing here waits for a fixed time.
const till=async(f,label,...games)=>{for(let i=0;i<100;i++){if(f())return;await both(240,...games)}assert.fail('never: '+label)};
const lane=since=>net.wire.slice(since).filter(m=>m.t.startsWith('umbra/v1/'));
const rich=(g,n=20)=>g(`{const n=${n};home.used=n-1;home.shown=8.75*(n-1)+.75*(n-1)*(n-2);home.trips=9;home.crew={guard:n-8,courier:2,lamplighter:2,gardener:2,weaver:2};shards=500;home.name='Solanum';belts.set(home.n,Object.assign([],{h:habitat(home.n)}));enterHome();saveHome()}`);
const invite=async(A,B)=>{A('readyGuests();markShown();0');B(`openCard(${JSON.stringify(addr(A))},${JSON.stringify(A('guestKey()'))})`);await net.until(20000,()=>B(`!!looks.get('${addr(A)}')`),'a look')};
const fly=(B,A)=>B(`goThere(looks.get('${addr(A)}'));0`);

(async()=>{
 const A=await net.open(file),B=await net.open(file,{kind:'laptop'});rich(A);B('home.trips=9;mining=()=>{};0');
 await invite(A,B);fly(B,A);await till(()=>B('!!guest'),'docked',A,B);
 // ---------- a called wave ----------
 let mark=net.wire.length;assert(A('callWave(3)'));const id=A('home.siege.b');
 await both(3000,A,B);await till(()=>B('aided&&aided.id')===id,'the guest hears of it',A,B);await both(2500,A,B);
 await till(()=>A('helpers.size')===1,'the helper',A,B);assert.equal(A('[...helpers.keys()][0]'),B('pilotID'));
 assert.match(B('waveLine()'),/^Solanum · Storm · round 1 of 4 · \d+ left/);assert(B('!!arena()&&fighting&&depth>.3'),'the view opens there too');
 assert.equal(B('!!wave'),false);
 // What the guest sees is what there is.
 await both(9000,A,B);
 const foes=g=>JSON.parse(g(`JSON.stringify((aided?aided.foes:invaders).map(q=>[q.i,q.kind,q.x,q.y]))`)),mine=new Map(foes(A).map(q=>[q[0],q])),seen=foes(B);
 assert(seen.length>5);let near=0;for(const [i,kind,x,y] of seen){const q=mine.get(i);if(q&&q[1]===kind&&Math.hypot(q[2]-x,q[3]-y)<90)near++}assert(near>=seen.length*.8,near+' of '+seen.length+' are where they are');
 assert(Math.abs(A('helpers.values().next().value.x')-B('gunner.x'))<30&&Math.abs(A('helpers.values().next().value.y')-B('gunner.y'))<30);
 // The guest goes to the enemy, and the owner's device counts its darts.
 A('gunner.dazed=1e9;home.crew.guard=0;globalThis.fromGuest=0');
 for(let i=0;i<60&&A('!!wave');i++){B(`{const q=aided&&aided.foes.filter(q=>!q.far)[0];if(q){const p=fromHere(looks.get('${addr(A)}'));steerTo({x:p.x+q.x*.7,y:p.y+q.y*.7})}}`);A('gunner.dazed=1e9;fromGuest+=darts.filter(d=>d.id&&!d.seen&&(d.seen=1)).length');await both(480,A,B)}
 assert(A('fromGuest')>20,'darts from the place of the guest: '+A('fromGuest'));
 // A burst: one press, one burst, set off by the owner.
 if(A('!!wave')){A('{const h=helpers.values().next().value;h.charge=24;h.dazed=0;h.safe=1e9}globalThis.b0=helpers.values().next().value.bursts');await till(()=>B('gunner.charge>20&&age>gunner.dazed')||!A('!!wave'),'a full ring',A,B);B('pressBurst()');await till(()=>A('!wave||(helpers.values().next().value.bursts-b0&7)===1'),'the burst',A,B);await till(()=>B('gunner.charge')<8,'an empty ring',A,B);await both(700,A,B);if(A('!!wave'))assert.equal(A('helpers.values().next().value.bursts-b0&7'),1,'one press, one burst')}
 console.log('PASS a friend hears of a wave, sees it, shoots from where they are and sets off a burst');

 // ---------- what a guest can not do ----------
 {const light=A('shards'),crew=A('crewTotal()'),heart=A('home.siege?home.siege.h:0'),w=A('guestKey()');
  const say=(...b)=>B(`seal('${w}',new Uint8Array(${JSON.stringify(b.flat())}))`),four=n=>[n>>>24&255,n>>>16&255,n>>>8&255,n&255];
  A('globalThis.wrong=0');
  for(const b of [[4],[4,...Array(17).fill(255)],[4,...four(id),...four(9e8),0,0,0,0,0,0,0,0,0],[4,...four(id+1),...four(5),...four(77),0,0,0,0,9],[4,...four(id),...four(5),...four(77),127,255,127,255,9],[3,...Array(200).fill(9)],Array(60).fill(3)])say(b);
  for(let i=0;i<20;i++)say(4,four(id),four(1),four(1000+i),0,10,0,10,0);                    // a crowd that nobody invited
  await net.pass(1500);assert(A('helpers.size')<=7,'no more than seven');step(A,40);
  assert(A('shards')===light&&A('crewTotal()')===crew&&(!heart||A('home.siege.h')<=heart),'and nothing is lost by it');
  // A frame that another guest made up shows a wrong picture at the worst.
  const before=B('JSON.stringify([shards,cargo,home.crew])');B(`hearBattle('${addr(A)}',new Uint8Array(24));hearBattle('${addr(A)}',new Uint8Array(500).fill(3));hearBattle('nobody',new Uint8Array(24).fill(3));0`);
  assert.equal(B('JSON.stringify([shards,cargo,home.crew])'),before)}
 // Every byte of a frame may be anything: it is read or dropped, never thrown at the player.
 {const good=[...A('wave?frame(null):new Uint8Array(0)')];let s=7;const u=()=>(s=s*48271%2147483647)/2147483647;
  for(let i=0;i<400&&good.length;i++){const b=[...good];for(let k=0;k<1+u()*6;k++)b[Math.floor(u()*b.length)]=Math.floor(u()*256);b[0]=3;for(let k=0;k<4;k++)b[6+k]=k?Math.floor(u()*256):1;B(`hearBattle('${addr(A)}',Uint8Array.from(${JSON.stringify(b)}));flight(.03);waveLine();0`)}
  assert(Number.isFinite(B('me.x'))&&B('shards===0'))
  // The numbers of the false frames are ahead of the true ones. Whom that makes deaf hears again after some seconds.
  await both(6500,A,B)}
 console.log('PASS false words cost the owner nothing and the guest nothing');

 // ---------- the end ----------
 for(let i=0;i<20&&A('!!wave');i++){A('veil=0;wave.heart=home.siege.h=1;invaders.length=0;invaders.push({...{kind:"rock",a:0,d:60,x:60,y:0,hp:1e6,cap:1e6,i:1,state:0,speed:88,slow:0,called:true}})');await both(240,A,B)}
 assert(A('!wave')&&A('shards')===330,'lost: a third, and it is the owner who says so: '+A('shards'));await till(()=>B('!aided'),'the end, for the guest',A,B);
 assert.equal(B('cargo'),0,'no thanks for a wave that is lost');assert.equal(A('helpers.size'),0);
 // Held: the friend gets light of their own, once.
 A('home.crew.guard=12;gunner.dazed=0;home.sieges=null');fly(B,A);await both(2500,A,B);assert(A('callWave(2)'));await till(()=>B('!!aided'),'the next wave',A,B);
 for(let i=0;i<400&&A('!!wave');i++){A('wave.heart=home.siege.h=12');await both(480,A,B)}
 assert.match(A('flash'),/Shower held/);const own=A('shards');await till(()=>B('cargo')>0,'thanks',A,B);
 assert.equal(B('cargo'),4,'a fifth of the prize');assert.equal(A('shards'),own);await both(3000,A,B);assert.equal(B('cargo'),4);
 console.log('PASS both see the end, and a wave that is held brings the friend a little light');

 // ---------- a wave that came by itself ----------
 B('cargo=0');A(`shards=500;muster({rocks:6,sippers:0,'rock-hits':20,'sipper-hits':3,stake:5,seconds:6});home.crew.guard=0`);fly(B,A);await till(()=>B('aided&&!aided.wave.call'),'an ordinary wave',A,B);assert.match(B('waveLine()'),/a wave · \d+ left/);
 A('fromGuest=0');for(let i=0;i<30&&A('!!wave');i++){B(`{const q=aided&&aided.foes[0];if(q){const p=fromHere(looks.get('${addr(A)}'));steerTo({x:p.x+q.x*.8,y:p.y+q.y*.8})}}`);A('fromGuest+=darts.filter(d=>d.id&&!d.seen&&(d.seen=1)).length');await both(480,A,B)}
 assert(A('fromGuest')>5,'they help there too');A('invaders.length=0;drops.length=0');await till(()=>A('!wave')&&B('!aided'),'its end',A,B);
 // Who is silent has left, and an owner who is gone leaves no ghost.
 A('makeSure=0;shards=500;home.crew.guard=12;callWave(2)');fly(B,A);await till(()=>A('helpers.size===1')&&B('!!aided'),'one more time',A,B);B('setOnline(false)');await till(()=>A('helpers.size')===0,'who is silent has left',A,B);B('setOnline(true)');await both(9000,A,B);
 const quiet=A('!!wave');net.close(A,false);for(let i=0;i<60;i++){step(B,120);await net.pass(120)}assert(B('!aided'),'nothing is heard any more');
 // Nobody near, nothing said.
 const C=await net.open(file);rich(C);C('readyGuests();markShown();0');await net.pass(2000);mark=net.wire.length;C('callWave(1)');await both(6000,C);assert(!lane(mark).some(m=>m.from===C.me.name),'no frames without a guest');
 for(const m of lane(0))assert(m.body.length<1500||m.body.length===11630,'a frame stays small');
 console.log('PASS a wave that came by itself, a guest who leaves, an owner who is gone, and silence when nobody is there');

 // ---------- an older edition beside it ----------
 if(older){
  const O=await net.open(older),N=await net.open(file);rich(N);rich(O);O("home.name='Old';saveHome()");await invite(N,O);await invite(O,N);
  fly(O,N);N('callWave(3)');await both(12000,N,O);assert(O('!!guest')&&N('helpers.size===0')&&N('!!wave'),'an older guest sees a planet and no wave');
  O('enterHome()');N('home.siege=null;wave=null;invaders=[];cargo=0');fly(N,O);O(`muster({rocks:4,sippers:0,moths:0,'rock-hits':3,'sipper-hits':3,'moth-hits':3,stake:5,seconds:4})`);await both(9000,N,O);assert(N('!aided&&!!guest'),'nor does an older owner tell of one');
  assert.equal(N(`looks.get('${addr(O)}').name`),'Old');console.log('PASS beside an older edition everything is as before')}
 process.exit(0)
})().catch(e=>{console.error(e);process.exit(1)});
