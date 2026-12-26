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
 for(let i=0;i<40&&a('cargo')<4;i++){
  a('target||steerTo(belt(stage).filter(q=>q.own&&q.hp&&distance(q,planetAt(stage))>420).sort((p,q)=>distance(p,me)-distance(q,me))[0])');fly(a,1)
 }
 load0=a('cargo');if(!a('home.trips'))break
}
assert(load0>=4&&a('shards')===0,'a load is not a balance');
a('globalThis.inSquare=[stage,me.x,me.y];brakeFlight();openGate()');assert(a("visible==='gate'"));
a('$("gateDest").value=gateCode(tile(-6,2)===stage?tile(-6,1):tile(-6,2));$("gateForm").onsubmit({preventDefault(){}})');
assert(a('visible==="gate"&&!pendingGate&&/empty hands/.test($("gateError").textContent)'),'a number opens only to empty hands');
a('panel();saveHome()');
const again=start(disk);again('settle()');
assert(again('cargo')===load0&&again('stage')===a('stage')&&again('home.n')===a('home.n'));
a('goHome()');for(let i=0;i<60&&a('cargo');i++)fly(a,1);
assert(a('cargo===0&&home.trips>0')&&a('shards')>=load0);
a('steerTo(mooring())');fly(a,8);
const kept=a('shards');
console.log('PASS load, a number that stays shut, resumed flight and delivery');

// Any gate leads home, with the load. It comes off there as after a flight, once.
{const box=shelf(),h=start(box);h('settle();home.trips=5;belts.clear();belts.set(home.n,Object.assign([],{h:habitat(home.n)}))');const n=h('home.n');
 // From the other side of the sun, with a raider behind.
 h('arrive(tile(gx(home.n)<0?6:-6,2),0,0);belts.set(stage,Object.assign([],{h:habitat(stage)}));port=0;moved=true;cargo=60;rare=8;shards=100;home.shown=100;raider({strength:9,speed:200});steerTo(waygate(stage))');
 h('globalThis.listOf=[];planetRow=(...a)=>(listOf.push(a),{})');for(let i=0;i<9&&!h('atGate()');i++){fly(h,1);h('cargo=60;rare=8;hunters.length=1')}
 h('openGate()');assert(h('listOf.length===1&&listOf[0][3]==="Go home"&&!listOf[0][2]'));
 h('$("gateDest").value="";listOf[0][4]()');assert(h('visible===""&&stage===home.n&&cargo===60&&rare===8&&!hunters.length&&port===0'),'there at once, the raider is not');
 h('saveHome()');const cut=start(box);cut('settle()');assert(cut('cargo===60&&shards===100&&stage===home.n'),'a page closed just now loses nothing');
 fly(h,.5);assert(h('cargo===0&&shards===160&&home.trips===6&&port===home.n'),h('JSON.stringify([cargo,shards,home.trips,port])'));fly(h,2);assert(h('shards===160'));
 const after=start(box);after('settle()');assert(after('cargo===0&&shards===160'));
 // From further off the spirit flies to the gate first, and a tap calls it off.
 h('arrive(tile(gx(home.n)<0?6:-6,2),0,0);belts.set(stage,Object.assign([],{h:habitat(stage)}));port=0;cargo=7;listOf=[];$("gateList").replaceChildren=()=>{};openGate();travel(home.n,comeHome)');
 assert(h('pendingGate===home.n&&beyond&&target&&cargo===7'));h('aim(540,310)');fly(h,6);assert(h('stage!==home.n&&cargo===7'),'called off');
 h('openGate();travel(home.n,comeHome)');for(let i=0;i<9&&h('cargo');i++)fly(h,1);assert(h('stage===home.n&&shards===167&&!pendingGate&&!beyond'));
 // A number dialled after that leads to its gate and not to the planet.
 h('arrive(tile(gx(home.n)<0?6:-6,2),0,0);port=0;openGate();travel(home.n,comeHome);aim(540,310);brakeFlight();openGate();travel(tile(gx(home.n)<0?6:-6,1))');for(let i=0;i<9&&h('stage!==tile(gx(home.n)<0?6:-6,1)');i++)fly(h,1);assert(h('stage===tile(gx(home.n)<0?6:-6,1)&&!beyond'));
}
console.log('PASS through a gate to the own planet with a load');

