// SPDX-License-Identifier: MPL-2.0
// The enemies of a wave: how each one strikes, where it is soft, and that nothing hurts a butterfly.
//   python3 cljs.py tests && node tests/foes.cjs .dev/tests.html
const load=require('./compat.cjs'),net=require('./net.cjs'),assert=require('node:assert/strict');
const file=process.argv[2];
const mulberry=a=>()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
function start(seed=1,crew={guard:0,courier:9,lamplighter:0,gardener:0,weaver:0}){
 const maths=Object.create(Math),dice=mulberry(seed);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];maths.random=dice;
 const g=load(file,null,'https://pilot.example/',{localStorage:net.disk(),performance:{now:()=>1e4},Math:maths});
 g('W=393;H=780;centX=196;centY=437;scale=viewScale=.6;online=false;canvas.setPointerCapture=()=>{};settle()');
 g(`{const crew=${JSON.stringify(crew)},n=Object.values(crew).reduce((a,b)=>a+b,0)-1;home.used=n;home.shown=8.75*n+.75*n*(n-1);home.trips=9;home.fends=5;home.crew=crew;shards=500;belts.set(home.n,Object.assign([],{h:habitat(home.n)}));drops.length=0;hunters.length=0;enterHome()}`);
 // A quiet battlefield: the strength is Storm, nobody is there but whom the test puts there, and the spirit is where the test says.
 g(`callWave(3);wave.next=1e9;wave.dive=1e9;globalThis.clear=()=>{invaders=[];wave.flights=[];darts.length=0;embers.length=0;wave.gap=1e9}`);g('clear()');
 g(`globalThis.serialNo=0;globalThis.put=(kind,x,y,hp=30,more={})=>{const q={kind,x,y,a:atan2(y,x),d:hypot(x,y),vx:0,vy:0,hp,cap:hp,i:2*++serialNo,state:0,t:0,spin:0,sway:0,speed:foeOf(kind).speed,slow:0,hit:-9,loot:0,next:age+1e9,called:true,far:false,to:hypot(x,y),s:1,...more};if(kind==='thicket')q.knots=[hp/3,hp/3,hp/3];invaders.push(q);return q}`);
 g(`globalThis.at=(x,y)=>{const p=away();port=0;target=null;me.x=p.x+x;me.y=p.y+y;me.vx=me.vy=0}`);
 g(`globalThis.run=(s,each)=>{for(let i=0;i<s*30&&wave;i++){age+=1/30;wave.next=wave.gap=1e9;defend(1/30);each&&each()}}`);
 g('globalThis.kills=[];onBreak=(q,how)=>kills.push([q.kind,how,!!q.weakly])');
 g('at(9e3,9e3)');return g}
const J=(g,s)=>JSON.parse(g(`JSON.stringify(${s})`)),law=g=>J(g,'law.foe');

// ---------- where each one is soft ----------
const a=start(),foes=Object.fromEntries(law(a).map(f=>[f.kind,f]));
assert.deepEqual(Object.keys(foes).sort(),['boulder','burr','butterfly','grudge','murk','rock','shell','sipper','squint','sting','thicket']);
for(const f of law(a)){assert(f.kind==='butterfly'||f.soft>=1&&f.hard>0&&f.hard<=1,'nothing is out of reach altogether: '+f.kind);assert(f.says.length<=60,f.says)}
const from=(kind,x,y,more='{}',how='dart')=>{a('clear()');return a(`bite(put('${kind}',400,0,30,${more}),${x},${y},'${how}')`)};
assert.equal(from('shell',600,0),foes.shell.soft);assert.equal(from('shell',200,0),foes.shell.hard);assert.equal(from('shell',400,200),foes.shell.hard);assert.equal(from('shell',null,null),foes.shell.hard);
assert.equal(from('squint',200,0),foes.squint.hard);assert.equal(from('squint',200,0,'{state:1}'),foes.squint.soft);assert.equal(from('squint',600,0,'{state:1}'),foes.squint.hard,'an open eye looks at the planet');
assert.equal(from('murk',200,0),foes.murk.hard);assert.equal(from('murk',200,0,'{state:1}'),foes.murk.soft);assert.equal(from('murk',200,0,'{state:3}'),foes.murk.soft);
assert.equal(from('grudge',600,0,'{vx:-100}'),foes.grudge.soft);assert.equal(from('grudge',200,0,'{vx:-100}'),foes.grudge.hard);
assert.equal(from('sipper',600,0),foes.sipper.soft);assert.equal(from('sipper',0,0),1);assert.equal(from('sipper',0,0,'{state:1}'),foes.sipper.soft,'all of it while it drinks');
for(const kind of ['boulder','thicket']){a('clear()');a(`globalThis.q=put('${kind}',400,0)`);
 const soft=[...Array(72).keys()].map(i=>a(`bite(q,400+300*cos(${i}*PI/36),300*sin(${i}*PI/36),'dart')`));
 const n=soft.filter(b=>b===foes[kind].soft).length;assert(soft.every(b=>b===foes[kind].soft||b===foes[kind].hard));
 assert(Math.abs(n-72*(kind==='thicket'?3:1)*foes[kind].wide/Math.PI)<4,kind+' is soft from '+n+' of 72 sides')}
