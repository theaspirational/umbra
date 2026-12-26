// SPDX-License-Identifier: MPL-2.0
// Waves on the planet: when one sets out, what each team of familiars does about
// it, what the planet can lose and what it never loses.
//   python3 cljs.py tests && node tests/defence.cjs .dev/tests.html
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2];
const shelf=()=>{const m=new Map;return{m,get length(){return m.size},key:i=>[...m.keys()][i],getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
const fixed=roll=>{const maths=Object.create(Math);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];maths.random=()=>roll;return maths};
function start(roll=.5,disk=shelf()){
 const g=load(file,null,'https://pilot.example/',{localStorage:disk,performance:{now:()=>1e4},Math:fixed(roll)});
 g('W=393;H=780;centX=196;centY=437;scale=viewScale=.6;online=false;canvas.setPointerCapture=()=>{};settle()');
 // A planet with so many familiars and so much light, and nothing around it that would come home by itself.
 g(`globalThis.makeHome=(crew,light,trips=9,met=5)=>{const n=Object.values(crew).reduce((a,b)=>a+b,0)-1;home.used=n;home.shown=8.75*n+.75*n*(n-1);home.trips=trips;home.fends=met;home.held=0;home.crew=crew;shards=light;
  belts.set(home.n,Object.assign([],{h:habitat(home.n)}));drops.length=0;hunters.length=0;wave=null;invaders=[];enterHome()}`);
 g(`globalThis.askWave=(o={},keep={},trips=9)=>decide(['arrival',{light:90,chance:.5,luck:.1,peace:1e6,...o}],['keep',{light:500,crew:12,waves:5,...keep}],['pilot',{load:0,sunlight:0,health:1,armour:0,trips}])['wave-comes']?.[0]`);
 g(`globalThis.nextWave=(o={},keep={})=>askWave({chance:0,...o},{crew:crewTotal(),light:shards,waves:3,...keep})`);
 g(`globalThis.goFar=far=>{port=0;const p=away();me.x=p.x+far;me.y=p.y;me.vx=me.vy=0;target=null}`);
 g(`globalThis.runWave=(s,each)=>{for(let i=0;i<s*30&&wave;i++){age+=1/30;defend(1/30);chores(1/30);each&&each()}}`);
 return g
}
const fly=(g,s)=>g(`for(let i=0;i<${s*90};i++)flight(1/90)`);
const team=(guard,courier=0,lamplighter=0,gardener=0,weaver=0)=>JSON.stringify({guard,courier,lamplighter,gardener,weaver});

// ---------- when a wave sets out ----------
const r=start();
assert(!r('askWave({},{},3)'),'not before four loads came home');
assert(!r('askWave({},{crew:2})')&&!r('askWave({},{light:29})'),'not to a planet with two familiars or next to no light');
assert(!r('askWave({peace:99})'),'not right after another one');
assert(r('askWave({chance:.999},{waves:0})'),'the first one is certain');
assert(!r('askWave({chance:.999},{waves:0},3)')&&!r('askWave({chance:.999,peace:5},{waves:0})'));
const odds=load=>{let lo=0,hi=1;for(let i=0;i<20;i++){const m=(lo+hi)/2;r(`askWave({chance:${m},light:${load}})`)?lo=m:hi=m}return lo};
assert(Math.abs(odds(0)-.3)<1e-3&&Math.abs(odds(200)-.6)<1e-3&&Math.abs(odds(5000)-.75)<1e-3,'a bigger load is seen from further away');
// What it is made of: rocks at first, then also sippers and shellbacks, more and tougher ones for a bigger team.
const made=(luck,keep)=>r(`askWave({chance:0,luck:${luck}},${JSON.stringify(keep)})`);
assert.deepEqual([made(.9,{waves:0}).rocks,made(.9,{waves:0}).sippers,made(.9,{waves:1}).sippers],[3,0,0]);
assert(made(.1,{}).sippers===0&&made(.5,{}).rocks===0&&made(.5,{}).sippers===4&&made(.9,{}).rocks===3&&made(.9,{}).sippers===2);
let was=made(.1,{crew:3});
for(let crew=4;crew<=61;crew++){const w=made(.1,{crew});const all=w=>w.rocks+2*w.shells;assert(all(w)>=all(was)&&w['rock-hits']>=was['rock-hits']&&all(w)<=16&&w.shells===Math.floor(all(w)/4)&&w['shell-hits']>=2);was=w}
assert(was.rocks===8&&was.shells===4&&made(.1,{waves:3,crew:61}).shells===0&&was['rock-hits']>20);
// All of them together can knock loose a small part of the light, and never more than the limit.
for(const light of [30,100,500,2000,9e4])for(const luck of [.1,.5,.9]){
 const w=made(luck,{light}),all=(w.rocks+2*w.shells+1.5*w.sippers)*w.stake;
 assert(all<=Math.max(1.1*Math.min(120,.08*light),w.rocks+2*w.shells+1.5*w.sippers),'at stake '+all+' of '+light)
}
console.log('PASS a wave sets out for light that came home: never to a newcomer, never two in a row, more for a bigger team');

// ---------- every team has its part ----------
for(const job of ['courier','lamplighter','gardener','weaver']){
 let last=0;for(let n=1;n<=61;n++){const p=r(`decide(['team',{job:'${job}',size:${n}}]).stand[0].power`);assert(p>last);last=p}
 assert(r(`decide(['team',{job:'${job}',size:0}]).stand[0].power`)===0)
}
assert(r(`decide(['team',{job:'lamplighter',size:61}]).stand[0].power`)<.6&&r(`decide(['team',{job:'gardener',size:61}]).stand[0].power`)<.6,'nothing is slowed or held altogether');
const lands=(kind,veil,light,held=0)=>JSON.parse(r(`JSON.stringify(decide(['lands',{kind:'${kind}',stake:10,veil:${veil}}],['keep',{light:${light},crew:12,waves:5}],['stand',{job:'gardener',power:${held}}]))`));
assert.deepEqual(lands('rock',2,500),{'veil-holds':[{left:1}]});
assert.deepEqual(lands('rock',0,500),{'light-falls':[{light:10}]});
assert.deepEqual(lands('rock',0,500,.5),{'light-falls':[{light:5}]});
assert.deepEqual(lands('rock',0,4),{'light-falls':[{light:4}]});
assert.deepEqual(lands('rock',0,0),{});assert.deepEqual(lands('shell',0,500),{'light-falls':[{light:20}]});assert.deepEqual(lands('shell',1,500),{'veil-holds':[{left:0}]});
assert.deepEqual(lands('sipper',0,500),{'sipper-drinks':[{light:15,seconds:6}]});
assert.deepEqual(lands('sipper',0,0),{});
assert.deepEqual(lands('sipper',1,500),{'veil-holds':[{left:0}]});

// Guards alone break a small wave, and the planet gets something for a clean watch.
const a=start();
a(`makeHome(${team(6)},400);muster(nextWave());goFar(6e4)`);
const came=a('wave.came');
assert(a('wave.n===6&&wave.came===invaders.length&&veil===0&&wave.at-age===18')&&came===5);
assert(a('invaders.every(q=>q.kind==="rock"&&ground(q)>skill("guard"))'),'the first is in reach when the warning is over, not before');
a('runWave(17)');assert(a('wave.broken===0&&shards===400'));
a('runWave(200)');
assert(a('!wave&&!invaders.length&&home.fends===6&&home.held===1')&&a('shards')===400+Math.round(came/2),'a clean watch');
assert(a('flash').startsWith('Wave 6 held'));
// The same wave and nobody to shoot: the veil takes what it can, the rest knocks light loose.
const b=start();
b(`makeHome(${team(0,0,0,0,6)},400);muster(nextWave());goFar(6e4)`);
const strands=b('veil');assert(strands===b('veilWhole()')&&strands>=2&&strands<4);
b('globalThis.loose=0;runWave(200,()=>{loose=max(loose,drops.filter(d=>d.loose).reduce((s,d)=>s+d.v,0))})');
const through=came-strands;
assert(b(`!wave&&home.fends===6&&home.held===0&&loose>0`));
assert.equal(b('shards'),400-through*Math.round(b("nextWave({},{light:400}).stake")),'each rock past the veil takes its part, and nobody fetched it');
assert(b('flash').includes(through+' got through')&&b('flash').includes('light lost'));
// Gardeners hold a part of each blow, couriers bring back what is loose.
const lost=crew=>{const g=start();g(`makeHome(${crew},400);muster(nextWave());goFar(6e4);runWave(200)`);return 400-g('shards')};
const bare=lost(team(0,0,6,0,0)),held=lost(team(0,0,0,6,0)),fetched=lost(team(0,6,0,0,0));
assert(bare>held&&held>0&&fetched<held&&fetched>0&&bare<=.08*400+4,`lost: nobody ${bare}, gardeners ${held}, couriers ${fetched}`);
// Lamplighters slow them down in their light, so the guards have more time.
const leaks=lamps=>{const g=start();g(`makeHome(${team(6,0,24)},400);home.crew.lamplighter=${lamps};muster(nextWave());goFar(6e4);globalThis.past=0;runWave(300,()=>{if(wave)past=wave.through})`);return g('past')};
const dim=leaks(0),lit=leaks(24);
assert(dim>lit&&dim>2,`past six guards: ${dim} in the dark, ${lit} in the light of the lamps`);
console.log('PASS guards shoot, the veil takes hits, gardeners hold light, couriers fetch it, lamps slow the wave down');

// ---------- sippers ----------
const m=start();
m(`makeHome(${team(0,0,0,6,0)},400);muster(nextWave({luck:.5}));goFar(6e4)`);
assert(m('invaders.length===3&&invaders.every(q=>q.kind==="sipper")'));
m('globalThis.sat=0;runWave(300,()=>{sat=max(sat,invaders.filter(q=>q.state===1).length)})');
assert(m('!wave&&sat>0&&shards<400&&shards>=400-.08*400*1.6'),'they drink and fly off with it');
// A sipper that is beaten gives back what it drank.
const n=start();
n(`makeHome(${team(0,0,0,6,0)},400);muster(nextWave({luck:.5}));goFar(6e4)`);
n('runWave(300,()=>{for(const q of invaders)if(q.loot>=2&&q.state===1){while(invaders.includes(q))hurt(q,1,null,null,"dart")}})');
assert(n('!wave')&&n('shards')<400);
const o=start();
o(`makeHome(${team(0,6)},400);muster(nextWave({luck:.5}));goFar(6e4)`);
o('runWave(300,()=>{for(const q of invaders)if(q.loot>=2){while(invaders.includes(q))hurt(q,1,null,null,"dart")}})');
assert(o('!wave&&shards>400'),'with couriers all of it comes home, and a little more');
console.log('PASS sippers drink the light of the planet and give it back when they are beaten');

// ---------- the spirit ----------
// Its companion strikes what comes near, and loose light that it touches flies home, not into the tail.
const s=start();
s(`makeHome(${team(0,0,0,3,0)},400);muster(nextWave());goFar(400)`);
s(`runWave(120,()=>{const q=invaders[0];if(q){const p=spotOf(q);me.x=p.x+90;me.y=p.y}else{const d=drops.find(d=>d.loose&&!d.fetched);if(d){me.x=d.x;me.y=d.y}}})`);
assert(s('!wave&&home.held===1&&cargo===0&&shards>400'),'the spirit alone held it');
// Guards that fly along with the spirit shoot near it.
const e=start();
e(`makeHome(${team(10)},400);goFar(3e4);muster(nextWave({},{crew:3}));globalThis.hits=0`);
assert(e('escortSize()===2'));
e(`runWave(60,()=>{const q=invaders[0];if(q){q.d=radius()+5e3;const p=spotOf(q);me.x=p.x+300;me.y=p.y}hits=max(hits,bolts.length)})`);
assert(e('hits>0&&(!wave||wave.broken===wave.came)'));
// In flight the whole thing runs by itself, and what was at home but the light is as it was.
const f=start();
f(`makeHome(${team(1,1,1,1,1)},90,9,0);home.arm=2;home.spent=340`);fly(f,20); // what was spent counts for its size too: let it grow first
const before=f('JSON.stringify([home.arm,home.spent,home.crew])'),size=f('[home.used,radius()]');
f('goFar(200);cargo=40;moved=true;steerTo(mooring())');fly(f,6);
assert(f('home.trips===10&&shards===130&&wave&&wave.n===1&&invaders.length===3'),'the first wave follows the first load of a planet that is worth it');
assert(f('flash').startsWith('Rocks are heading'));
fly(f,3);assert(f('port===home.n&&depth===0'));
fly(f,12);assert(f('depth>.3&&wave.shown&&byPlanet()'),'the view opens when they are near');
assert(f('waveLine()').startsWith('Wave 1'));
fly(f,60);
assert(f('!wave&&depth===0&&home.fends===1&&shards>=130'));
assert.equal(f('JSON.stringify([home.arm,home.spent,home.crew])'),before,'a wave touches nothing but the light');
assert(f(`home.used>=${size[0]}&&radius()>=${size[1]}`),'and the planet never shrinks');
f('cargo=30;goFar(200);steerTo(mooring())');fly(f,6);
assert(f('home.trips===11&&!wave'),'and then there is peace for a while');
console.log('PASS the spirit and its escort help, the view opens for the fight, and a wave touches only light');

// ---------- what is kept, and what ends a wave ----------
const k=start();
assert.deepEqual(JSON.parse(k('JSON.stringify(["fends","held"].map(f=>planetOf({n:home.n,fends:7,held:9})[f]))')),[7,7]);
assert.deepEqual(JSON.parse(k('JSON.stringify(["fends","held"].map(f=>planetOf({n:home.n,fends:"x",held:-3})[f]))')),[0,0]);
assert(k('planetOf({n:home.n}).fends===0'),'a planet of an older version has met none');
const disk=shelf(),p=start(.5,disk);
p(`makeHome(${team(6)},400);muster(nextWave());goFar(6e4);runWave(200);saveHome()`);
const q=start(.5,disk);assert(q('home.fends===6&&home.held===1&&shards===403'));
// A newcomer never sees one, however the dice fall.
const c=start(0);
c(`makeHome(${team(1)},0,0,0)`);
for(let i=0;i<3;i++){c('goFar(200);cargo=40;moved=true;steerTo(mooring())');fly(c,6);assert(c(`home.trips===${i+1}&&!wave`))}
// Another planet of the same person becomes home: the wave stays behind.
const t=start();
t(`makeHome(${team(0,3)},400);muster(nextWave());const other=newPlanet('Second');become(other,{chosen:true})`);
assert(t('!wave&&!invaders.length&&veil===0'));
fly(t,3);
console.log('PASS waves are counted with the planet, a newcomer sees none, and none follows to another planet');