// Familiars come for light and for nothing else. Each costs a little more than the one before.
const c=start(),rule=(...facts)=>c('decide(...'+JSON.stringify(facts)+')');
c('settle();belts.set(home.n,Object.assign([],{h:habitat(home.n)}))'); // a rock at the door would deliver itself
assert(c('home.crew.guard===1&&crewTotal()===1&&idleCount()===0'),'the first guard comes with the planet');
c('shards=8');fly(c,9);assert(c('!recruit()&&crewTotal()===1&&shards===8'));c('shards=9');fly(c,9);
assert(c('crewTotal()===1&&nextPrice()===9&&recruit()&&crewTotal()===2&&idleCount()===1&&shards===0&&home.spent===9&&wealth()===9'),'none comes by itself, and what is spent stays on the planet');
c('shards=99;home.siege={l:2}');assert(c('!recruit()&&crewTotal()===2&&shards===99'),'not while light is at stake');c('home.siege=null');
c('me.x+=9e3;port=0');assert(c('!recruit()&&shards===99'),'and only at home');c('enterHome();shards=0');
c('employ("courier",1);employ("weaver",1);employ("gardener",-1)');assert(c('home.crew.courier===1&&!home.crew.weaver&&!home.crew.gardener&&!idleCount()'),'nobody works twice');
c('employ("courier",-1);belts.set(home.n,Object.assign([],{h:habitat(home.n)}));employ("weaver",1)');fly(c,3);assert(c('shade===skill("weaver")&&shade>0'));
c('belts.set(home.n,Object.assign([],{h:habitat(home.n)}));shards=home.shown=1e5');fly(c,9);assert(c('crewTotal()===2'));
{const paid=[9];while(c('nextPrice()')){const was=c('shards'),price=c('nextPrice()');assert(c('recruit()')&&c('shards')===was-price);paid.push(price)}
 assert(c('crewTotal()===61&&idleCount()===59&&!recruit()'));assert(paid.length===60&&paid.every((p,i)=>!i||p>paid[i-1])&&paid[59]===97);
 const all=paid.reduce((a,b)=>a+b,0);assert(Math.abs(all-3180)<=30,'as much light as brought them until 4.20: '+all)}
// A planet of an older version keeps what it has, and gets what it had earned, once.
{const p=s=>JSON.parse(c(`JSON.stringify(planetOf(${s}))`)),was=p('{n:home.n,used:3,shards:20,spent:39,crew:{guard:4}}');
 assert.deepEqual([was.used,was.shards,was.crew.guard,was.shop],[5,20,4,1],'59 light had earned five');
 assert.equal(p(JSON.stringify({...was,shards:900})).used,5,'after that light buys them');assert.equal(p('{n:home.n,used:40,shards:5}').used,40)}
c('shareOut()');assert(c('!idleCount()&&jobs.every(j=>crewSize(j)>=12)'));
for(const job of c('jobs')){let was=0;for(let n=1;n<=61;n++){const p=c(`powerOf("${job}",${n})`);assert(p>was&&p<3e3);was=p}assert(c(`powerOf("${job}",0)`)===0)}
// Things that grew until 4.4 stay, and each of their levels is a familiar with a job.
assert(c('Object.values(trades).sort().join()')===c('jobs.flatMap(j=>[j,j,j]).sort().join()'),'three of fifteen things for each job');
const past=JSON.parse(c('JSON.stringify(planetOf({n:home.n,used:9,grown:[{k:4,l:3},null,{k:33,l:2},{k:0,l:3}]}))'));
assert.deepEqual([past.crew,past.grown.map(g=>g&&[g.k,g.l])],[{guard:4,courier:0,lamplighter:3,gardener:2,weaver:0},[[4,3],null,[33,2],[0,3]]]);
const liar=c('planetOf({n:home.n,used:3,crew:{guard:99,courier:"7",weaver:-4,king:9},sent:-5,called:7})');
assert(JSON.stringify(liar.crew)==='{"guard":4,"courier":0,"lamplighter":0,"gardener":0,"weaver":0}'&&liar.sent===0&&liar.called===1);
for(const odd of ['7','null','[]','"guard"'])assert(c(`planetOf({n:home.n,used:0,crew:${odd}}).crew.guard`)<=1);
console.log('PASS familiars come, change jobs, and nothing of an old planet is lost');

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