// A burst goes through a part of a shell and finds no weak spot. A blast goes through all of it. Whatever has no name works like a dart.
assert.equal(from('shell',600,0,'{}','burst'),1);assert(Math.abs(from('shell',200,0,'{}','burst')-(foes.shell.hard+.6*(1-foes.shell.hard)))<1e-9);
assert.equal(from('shell',200,0,'{}','blast'),1);assert.equal(from('shell',600,0,'{}','nobody knows'),foes.shell.soft);
// The spirit aims at one that is soft from where it is, before a nearer shell.
a('clear();at(0,300);put("shell",60,420,1e4);globalThis.r=put("rock",-100,420,1e4);run(1)');assert(a('r.hp<1e4&&invaders[0].hp===1e4'),'the shell can wait');
a('clear();at(100,640);globalThis.s=put("shell",0,420,1e4,{speed:0});run(1)');assert(a('s.hp<1e4-1.5*lent&&s.weakly'),'from behind every dart counts twice');
console.log('PASS each kind is soft in its own place, and hard everywhere else');

// ---------- what each one does ----------
// A boulder that is struck on its crack is gone. Anywhere else it splits.
for(const crack of [true,false]){a('clear();at(9e3,9e3)');a(`{const q=put('boulder',400,0,10),b=crackOf(q)+${crack?0:'PI'};hurt(q,99,400+200*cos(b),200*sin(b),'dart')}`);assert.equal(a('invaders.length'),crack?0:2);assert(a('invaders.every(q=>q.kind==="rock")'))}
// A squint opens its eye before each sting, and only then.
{const g=start(2);g('at(9e3,9e3);clear();globalThis.q=put("squint",0,-400,1e4,{next:age+4});globalThis.notes=[];run(9,()=>notes.push([q.state,invaders.length]))');
 const log=J(g,'notes'),shut=log.findIndex(l=>l[1]>1);assert(shut>100&&log.slice(shut-44,shut-1).every(l=>l[0]===1)&&log[shut-50][0]===0&&log[shut][0]===0,'open for a second and a half, then the sting');
 g('clear();q=put("squint",0,-400,1e4,{next:age+4});slow(q,0,60);run(20)');assert(g('q.state===0&&invaders.length===1'),'one that is held keeps its eye shut')}
// A shellback comes slowly and strikes hard.
{const g=start(3);g('at(9e3,9e3);globalThis.h=wave.heart;put("shell",0,-300);run(20)');assert.equal(g('h-wave.heart'),foes.shell.blow);assert.equal(foes.shell.blow,3)}
// A murk clings to the planet and gnaws until light finds it.
{const g=start(4);g('at(9e3,9e3);globalThis.h=wave.heart;globalThis.q=put("murk",0,-250,9,{next:0});run(12)');const bites=g('h-wave.heart');assert(bites>=2&&bites<=4&&g('invaders.includes(q)&&q.state===2&&wave.through===1'),bites+' bites');
 g('hurt(q,9,0,0,"dart")');assert(g('invaders.includes(q)'),'in the dark hardly anything finds it');
 g('at(0,-radius()-160);run(.1)');assert.equal(g('q.state'),3,'a spirit brings light');g('run(3)');assert(g('!invaders.includes(q)'));
 g('clear();at(9e3,9e3);home.crew.lamplighter=6;q=put("murk",0,-radius()-400);run(.1)');assert.equal(g('q.state'),1,'and so do the lamps')}
