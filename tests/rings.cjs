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
assert(g('[...Array(60)].every(()=>{home.n=0;settle();let d=hypot(gx(home.n),gy(home.n));return !atlas[home.n]&&d>=6&&d<=8.4&&ringOf(deepOf(home.n))===0})'));
// Room for thousands of homes, none of them on a gate, over an edge or next to nothing to gather.
assert(g('homeSquares.reduce((s,n)=>s+places(n).length,0)')>3500);
assert(g(`[...Array(300)].every(()=>{const p=newPlanet('');Object.assign(home,p);belts.clear();const q=placeOf(p),w=waygate(p.n),b=belt(p.n);
 return p.id.length===16&&abs(q.x)<=1710&&abs(q.y)<=1710&&hypot(q.x-w.x,q.y-w.y)>330&&planetAt(p.n)===q&&b.filter(r=>r.own&&r.hp>0&&abs(r.x)<2100&&abs(r.y)<2100).length===4})`));
// A planet of 4.0 to 4.5 stands where it always stood.
assert(g(`homeSquares.every(n=>{const w=waygate(n),k=2+n%3*.6,q=placeOf({n,id:'abcdefgh'+String(n).padStart(4,'0')});return q.x===round(w.x*cos(k)-w.y*sin(k))&&q.y===round(w.x*sin(k)+w.y*cos(k))})`));
console.log('PASS 233 named squares, landmarks and room for thousands of homes on the quiet rim');

// Light counts only once it is home.
let disk,a,load0;
for(;;){ // one home has a rock on its doorstep that delivers itself, so try another
 disk=shelf();a=start(disk);
 a('settle()');fly(a,3);
 if(a('cargo||home.trips'))continue;
 assert(a('port===home.n&&shards===0'));
 a('steerTo(belt(stage).filter(q=>q.hp&&distance(q,planetAt(stage))>420).sort((p,q)=>distance(p,me)-distance(q,me))[0])');
 for(let i=0;i<40&&a('cargo')<4;i++)fly(a,1);
 load0=a('cargo');if(!a('home.trips'))break
}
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

// A maths library that never rolls low keeps raiders away.
const calm=Object.create(Math,{random:{value:()=>.999}});
for(const name of Object.getOwnPropertyNames(Math))if(name!=='random')calm[name]=Math[name];
// Leaving without a word loses two seconds at most, with a load or without.
for(const load of [0,37]){
 const d=shelf(),x=start(d,file,{Math:calm});
 x(`settle();home.trips=1;shards=12;home.shown=12;sector(tile(-5,2));resetFlight(300,-200);port=0;moved=true;cargo=${load};rare=${load&&9};belts.set(stage,Object.assign([],{h:habitat(stage)}));steerTo({x:900,y:-200})`);
 fly(x,2);const at=x('me.x');fly(x,2.1);
 const y=start(d);y('settle()');
 assert(y('stage===tile(-5,2)&&!port&&shards===12')&&y('cargo')===load&&y('rare')===(load&&9));
 assert(y('me.x')>=at-1&&y('me.x')<=x('me.x')+1&&Math.abs(y('me.y')+200)<2&&y('abs(cx-me.x)<1&&!hunters.length'));
}
// A 3.x-style note without health or sunlight still opens, and so does a bad one.
const early=start(disk);early('settle()');const n0=early('home.n');
for(const [note,ok] of [['[5,tile(-5,2),10,20]','stage===tile(-5,2)&&cargo===5&&rare===0&&vital===1'],['[5,9999,0,0]','port===home.n&&cargo===0'],['0','port===home.n']]){
 early(`saveLocal('home',JSON.stringify({...home,at:${note}}))`);
 const y=start(disk);y('settle()');assert(y(ok)&&y('home.n')===n0,note)
}
early('saveHome()');
// Reopened in the worst heat, the glow holds long enough to turn back.
const hot=shelf(),h1=start(hot);
h1('settle();sector(tile(1,0));resetFlight(0,0);port=0;moved=true;cargo=50;vital=.05;saveHome()');
const h2=start(hot);h2('settle()');fly(h2,4.8);
assert(h2('stage===tile(1,0)&&cargo>=50&&vital>=.6'));
console.log('PASS the flight goes on where it stopped');