// Guards wait for a raider that follows to the door. Without them it turns away before.
const chased=(guards,s)=>{const w=start(shelf(),file,{Math:calm});
 w(`settle();home.used=30;home.shown=900;home.trips=1;home.crew={guard:${guards}};belts.set(home.n,Object.assign([],{h:habitat(home.n)}));globalThis.p=planetAt(home.n);resetFlight(p.x+1500,p.y);port=0;moved=true;cargo=80;raider({strength:12,speed:300});hunters[0].x=me.x+500;hunters[0].y=me.y;steerTo(mooring());globalThis.hits=0`);
 for(let i=0;i<s*10;i++){fly(w,.1);w('hits=max(hits,bolts.length)')}return w};
assert(chased(0,.3)('!hunters.length&&!hits'));
let w=chased(1,.3);assert(w('hunters.length===1&&!hits'));
w=chased(6,14);assert(w('!hunters.length&&hits&&shards>=80'),'guards beat it');
w('home.crew={guard:15}');assert(w('escortSize()===3'));
// Lamps keep new raiders away, not those who are here.
const lit=(home,power)=>rule(['road',{seconds:9,chance:0,raiders:0}],['pilot',{load:90,trips:1}],['place',{sun:.6,home}],['skill',{job:'lamplighter',power}])['raider-comes'];
assert(lit(2,0)&&!lit(2,1.5)&&lit(2.4,1.5)&&!lit(.7,0));
// A courier takes a part of the load home, once a trip, and the light is counted once, whatever happens.
const post=(load,at='sector(tile(-4,3));resetFlight(0,0)')=>{const d=shelf(),x=start(d,file,{Math:calm});x(`settle();home.used=12;home.shown=150;home.trips=1;shards=5;home.crew={courier:9};${at};port=0;moved=true;belts.set(stage,Object.assign([],{h:habitat(stage)}));cargo=${load};rare=${load/2}`);fly(x,.3);x.disk=d;return x};
assert(post(9)('courierLoad===0')&&post(400,'home.arm=4;sector(tile(2,0));resetFlight(0,0)')('courierLoad===0'));
let m=post(400);const part=m('courierLoad');assert(part>60&&part<150);
m('sendCourier()');assert(m('runner&&cargo===400&&!courierLoad'));
for(let i=0;i<90&&!m('home.sent');i++)fly(m,.5);
assert(m('home.sent')===part&&m('cargo')===400-part&&m('shards')===5&&Math.abs(m('rare')-(400-part)/2)<=1);
const cut=start(m.disk);cut('settle()');assert(cut('shards')===5+part&&cut('home.sent')===0&&cut('cargo')===400-part,'closed on the way: the light is home');
const cut2=start(m.disk);cut2('settle()');assert(cut2('shards')===5+part,'and only once');
m('hunters=[];belts.set(home.n,Object.assign([],{h:habitat(home.n)}));burnout()');for(let i=0;i<90&&m('runner');i++)fly(m,.5);
assert(m('shards')===5+part&&m('home.sent===0'),'burning out does not reach it');
fly(m,1);assert(m('home.called===0'));
// Shade takes the heat first. Then it burns as always.
const veil=(power,armour=1)=>{const x=start(shelf(),file,{Math:calm});x(`settle();home.used=20;home.arm=${armour};home.crew={weaver:${power}};home.trips=1;shade=skill("weaver");wokeAt=-99;sector(tile(2,1));resetFlight(0,0);port=0`);return x};
const bare=veil(0),shaded=veil(12);fly(bare,3);fly(shaded,3);
assert(bare('vital<.95&&!shade')&&shaded('vital===1&&shade>0&&shade<skill("weaver")-3'));
fly(shaded,40);assert(shaded('shade===0&&vital<1')||shaded('stage===home.n'));
// Gardeners fill the home square and no other.
const plot=start();plot('settle();home.used=30');const near0=plot('belt(home.n).length'),far0=plot('squareRule(tile(-4,3))');
const bed=plot('squareRule(home.n).share');plot('employ("gardener",20)');assert(Math.abs(plot('squareRule(home.n).share')-bed-plot('skill("gardener")'))<2e-4,'a gardener helps every home');assert(plot('belt(home.n).length')>near0+5);assert.deepEqual(plot('squareRule(tile(-4,3))'),far0);
// Changing jobs does not bring back what was gathered, neither in one step nor by way of none.
const whole=()=>plot('belt(home.n).filter(p=>p.hp>0).length'),blooms=plot('belt(home.n).length');plot('belt(home.n).forEach(p=>{p.hp=0;p.reset=age+999})');
for(const n of [-1,1,-20,20])plot(`employ("gardener",${n})`);plot('shareOut()');assert(plot('belt(home.n).length')>=blooms);
plot('home.crew.gardener=20;employ("gardener",0)');assert.equal(whole(),0,'gathered once');
plot('home.used=60;employ("gardener",20)');assert(whole()>0,'only more gardeners bring more');
console.log('PASS guards, lamps, couriers, shade and gardens');

