// SPDX-License-Identifier: MPL-2.0
// Computer pilots after the same light: who gets a rich place, what they leave
// alone, when they fly home, and how all of them make room for people.
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2];
const mulberry=a=>()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
function start(seed=1){
 const maths=Object.create(Math),dice=mulberry(seed);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];maths.random=dice;
 const g=load(file,null,'https://pilot.example/',{Math:maths,performance:{now:()=>1e4},crypto:{getRandomValues:a=>{for(let i=0;i<a.length;i++)a[i]=dice()*4294967296;return a}}});
 g('W=800;H=600;centX=400;centY=339;scale=viewScale=1;online=false;settle()');return g
}
const fly=(g,s,hook='')=>g(`for(let i=0;i<${s*90};i++){hunters=[];flight(1/90);${hook}}`);
const out=(g,x,y,trips=9)=>g(`sector(tile(${x},${y}));resetFlight(0,0);port=0;moved=true;wokeAt=-99;home.trips=${trips};hunters=[]`);
const g=start(),ask=(facts,here=0,people=0,more=[])=>g('decide(...'+JSON.stringify([['field',{seconds:1,chance:0,luck:0,gatherers:here,rich:0,people,...facts}],...more])+')');
const pilot=(trips=9)=>['pilot',{load:30,sunlight:0,health:1,armour:0,trips}],place=(sun,home=5,of=0,far=0)=>['place',{sun,home,surface:9e3,of,out:far}];
const comes=(...a)=>!!ask(...a)['gatherer-comes'],ripens=(...a)=>!!ask(...a)['place-ripens'];

// Calm where it should be calm.
assert(comes({},0,0,[pilot(),place(.5)])&&ripens({},0,0,[pilot(),place(.5)]));
for(const trips of [0,1,2,3])assert(!comes({},0,0,[pilot(trips),place(.5)])&&!ripens({},0,0,[pilot(trips),place(.5)]),'a new player is alone');
assert(!comes({},0,0,[pilot(),place(.8,.9)])&&!ripens({},0,0,[pilot(),place(.5,.9)]),'nobody comes close to a home');
assert(!ripens({},0,0,[pilot(),place(.85)])&&comes({},0,0,[pilot(),place(.85)])&&!comes({},1,0,[pilot(),place(.85)]),'one at most on the rim, and no race');
assert(!comes({},0,0,[pilot(),place(.2)])&&!comes({},3,0,[pilot(),place(.5)])&&!comes({},0,0,[pilot(),place(1.1,9,0,900)]));
for(const [of,yes] of [[1,true],[2,false],[3,false]])assert.equal(comes({},0,0,[pilot(),place(.5,9,of)]),yes,'only where nothing else decides');
const often=sun=>{let n=0;for(let i=0;i<4000;i++)n+=comes({chance:i/4000},0,0,[pilot(),place(sun)]);return n/4000};
assert(often(.85)<.01&&often(.5)>.03,'seldom on the rim');

// They work, their tail grows, a little stays behind, and none of it is yours.
let a=start(4);out(a,-4,3);a('cargo=50;gatherer({speed:330});gatherers[0].x=me.x+500;gatherers[0].y=me.y;globalThis.leap=0');
a('lookOver=()=>{}');
fly(a,40,'{const q=gatherers[0];if(q){const d=hypot(q.x-(globalThis.px??q.x),q.y-(globalThis.py??q.y));leap=max(leap,d);px=q.x;py=q.y}}');
assert(a('gatherers.length&&gatherers[0].load>=10'),'it gathers');
assert(a('leap')<330/90*1.05,'and flies smoothly');
assert(a('cargo>=50'),'it never takes light you carry');
assert(a('drops.length>0||cargo>50'),'something stays behind');
// The same square, watched from the next one: they come along like everything else.
const spot=a('gatherers[0].x+gx(stage)*span');a('me.x+=span;crossTile()');assert(Math.abs(a('gatherers[0].x+gx(stage)*span')-spot)<1e-6);
// It keeps away from what lies around you.
a=start(5);out(a,-4,3);a('lookOver=()=>{};gatherer({speed:330});gatherers[0].x=me.x+200;gatherers[0].y=me.y');
fly(a,25,'if(gatherers[0].goal)globalThis.least=min(globalThis.least??1e9,distance(spotHere(gatherers[0].goal),me))');assert(a('least')>300);

// A rich place: known to gatherers first, three times the light, and gone once it is empty.
const race=(seed,rivals,mine)=>{const r=start(seed);out(r,-4,3);r(`lookOver=()=>{};for(let i=0;i<${rivals};i++){gatherer({speed:330});gatherers[i].x=me.x+900;gatherers[i].y=me.y+i*300}for(let i=0;i<40&&!bounty;i++)ripen({size:6,times:3,buds:4,lasts:40})`);
 assert(r('bounty&&bounty.list.length>=5'));return r};