// A grudge follows the spirit. Its end strikes whoever is near it, also a shell from the front.
{const g=start(5);g('at(500,0);gunner.dazed=1e9;gunner.safe=1e9;globalThis.q=put("grudge",-400,300,20);run(2,()=>at(500,0))');assert(g('q.vx>0&&invaders.includes(q)'),'it turns to the spirit');
 g('clear();q=put("grudge",400,0,20);const s=put("shell",450,60,20),r=put("rock",400,700,20),b=put("butterfly",380,30,1);hurt(q,99,0,0,"dart");0');
 assert.deepEqual(J(g,'invaders.map(q=>q.kind)'),['rock','butterfly'],'the blast takes the shell with it');
 g('clear();gunner.dazed=gunner.safe=0;at(300,0);globalThis.h=wave.heart;q=put("grudge",335,0,1e4);run(.1)');assert(g('gunner.dazed>age&&!invaders.length&&wave.heart===h'),'it ends at the spirit, and the planet is unharmed');
 g('clear();q=put("grudge",0,500,1e6);gunner.dazed=gunner.safe=1e9;run(60,()=>{const p=away();if(invaders.length){const l=hypot(q.x,q.y)||1;at(-q.y/l*600,q.x/l*600)}})');assert(g('!invaders.length&&wave.heart===h-1'),'its fuse is not endless')}
// Three knots hold a thicket. Each one that breaks makes it stand still, and the third is its end.
{const g=start(6);g('at(9e3,9e3);globalThis.q=put("thicket",0,-450,90,{next:age+3});globalThis.k=()=>[0,1,2].find(k=>q.knots[k]>0);globalThis.knock=n=>{const b=knotOf(q,k());hurt(q,n,q.x+300*cos(b),q.y+300*sin(b),"dart")}');
 g('run(4)');assert(g('invaders.some(q=>q.kind==="burr")'),'burrs grow in it');
 g('knock(30)');assert(g('q.knots.filter(h=>h>0).length===2&&paceOf(q)===0&&invaders.includes(q)'));g('knock(30)');assert(g('invaders.includes(q)'));g('knock(30)');assert(g('!invaders.includes(q)'))}
// Burrs that dive and stings still find a spirit in their way.
{const g=start(7);g('at(0,-300);put("sting",0,-318,1);run(.1)');assert(g('gunner.dazed>age'))}
console.log('PASS boulders split, squints aim, shellbacks push, murks gnaw, grudges hunt, and a thicket has three knots');

// ---------- butterflies ----------
{const g=start(8,{guard:9,courier:0,lamplighter:0,gardener:0,weaver:0});g('wave.heart=home.siege.h=5;at(0,-300);globalThis.b=put("butterfly",0,-200,1,{d:200,a:-PI/2,u:-200});gunner.charge=99;wantsBurst=true;globalThis.shot=0;run(1.2,()=>{shot+=bolts.length;chores(1/30);b.hp=min(b.hp,b.hp)})');
 assert(g('b.hp===1&&shot===0&&!darts.length'),'nobody shoots at one');g('for(const how of ["dart","bolt","burst","blast","touch","rocket"])hurt(b,1e9,0,0,how);slow(b,0,9)');assert(g('b.hp===1&&invaders.includes(b)&&paceOf(b)===1&&!kills.length'));
 g('clear();b=put("butterfly",0,-300,1,{d:300,a:-PI/2,u:-40});boons.fan=boons.hush=0;at(0,-300);run(1.5,()=>at(b.x,b.y))');
 assert(g('b.state===1&&(boons.fan>age||boons.hush>age||wave.heart===8)'),'it gives its gift to whoever comes');g('globalThis.was=[boons.fan,boons.hush,wave.heart]+"";run(1,()=>at(b.x,b.y))');assert(g('was===[boons.fan,boons.hush,wave.heart]+""'),'once');
 g('run(12,()=>at(9e3,9e3))');assert(g('!invaders.length&&!wave.broken&&!wave.through'),'and flies on');
 // One more kindness: they come to a planet that was held.
 g('home.siege.k=4;clear();wave.gap=0;wave.round=4;defend(1/30)');assert(g('!wave&&dancing>age'))}
console.log('PASS nothing hurts a butterfly, and it brings a gift');