// Heat asks for armour, and burning out costs only the load.
const s=start();
assert(s('limits.every((x,i)=>burn(x+.001,i)===0&&burn(x-.01,i)>0&&(!i||x<limits[i-1]))'));
s('settle();belts.set(home.n,Object.assign([],{h:habitat(home.n)}));home.trips=1;shards=99;port=home.n;forge()'); // nothing at the door that would deliver itself
assert(s('home.arm===1&&shards===19&&wealth()===99'));
s('forge()');assert(s('home.arm===1&&shards===19'));
s('sector(tile(1,1));resetFlight(0,0);port=0;cargo=90');
for(let i=0;i<60&&s('stage!==home.n');i++)fly(s,1);
assert(s('stage===home.n&&cargo===0&&shards===19&&home.arm===1&&vital>.99'));
s('sector(1);resetFlight(0,900);home.arm=4;vital=1');fly(s,.1);
assert(s('hypot(gx(stage)*span+me.x,gy(stage)*span+me.y)>=sunR'));
// Past the edge begins the dark. Who goes there without light freezes and wakes up at home.
s('sector(tile(8,3));resetFlight(1500,0);home.trips=1;cargo=0;keys.add("KeyD")');let far=0;
for(let i=0;i<150&&s('stage!==home.n');i++){fly(s,1);far=Math.max(far,s('hypot(gX(),gY())/span'))}
assert(far>s('rim')&&s('stage===home.n&&cargo<40&&shards===19&&vital>.9'));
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
// At home a tap waits, so a zoom slide opens nothing.
const e=start();e('settle();home.trips=1;shards=home.shown=99;recruit()');fly(e,3);
e('function press(x,y,...path){let t=(fn,x,y)=>fn({type:"pointerup",pointerId:1,clientX:x,clientY:y,button:0});t(startTouch,x,y);for(let p of path)t(moveTouch,...p);t(endTouch,...(path.at(-1)||[x,y]))}');
const ring=e('(()=>{let p=planetAt(stage),r=radius()+30;return [sx(p.x-r*cos(.36)),sy(p.y-r*sin(.36))]})()'); // where familiars pass
const tapRing=(...more)=>e(`press(${ring[0]},${ring[1]}${more.map(p=>`,[${p}]`).join("")})`);
e('showCrew=()=>{globalThis.shown=1}');
tapRing();stamp+=150;tapRing([ring[0],ring[1]+20],[ring[0],ring[1]+90]);stamp+=900;fly(e,.1);
assert(e('visible===""&&depth!==0'));e('homeView()');fly(e,3);
stamp+=9000;tapRing();assert(e('visible===""'));stamp+=310;fly(e,.1);assert(e('visible==="crew"&&shown'));e('panel()');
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