let r=race(6,2);
assert(r('timesOf(bounty.list[0])===1'));r('globalThis.gem=bounty.list[0];globalThis.usual=leftBy("creature",1,gem).pieces');
fly(r,3);assert(r('bounty&&age<bounty.ripe&&!bounty.theirs'),'they wait until it is ripe');
fly(r,1.2);assert(r('timesOf(bounty.list[0])===3'));assert(r('leftBy("creature",1,bounty.list[0]).pieces')===3*r('usual'));
assert(r('bountyLeft()')>=30&&r('bountyLeft()')<140);
r('globalThis.kept=bounty');fly(r,39);
assert(r('!bounty&&kept.theirs>=20&&!kept.mine&&gatherers.reduce((s,g)=>s+g.load,0)>=.7*kept.theirs'),'left alone, they take all of it');
assert(r('timesOf(gem)===1&&gem.worth==null'),'and what grows back is as usual');
// Nobody else there: all of it is yours, and it ends after a while.
r=race(7,0);r('kept=bounty;boostFinger=1');
fly(r,35,'if(bounty&&bounty.list[0]){const q=bounty.list.map(spotHere).sort((a,b)=>distance(a,me)-distance(b,me))[0];steerTo(q)}');
assert(r('kept.mine>=20&&!kept.theirs&&cargo>=20'),'race and take it');
r=race(8,0);r('brakeFlight()');fly(r,46);assert(r('!bounty'));
// A place never ripens past your own heat line, at home or in a sun.
for(let i=0;i<30;i++){const q=start(20+i);out(q,-4+i%3,2+i%2);q('lookOver=()=>{};ripen({size:6,times:3,buds:4,lasts:40})');
 assert(q('!bounty||!tooNearSun(spotHere(bounty).x,spotHere(bounty).y,limits[home.arm]-.03)&&bounty.n!==home.n'))}

// Full, tired, at your home, or among people: they fly off, and nobody hangs around.
const leaves=(who,people=0,home=5)=>(ask({},0,people,[pilot(),place(.5,home),...who.map((o,id)=>['gatherer',{id,gap:500,age:9,load:5,...o}])])['gatherer-leaves']||[]).map(l=>l.id+l.why).sort().join();
assert.equal(leaves([{},{},{}]),'');assert.equal(leaves([{load:60},{age:151},{gap:3700}]),'0full,1tired,2tired');
assert.equal(leaves([{},{}],0,1),'0home,1home');
assert.equal(leaves([{},{},{}],1),'1people,2people');assert.equal(leaves([{},{},{}],2),'0people,1people,2people');
assert(comes({},0,1,[pilot(),place(.5)])&&!comes({},1,1,[pilot(),place(.5)])&&!comes({},0,2,[pilot(),place(.5)]));

// Raiders give way to people too, but the road stays a road.
const raided=people=>{let n=0;for(let i=0;i<4000;i++)n+=!!g('decide(...'+JSON.stringify([['road',{seconds:1,chance:i/4e4,raiders:0,people}],['pilot',{load:90,trips:3}],place(.5),['skill',{job:'lamplighter',power:0}]])+')')['raider-comes'];return n};
const alone=raided(0);assert(alone>200);
for(const [n,part] of [[1,.5],[2,.25],[3,.2],[9,.2]])assert(Math.abs(raided(n)/alone-part)<.02,n+' people');
// What counts as a person near you: seen, awake, within five kilometres.
a=start(9);out(a,-4,3);
a('globalThis.addPilot=(id,dx,away)=>pilots.set(id,{id,x:gX()+dx,y:gY(),away,sky:0,heard:now(),tX:gX()+dx,tY:gY(),vx:0,vy:0})');
a('addPilot(1,900);addPilot(2,4900);addPilot(3,5200);addPilot(4,100,true)');assert.equal(a('peopleNear()'),2);
a('for(let i=0;i<3;i++)gatherer({speed:330})');fly(a,4);assert(a('gatherers.every(g=>g.off!=null)')&&a('flash').startsWith('People are near'));
fly(a,25);assert(a('gatherers.length')===0,'they are gone');
// A tap on one flies along with it, until it is gone.
a=start(10);out(a,-4,3);a('lookOver=()=>{};gatherer({speed:330});followGatherer(gatherers[0])');fly(a,2,'boostFinger=1');fly(a,12,'boostFinger=me.energy>.3?1:null');assert(a('homing&&distance(me,gatherers[0])<700'));
a('gatherers=[]');fly(a,.1);assert(a('!homing'));
// Every way of ending a flight ends the race.
a=race(11,2);a('enterHome()');assert(a('!bounty&&!gatherers.length'));
console.log('PASS gatherers: calm rim, a race for rich places, room for people, raiders that give way')