// ---------- what others can hang on ----------
{const g=start(9);g(`put('rock',300,0,5);hurt(invaders[0],2,0,0,'dart');hurt(invaders[0],9,0,0,'rocket');put('shell',300,0,5);hurt(invaders[0],9,500,0,'dart');put('sting',300,0,1);hurt(invaders[0],9,0,0,'dart');at(9e3,9e3);put('rock',0,-90,5);run(3)`);
 assert.deepEqual(J(g,"kills"),[['rock','rocket',false],['shell','dart',true]],'each beaten one is told once, but no sting and none that lands');
 g(`clear();globalThis.q=put('rock',0,-600,5);slow(q,.5,2);slow(q,.9,9)`);assert.equal(g('paceOf(q)'),.5);g('slow(q,0,1);run(.9)');assert(g('q.d===600'),'it stands still');g('run(1)');assert(g('q.d<600'));
 // Also in the ranks: one that is held stays behind and catches up, and a rank that is held altogether stands still.
 g(`clear();{const f={a:0,o:0,s:1,d:500,to:200,all:3,left:3};wave.flights=[f];for(const col of [-1,0,1])put('burr',500,0,5,{f,row:0,col})}run(.2);globalThis.m=invaders[1];slow(m,0,1);globalThis.d1=m.d;run(.9)`);
 assert(g('abs(m.d-d1)<1&&invaders[0].d<d1-30'),'it stays behind');g('run(2.5)');assert(g('abs(m.d-invaders[0].d)<6'),'and catches up');
 g('for(const q of invaders)slow(q,0,2);d1=invaders[0].d;run(1.8)');assert(g('abs(invaders[0].d-d1)<1&&abs(wave.flights[0].d-d1)<9'),'the whole rank waits');
 // The same door in a wave that came by itself.
 g(`home.siege=null;wave=null;invaders=[];kills.length=0;muster({rocks:2,sippers:1,shells:1,'rock-hits':4,'sipper-hits':4,'shell-hits':4,stake:5,seconds:3});slow(invaders[0],0,99);globalThis.d=invaders[0].d;run(2)`);assert(g('invaders[0].d===d&&invaders[1].d<1e4'));
 g('for(const q of [...invaders])hurt(q,2,null,null,"dart");0');assert(g('kills.length===0&&invaders.length===4'));g('for(const q of [...invaders]){hurt(q,99,null,null,"blast")}0');assert(g('kills.length===4&&!invaders.length&&wave.broken===4'))}
console.log('PASS one door for all damage, one place where beaten ones are told, and one way to hold them');

// To get behind a shellback the spirit may fly out where it is dark. The planet it fights for keeps it warm, nothing else does.
{const g=start(11);const glow=fight=>g(`{const s=sunHere(),a=atan2(gy(home.n)-s.y,gx(home.n)-s.x),o=away();port=0;cargo=0;fighting=${fight};vital=1;let d=0;while(outOf(s,me.x,me.y)<900&&d<1e6){d+=200;me.x=o.x+cos(a)*d;me.y=o.y+sin(a)*d}
  if(outOf(s,me.x,me.y)<900)throw Error('never dark');for(let i=0;i<90*7;i++){age+=1/90;sunshine(1/90)}}vital`);
 assert.equal(glow(true),1);assert(glow(false)<.5)}
console.log('PASS the light of a planet keeps warm who fights for it');

// ---------- what a friend sees ----------
{const g=start(10);g(`clear();for(const k of ['rock','burr','boulder','squint','sting','thicket','butterfly','murk','sipper','shell','grudge'])put(k,300,20,30,{state:k==='murk'?3:k==='squint'?1:0});invaders[5].knots=[0,5,0]`);
 const seen=J(g,'readFrame(frame(null)).foes');assert.deepEqual(seen.map(q=>q.kind),['rock','burr','boulder','squint','sting','thicket','butterfly','murk','sipper','shell','grudge']);
 assert.deepEqual([seen[3].state,seen[7].state,seen[5].knots],[1,3,[0,1,0]]);
 // A game of 4.19 reads three bits of it, and finds one of its own for each.
 const bytes=J(g,'[...frame(null)]'),older=['rock','moth','boulder','hornet','sting','queen','comet','rock'];
 assert.deepEqual([...Array(11).keys()].map(i=>older[bytes[24+11+9*i+2]&7]),['rock','moth','boulder','hornet','sting','queen','comet','rock','moth','boulder','hornet']);
 assert.equal(bytes.length,24+11+99,'as long as it was')}
console.log('PASS a friend sees every kind, and a game of 4.19 sees one that it knows');