// The button Home sets out for home and leaves the view alone. Find me brings it back. A boost is there at any distance.
{const b=start();b('settle();home.trips=9;home.shown=shards=300;home.used=5;document.createElement=()=>({getContext:()=>c,append(){},style:{}});for(let k of ["save","restore","beginPath","closePath","lineTo","moveTo","stroke","fill","arc","ellipse","rect","roundRect","translate","rotate","scale","setTransform","fillText","strokeText","clip","quadraticCurveTo","bezierCurveTo","arcTo","fillRect","drawImage","setLineDash"])c[k]=()=>{};c.measureText=s=>({width:8*s.length});c.createRadialGradient=c.createLinearGradient=()=>({addColorStop(){}})');
 for(const [W,H] of [[800,600],[393,780],[320,568]]){
  b(`W=${W};H=${H};compact=W<750;centX=W/2;centY=H*.56`);
  // Next door to home, on the side of the sun, or across the sun from it.
  b('globalThis.adjacentTo=n=>squareAt(gx(n)-Math.sign(gx(n)),gy(n)-(gx(n)?0:Math.sign(gy(n))))');
  const far=(load,depth)=>b(`homeView();arrive(${depth>2?'adjacentTo(home.n)':'tile(gx(home.n)<0?6:-6,2)'},300,200);belts.set(stage,Object.assign([],{h:habitat(stage)}));homeView(true);port=0;moved=true;cargo=${load};me.energy=1;setDepth(${depth})`);
  const view=()=>JSON.parse(b('JSON.stringify([depth,viewScale,(cx+gx(stage)*span),(cy+gy(stage)*span)])')),box=i=>{const s=b(`$("${i}").style`);return[s.left,s.top,s.width,s.height].map(parseFloat)};
  for(const depth of [1.6,2.6]){
   far(40,depth);fly(b,3);const was=view();b('hud()');
   assert(b('!$("boost").hidden&&!$("home").hidden&&!$("nest").hidden'),'boost, Find me and Home on '+W);
   const all=['boost','home','nest'].map(box);for(const [x,y,w,h] of all)assert(x>=0&&x+w<=W&&y+h<=H,'on the screen of '+W+': '+all);assert(all[0][0]+all[0][2]<=all[1][0]&&all[1][0]+all[1][2]<=all[2][0],'side by side on '+W+': '+all);
   b('goHome()');fly(b,2);const now=view();assert(b('!!homing&&map&&hypot(me.vx,me.vy)>50'));for(let i=0;i<4;i++)assert(Math.abs(now[i]-was[i])<(i<2?1e-6:1),'the view stays: '+was+' / '+now);
   const slow=b('hypot(me.vx,me.vy)');b('boostFinger=1');fly(b,1);assert(b('hypot(me.vx,me.vy)')>slow*1.3,'a boost works from afar');b('boostFinger=null');
   b('homeView()');fly(b,3);assert(b('!map&&depth===0&&hypot(cx-me.x,cy-me.y)<60'),'Find me comes closer');
   // With empty hands home is there at once, and still nothing comes closer.
   far(0,depth);fly(b,3);const z=view();b('goHome()');assert(b('port===home.n'));fly(b,2);const y=view();assert(b('map')&&Math.abs(y[0]-z[0])<1e-6&&Math.abs(y[1]-z[1])<1e-6);
   assert(b('(()=>{const p=planetAt(home.n);return !edge(sx(p.x),sy(p.y),20)})()'),'the planet is in view');b('hud()');assert(b('$("nest").hidden&&$("boost").hidden&&!$("home").hidden'));
   if(b(`(()=>{const p=planetAt(home.n),u=(p.x-(${z[2]}-gx(stage)*span))*viewScale,v=(p.y-(${z[3]}-gy(stage)*span))*viewScale;return abs(u)<W/2-60&&abs(v)<H/2-60})()`))for(const i of [2,3])assert(Math.abs(y[i]-z[i])<1,'nor does it move if home is in it');
   b('homeView()');fly(b,3);assert(b('!map&&port===home.n'))
  }
  // Near the spirit it is as it was.
  far(0,0);b('homeView();goHome()');assert(b('port===home.n&&!map&&depth===0'));b('hud()');assert(b('$("boost").hidden&&$("home").hidden'));{const [arm,crew]=['forge','crew'].map(box);assert(arm[0]+arm[2]<W/2&&crew[0]>W/2,'armour where the boost is, the familiars where Home is')}
  far(40,0);b('homeView();goHome()');fly(b,1);assert(b('!map&&depth===0&&!!homing'));b('hud()');assert(b('!$("boost").hidden&&$("home").hidden'))
 }
console.log('PASS Home leaves the view alone, and boost is there from afar');

// Beside the own planet Home would lead nowhere, so the familiars have its place, docked or not and from any distance of the view.
{const g=b;g('document.createElement=()=>({getContext:()=>c,append(){},setAttribute(){},style:{}});$("teams").append=()=>{};home.trips=9;home.used=9;home.crew={guard:4};cargo=0;homeView();enterHome();wave=null');const shown=()=>{g('hud()');return['nest','crew'].filter(i=>g(`!$("${i}").hidden`)).join()};
 for(const depth of [0,1.6,2.6]){g(`homeView();enterHome();depth=${depth}`);assert.equal(shown(),'crew','at rest, view '+depth)}
 const put=(far,load=0)=>g(`homeView();port=0;moved=true;cargo=${load};{const p=away();me.x=p.x+radius()+${far};me.y=p.y;me.vx=me.vy=0}`);
 put(500);assert.equal(shown(),'crew');g('panel("crew")');assert(g('$("crewNote").textContent').includes('job'));const n=g('home.crew.guard');g('employ("guard",1);panel()');assert.equal(g('home.crew.guard'),n+1,'a job on the spot');
 put(540);assert.equal(shown(),'nest');g('panel("crew")');assert(g('$("crewNote").textContent').includes('beside your planet'));g('panel()');put(500,30);assert.equal(shown(),'nest','a load has still to come home');
 // Somebody who has no familiars yet keeps the way home, and the planet itself takes the spirit in as ever.
 g('home.used=0;home.crew={guard:1};home.shown=shards=0');put(500);assert.equal(shown(),'nest');g('shards=9');put(500);assert.equal(shown(),'crew','nine light are enough for the first');g('home.used=9;home.shown=600');
 g('cargo=0;homeView();enterHome()')}}
