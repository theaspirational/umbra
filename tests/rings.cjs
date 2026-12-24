// SPDX-License-Identifier: MPL-2.0
// Plays the packaged game in a VM: the trip out, the load, the way home.
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2],before=process.argv[3];
let stamp=10000;
const shelf=()=>{const m=new Map;return{m,get length(){return m.size},key:i=>[...m.keys()][i],getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
function start(localStorage=shelf(),path=file,extras={}){
 const g=load(path,null,'https://pilot.example/',{localStorage,performance:{now:()=>stamp},...extras});
 g('W=800;H=600;centX=400;centY=339;scale=viewScale=1;canvas.setPointerCapture=()=>{}');
 return g
}
const fly=(g,s)=>g(`for(let i=0;i<${s*90};i++)flight(1/90)`);

// The map: one disc of squares around a sun, each with a name and a gate.
const g=start();
assert(g(`(()=>{
 const all=Array.from({length:cols*rows},(_,i)=>i+1),disc=all.filter(inside);
 return disc.length===233&&new Set(disc.map(titleOf)).size===disc.length&&
  all.every(n=>tile(gx(n),gy(n))===n&&zone(n)!==zone(tile(gx(n)+1,gy(n)))&&zone(n)!==zone(tile(gx(n),gy(n)+1)))
})()`));
assert(g('Object.keys(atlas).every(n=>inside(+n)&&+n!==1)'));
assert(g('[...Array(60)].every(()=>{home.n=0;settle();let d=hypot(gx(home.n),gy(home.n));return zone(home.n)===0&&d>=6.6&&d<=8.2&&ringOf(deepOf(home.n))===0})'));
console.log('PASS 233 named squares, landmarks and a home on the quiet rim');

// Light counts only once it is home.
const disk=shelf(),a=start(disk);
a('settle()');fly(a,3);
assert(a('port===home.n&&shards===0&&cargo===0'));
// Rocks close to the planet would deliver themselves, so pick one further out.
a('steerTo(belt(stage).filter(q=>q.hp&&distance(q,planetAt(stage))>420).sort((p,q)=>distance(p,me)-distance(q,me))[0])');
for(let i=0;i<40&&a('cargo')<4;i++)fly(a,1);
const load0=a('cargo');
assert(load0>=4&&a('shards')===0,'a load is not a balance');
a('brakeFlight();openGate()');assert(a("visible===''"),'gates stay shut under load');
a('saveHome()');
const again=start(disk);again('settle()');
assert(again('cargo')===load0&&again('stage')===a('stage')&&again('home.n')===a('home.n'));
a('goHome()');for(let i=0;i<60&&a('cargo');i++)fly(a,1);
assert(a('cargo===0&&home.trips===1')&&a('shards')>=load0);
a('steerTo(mooring())');fly(a,8);
const kept=a('shards');
a('home.shown=8;growAt(0)');assert(!a('home.grown[0]'));
a('home.shown=9;growAt(0)');
assert(a('home.grown[0].l===1&&Object.keys(titles).length===15')&&a('shards')===kept,'growth is free');
console.log('PASS load, closed gate, resumed flight, delivery and growth');

// Raiders take a part of the load, never the light at home.
// A maths library that never rolls low keeps other raiders away.
const calm=Object.create(Math,{random:{value:()=>.999}});
for(const name of Object.getOwnPropertyNames(Math))if(name!=='random')calm[name]=Math[name];
const r=start(shelf(),file,{Math:calm});
r('settle();home.trips=1;shards=50;sector(tile(-4,3));resetFlight(0,0);port=0;moved=true;cargo=100;rare=40;belts.set(stage,Object.assign([],{h:habitat(stage)}));raider();hunters[0].x=me.x+60;hunters[0].y=me.y;hunters[0].hp=99');
fly(r,.4);
assert(r('cargo===65&&hunters[0].loot===35&&rare===26&&shards===50'));
r('hunters[0].hp=1;hunters[0].x=me.x+40;hunters[0].y=me.y;nextFire=0');fly(r,5);
assert(r('!hunters.length&&cargo>=100'),'beaten raiders drop what they took');
assert(r('peril(.2)===0&&peril(.5)>peril(.9)&&peril(1)<.005'));
console.log('PASS raiders, stolen share and recovery');

// Heat asks for armour, and burning out costs only the load.
const s=start();
assert(s('limits.every((x,i)=>burn(x+.001,i)===0&&burn(x-.01,i)>0&&(!i||x<limits[i-1]))'));
s('settle();home.trips=1;shards=99;port=home.n;forge()');
assert(s('home.arm===1&&shards===19&&wealth()===99'));
s('forge()');assert(s('home.arm===1&&shards===19'));
s('sector(tile(1,1));resetFlight(0,0);port=0;cargo=90');
for(let i=0;i<60&&s('stage!==home.n');i++)fly(s,1);
assert(s('stage===home.n&&cargo===0&&shards===19&&home.arm===1&&vital>.99'));
s('sector(1);resetFlight(0,900);home.arm=4;vital=1');fly(s,.1);
assert(s('hypot(gx(stage)*span+me.x,gy(stage)*span+me.y)>=sunR'));
s('sector(tile(8,3));resetFlight(1500,0);heading={x:1,y:0}');fly(s,30);
assert(s('hypot(gx(stage)*span+me.x,gy(stage)*span+me.y)<=(rim+.11)*span'));
console.log('PASS heat, armour, burnout, the sun and the edge');

// Gates check the address and the heat behind it.
const t=start();
t('sector(tile(6,2));resetFlight(0,0);globalThis.door=waygate(stage);resetFlight(door.x+270,door.y);point(sx(door.x),sy(door.y))');
assert(t('visible==="gate"&&$("gateCode").textContent===gateCode(stage)'));
const dial=v=>t('$("gateDest").value='+JSON.stringify(v)+';$("gateForm").onsubmit({preventDefault(){}})');
for(const v of ['0','121','99999','1e03','0000','3.10','0001','9999',t('gateCode(stage)'),t('gateCode(tile(9,9))')]){
 dial(v);assert(t('visible==="gate"&&!target&&!pendingGate&&$("gateError").textContent'),v)
}
dial(t('gateCode(tile(1,0))'));assert(t('$("gateError").textContent').startsWith('Too hot'));
dial(t('gateCode(tile(-6,2))'));assert(t('pendingGate&&target&&!visible'));
t('point(540,310)');assert(t('!pendingGate'),'a tap cancels the approach');
t('openGate();travel(tile(-6,2))');for(let i=0;i<9&&t('stage!==tile(-6,2)');i++)fly(t,1);
assert(t('stage===tile(-6,2)&&!target&&atGate()'));
console.log('PASS gate addresses, heat check, cancel and arrival');

// Tap, double tap, pinch, wheel and Find me.
const f=start();
f('sector(tile(-6,2));resetFlight(0,0);belts.set(stage,Object.assign([],{h:habitat(stage)}));aim(623,339);flight(.1)');
assert(f('target.x===223&&!heading'));
stamp+=182;f('aim(621,341)');fly(f,10.2);
assert(f('heading&&!target&&stage===tile(-5,2)&&me.vx>240'));
f('brakeFlight()');stamp+=9000;
f('function touch(id,x,fn,y=300){fn({type:"pointerup",pointerId:id,clientX:x,clientY:y,button:0})}');
f('for(let i=0;i<4;i++){touch(1,20,startTouch);touch(2,780,startTouch);touch(1,360,moveTouch);touch(2,440,moveTouch);touch(1,360,endTouch);touch(2,440,endTouch)}');fly(f,3);
assert(f('!target&&!heading&&map&&depth===deepest()&&abs(viewScale-whole())<.00001'));
f('homeView()');fly(f,3);
assert(f('abs(viewScale-scale)<.001&&depth===0&&hypot(cx-me.x,cy-me.y)<1'));
f('touch(1,312,startTouch);endTouch({pointerId:1,type:"pointercancel"})');assert(f('!target&&!touches.size'));
f('canvas.onwheel({preventDefault(){},deltaY:100,clientX:194,clientY:414})');assert(f('depth>0&&!target'));
console.log('PASS tap, cruise, pinch, Find me and wheel');

// One relic per square, kept as a moon.
const k=start(disk);
k('sector(tile(-6,2));artifact=relic(stage);resetFlight(artifact.x+155,artifact.y);steerTo(artifact)');fly(k,3);
assert(k('archive.size===1&&!findable()&&experience===points[artifact.grade]'));
k('salvage()');assert.equal(k('archive.size'),1);
assert.equal(start(disk)('archive.size'),1);
console.log('PASS relics');

// The 3.4 universe is filed under another name and stays as it was.
const shared=shelf(),old=start(shared,before);
old('openMemory();online=false;resetFlight(0,0);remember(2);saveLocal("relics",JSON.stringify([...archive]));saveLocal("shards","77");absorb(9999,new Uint8Array(512).fill(3))');
const saved=JSON.stringify([...shared.m]);
const now=start(shared);
now('openMemory();settle();shards=5;saveLocal("shards","5");remember(5);saveLocal("relics","[5]");absorb(5,new Uint8Array(512).fill(1));saveHome()');
assert(now('archive.size===1&&totalStars===512'));
assert.equal(JSON.stringify([...shared.m].filter(([key])=>!key.startsWith(now('root')))),saved);
const back=start(shared,before);back('openMemory()');
assert(back('archive.has(2)&&shards===77&&litCount.get(9999)===1024')&&now('memKey')!==back('memKey'));
console.log('PASS 3.4 relics, shards and stars untouched');