// Raiders take a part of the load, never the light at home.
const r=start(shelf(),file,{Math:calm});
r('settle();home.trips=1;shards=50;sector(tile(-4,3));resetFlight(0,0);port=0;moved=true;cargo=100;rare=40;belts.set(stage,Object.assign([],{h:habitat(stage)}));raider({strength:8,speed:400});hunters[0].x=me.x+60;hunters[0].y=me.y;hunters[0].hp=99');
fly(r,.4);
assert(r('cargo===65&&hunters[0].loot===35&&rare===26&&shards===50'));
r('hunters[0].hp=1;hunters[0].x=me.x+40;hunters[0].y=me.y;nextFire=0');fly(r,5);
assert(r('!hunters.length&&cargo>=100'),'beaten raiders drop what they took');
r('globalThis.peril=sun=>decide(["road",{seconds:.1,chance:1,raiders:0}],["place",{sun,home:3,surface:9999}]).danger?.[0].rate||0');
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
s('sector(tile(8,3));resetFlight(1500,0);keys.add("KeyD")');fly(s,30);
assert(s('hypot(gx(stage)*span+me.x,gy(stage)*span+me.y)<=(rim+.11)*span'));
console.log('PASS heat, armour, burnout, the sun and the edge');

// Gates check the address and the heat behind it.
const t=start();
t('sector(tile(6,2));resetFlight(0,0);globalThis.door=waygate(stage);resetFlight(door.x+270,door.y);aim(sx(door.x),sy(door.y))');
assert(t('visible==="gate"&&$("gateCode").textContent===gateCode(stage)'));
const dial=v=>t('$("gateDest").value='+JSON.stringify(v)+';$("gateForm").onsubmit({preventDefault(){}})');
for(const v of ['0','121','99999','1e03','0000','3.10','0001','9999',t('gateCode(stage)'),t('gateCode(tile(9,9))')]){
 dial(v);assert(t('visible==="gate"&&!target&&!pendingGate&&$("gateError").textContent'),v)
}
dial(t('gateCode(tile(1,0))'));assert(t('$("gateError").textContent').startsWith('Too hot'));
dial(t('gateCode(tile(-6,2))'));assert(t('pendingGate&&target&&!visible'));
t('aim(540,310)');assert(t('!pendingGate'),'a tap cancels the approach');
t('openGate();travel(tile(-6,2))');for(let i=0;i<9&&t('stage!==tile(-6,2)');i++)fly(t,1);
assert(t('stage===tile(-6,2)&&!target&&atGate()'));
console.log('PASS gate addresses, heat check, cancel and arrival');