console.log('PASS the familiars take the place of Home beside the own planet');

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
const box=shelf(),k=start(box);
k('sector(tile(-6,2));artifact=relic(stage);resetFlight(artifact.x+155,artifact.y);steerTo(artifact)');fly(k,3);
assert(k('archive.size===1&&!findable()&&experience()===graded(artifact.grade).points'));
k('salvage()');assert.equal(k('archive.size'),1);
assert.equal(start(box)('archive.size'),1);
console.log('PASS relics');

// The 3.4 universe is filed under another name and stays as it was.
const shared=shelf(),old=start(shared,before);
old('openMemory();online=false;resetFlight(0,0);remember(2);saveLocal("relics",JSON.stringify([...archive]));saveLocal("shards","77");absorb(9999,new Uint8Array(512).fill(3))');
const saved=JSON.stringify([...shared.m]);
const now=start(shared);
now('settle();shards=5;saveLocal("shards","5");remember(5);saveLocal("relics","[5]");saveHome()');
assert(now('archive.size===1'));
assert.equal(JSON.stringify([...shared.m].filter(([key])=>!key.startsWith(now('root')))),saved);
const back=start(shared,before);back('openMemory()');
assert(back('archive.has(2)&&shards===77&&litCount.get(9999)===1024'));
console.log('PASS 3.4 relics, shards and stars untouched');