// Tap, drag, the one-finger zoom, pinch, wheel and Find me.
const f=start();
f('sector(tile(-6,2));resetFlight(0,0);belts.set(stage,Object.assign([],{h:habitat(stage)}))');
f('function touch(id,x,fn,y=300){fn({type:"pointerup",pointerId:id,clientX:x,clientY:y,button:0})}');
f('function press(x,y,...path){touch(1,x,startTouch,y);for(let [u,v] of path)touch(1,u,moveTouch,v);touch(1,...(path.at(-1)||[x]).slice(0,1),endTouch,(path.at(-1)||[x,y])[1])}');
f('press(623,339);flight(.1)');assert(f('target.x===223'));
stamp+=182;f('press(621,341)');assert(f('abs(target.x-223)<30&&!map&&!loose'),'a double tap is only a second tap');
fly(f,9);assert(f('!target&&abs(me.x-223)<30'),'and never a cruise');
// A dragged view lets go of the spirit at flight zoom and stays there.
stamp+=9000;const x0=f('cx');
f('press(400,300,[390,300],[350,300],[300,300])');fly(f,2);
assert(f('loose&&!target&&depth===0&&abs(viewScale-1)<.001')&&Math.abs(f('cx')-x0-100)<2);
f('steerTo({x:-900,y:0})');fly(f,8);assert(Math.abs(f('cx')-x0-100)<2,'flight does not pull it back');
stamp+=9000;f('press(400,300)');fly(f,.5);assert(f('loose&&target'));
fly(f,9);assert(f('!loose&&!target&&hypot(cx-me.x,cy-me.y)<1'),'a tap brings the spirit, then the view goes along');
stamp+=9000;f('press(400,300,[390,300],[300,300]);homeView()');fly(f,3);assert(f('!loose&&hypot(cx-me.x,cy-me.y)<1'));
// Double tap, hold and slide: down backs away, up comes closer.
const slide=(...ys)=>{stamp+=9000;f('press(500,300)');stamp+=150;f(`press(503,302,${ys.map(y=>`[503,${y}]`)})`)};
slide(308,296,310);assert(f('depth===0&&!!target'),'a wobble is a tap');f('brakeFlight()');
slide(320,330,420);assert(f('!target')&&Math.abs(f('depth')-1.5)<.2&&f('map'),'down zooms out and the first tap is taken back');
slide(284,270,200);
assert(f('depth')<.5&&f('depth')>0);f('homeView()');fly(f,3);
slide(284,270,200);assert(f('depth<-.8&&!target'),'up zooms in');
f('homeView()');fly(f,3);
stamp+=9000;f('press(500,300)');stamp+=400;f('press(503,302,[503,330],[503,420])');assert(f('depth===0&&loose'),'too late for a zoom');
f('homeView();brakeFlight()');fly(f,3);
// At home a tap waits, so a zoom slide opens and grows nothing.
const e=start();e('settle();home.trips=1;shards=home.shown=99');fly(e,3);
e('function press(x,y,...path){let t=(fn,x,y)=>fn({type:"pointerup",pointerId:1,clientX:x,clientY:y,button:0});t(startTouch,x,y);for(let p of path)t(moveTouch,...p);t(endTouch,...(path.at(-1)||[x,y]))}');
const plus=e('(()=>{let p=planetAt(stage),a=slotAngle(0),r=radius()+15;return [sx(p.x+cos(a)*r),sy(p.y+sin(a)*r)]})()');
const grow=(...more)=>e(`press(${plus[0]},${plus[1]}${more.map(p=>`,[${p}]`).join("")})`);
grow();stamp+=150;grow([plus[0],plus[1]+20],[plus[0],plus[1]+90]);stamp+=900;fly(e,.1);
assert(e('!home.grown[0]&&depth!==0'));e('homeView()');fly(e,3);
stamp+=9000;grow();assert(e('!home.grown[0]'));stamp+=310;fly(e,.1);assert(e('home.grown[0].l===1'));
stamp+=9000;grow();stamp+=150;grow();assert(e('home.grown[0].l===2'));stamp+=310;fly(e,.1);assert(e('home.grown[0].l===3'),'quick taps all count');
// Pinch out to everything and back.
stamp+=9000;
f('for(let i=0;i<4;i++){touch(1,20,startTouch);touch(2,780,startTouch);touch(1,360,moveTouch);touch(2,440,moveTouch);touch(1,360,endTouch);touch(2,440,endTouch)}');fly(f,3);
assert(f('!target&&map&&depth===deepest()&&abs(viewScale-whole())<.00001'));
f('homeView()');fly(f,3);
assert(f('abs(viewScale-scale)<.001&&depth===0&&hypot(cx-me.x,cy-me.y)<1'));
f('touch(1,400,startTouch);touch(2,500,startTouch);for(let i=1;i<=40;i++)touch(2,500-i*.5,moveTouch)');assert(f('depth>.4'),'a slow pinch adds up');
f('touch(1,400,endTouch);touch(2,480,endTouch);homeView()');fly(f,3);
f('touch(1,312,startTouch);endTouch({pointerId:1,type:"pointercancel"})');assert(f('!target&&!touches.size'));
f('canvas.onwheel({preventDefault(){},deltaY:100,clientX:194,clientY:414})');assert(f('depth>0&&!target'));
console.log('PASS tap, drag, one-finger zoom, pinch, Find me and wheel');

// The tail glides: between frames no light moves much further than the spirit.
for(const load of [6,900]){
 const q=start();
 q(`settle();home.trips=1;port=0;sector(tile(-5,2));resetFlight(0,0);moved=true;belts.set(stage,Object.assign([],{h:habitat(stage)}));cargo=${load};steerTo({x:3000,y:0});globalThis.seen=[];diamond=(x,y)=>seen.push([(x-centX)/viewScale+cx,(y-centY)/viewScale+cy]);flare=()=>{};for(let k of ['save','restore','beginPath','lineTo','stroke'])c[k]=()=>{}`);
 let last,worst=0,moves=0;
 for(let i=0;i<60*9;i++){
  if(i===300)q('steerTo({x:me.x-200,y:900})');if(i===400)q('boostFinger=1');
  const x=q('me.x'),y=q('me.y');fly(q,1/60*1.0001);q('hunters=[];seen=[];drawTail()');
  const now=JSON.parse(q('JSON.stringify(seen)')),step=Math.hypot(q('me.x')-x,q('me.y')-y);
  if(last&&i>180)for(let j=0;j<Math.min(now.length,last.length);j++){worst=Math.max(worst,Math.hypot(now[j][0]-last[j][0],now[j][1]-last[j][1])-step);moves++}
  last=now
 }
 assert(moves>1000&&worst<1.5,'tail of '+load+' jumps '+worst)
}
console.log('PASS a short and a long tail without jumps');

// One relic per square, kept as a moon.
const k=start(disk);
k('sector(tile(-6,2));artifact=relic(stage);resetFlight(artifact.x+155,artifact.y);steerTo(artifact)');fly(k,3);
assert(k('archive.size===1&&!findable()&&experience===graded(artifact.grade).points'));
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
