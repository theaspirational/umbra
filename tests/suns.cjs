// SPDX-License-Identifier: MPL-2.0
// The other suns: the map, the dark between them, and what is different at each one.
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2];
const shelf=()=>{const m=new Map;return{m,get length(){return m.size},key:i=>[...m.keys()][i],getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
// Dice that never roll low keep raiders and stray light away.
const calm=Object.create(Math,{random:{value:()=>.999}});for(const k of Object.getOwnPropertyNames(Math))if(k!=='random')calm[k]=Math[k];
function start(localStorage=shelf(),extras={Math:calm}){
 const g=load(file,null,'https://pilot.example/',{localStorage,performance:{now:()=>1e4},...extras});
 g('W=800;H=600;centX=400;centY=339;scale=viewScale=1;online=false;canvas.setPointerCapture=()=>{};settle();home.trips=1;globalThis.said=[];globalThis.time=0;skyTime=()=>time');
 g('globalThis.fly=(s,stop=()=>false)=>{for(let i=0;i<s*45;i++){time+=1/45;flight(1/45);if(flash&&said.at(-1)!==flash)said.push(flash);if(stop())return i/45}return s}');
 g('globalThis.at=(k,r,angle=0,load=0)=>{let s=suns[k],x=s.x+cos(angle)*r*s.reach,y=s.y+sin(angle)*r*s.reach,u=round(x),v=round(y);arrive(squareAt(u,v),(x-u)*span,(y-v)*span);homeView(true);port=0;moved=true;cargo=load;rare=0;vital=1;me.energy=1;hunters=[];wokeAt=-99;said=[]}');
 g('globalThis.bare=()=>{for(let s of suns)for(let i=-9;i<10;i++)for(let j=-9;j<10;j++){let n=squareAt(s.x+i,s.y+j);if(!inDark(n))belts.set(n,Object.assign([],{h:habitat(n)}))}}');
 g('globalThis.share=()=>fromSun(sunHere(me.x,me.y),me.x,me.y)');
 return g
}
const between=(a,low,high,why)=>assert(low<=a&&a<=high,why+': '+a+' is not from '+low+' to '+high);

// The map.
const g=start();
assert.equal(g('suns.map(s=>s.name).join()'),'The Sun,Dusk,Pulse,Hollow');
assert(g(`(()=>{const seen=new Map;let squares=0;
 for(const s of suns)for(let i=-9;i<10;i++)for(let j=-9;j<10;j++){const x=s.x+i,y=s.y+j,n=squareAt(x,y);
  if(gx(n)!==x||gy(n)!==y)return 'way back '+n;
  const own=hypot(i,j)<=s.reach;if(own!==(inside(n)&&sunOf(n)===s))return 'owner '+n;
  if(own){squares++;if(n>9999||seen.has(titleOf(n)))return 'name '+titleOf(n);seen.set(titleOf(n),n);if(gateCode(n).length!==4)return 'gate '+n}}
 for(let i=0;i<suns.length;i++)for(let j=0;j<i;j++){const a=suns[i],b=suns[j];if(hypot(a.x-b.x,a.y-b.y)<a.reach+b.reach+2)return 'too close'}
 return squares===seen.size&&squares>400})()`)===true);
assert(g(`(()=>{const n=squareAt(-9,8);return inDark(n)&&!inside(n)&&gx(n)===-9&&gy(n)===8&&titleOf(n)==='The dark'&&!belt(n).length&&waygate(n).y>1e5&&!belts.has(n)})()`));
console.log('PASS',g('suns.length'),'suns, every square with one number, name and gate');

// A crossing burns light, less than a load has, and the price on the map is honest.
for(let k=1;k<4;k++){
 g(`bare();at(0,.93,atan2(suns[${k}].y,suns[${k}].x),90)`);const fare=g(`fare(suns[${k}])`);
 g(`embark(suns[${k}])`);const s=g(`fly(200,()=>!target)`),burned=90-g('cargo');
 assert(g(`share()<1&&sunHere(me.x,me.y).k===${k}&&!homing&&!voyage`),'there');between(s,15,75,'seconds to sun '+k);between(burned,fare*.8,fare*1.6+4,'the price to sun '+k+' of '+fare);
 assert(g(`said.some(t=>t.startsWith(suns[${k}].name+' · '))`),g('said.join("|")'));assert(g('vital')>.99)
}
// Without light the cold takes the glow, and the spirit wakes at home. The savings stay.
g('shards=50;at(0,.99,2.4,0);globalThis.trips=home.trips;steerTo({x:me.x-20000,y:me.y+18000})');g('fly(150,()=>port)'); // a relic on the way warms for a while
assert(g('port===home.n&&shards===50&&home.trips===trips')&&g('said.some(t=>/froze/.test(t))'),g('said.join("|")'));
// A little light runs out on the way: the same.
g('at(0,.99,2.4,3);steerTo({x:me.x-20000,y:me.y+18000})');g('fly(150,()=>port)');assert(g('port===home.n&&cargo===0'));
// With too little light the flight to another sun stops at the edge, once. Another tap dares it.
g('bare();at(0,.7,atan2(suns[1].y,suns[1].x),0);belts.clear();cargo=0;embark(suns[1]);fly(120,()=>!homing)');
assert(g('!homing&&!voyage&&outOf(sunHere(me.x,me.y),me.x,me.y)<200&&share()>.9&&said.some(t=>/^Gather/.test(t))'),g('JSON.stringify([share(),cargo,said])'));
g('fly(3);cargo=0;embark(suns[1]);fly(30,()=>weather.out>900)');assert(g('weather.out>900||port'));g('home.from=0;bare()');
// A detour in the dark, and the voyage goes on. A tap on the spirit ends it.
g('at(0,1.02,atan2(suns[3].y,suns[3].x),200);embark(suns[3]);fly(8);flyTo({x:me.x+900,y:me.y-900})');assert(g('!homing&&voyage===suns[3]'));
g('fly(4)');assert(g('homing===suns[3]&&!!target'));g('brakeFlight();fly(1)');assert(g('!homing&&!target&&!voyage'));
// Nobody gets lost out there.
g('at(0,1.02,.2,9999);keys.add("KeyD");fly(120)');assert(g('sunHere(me.x,me.y)&&outOf(sunHere(me.x,me.y),me.x,me.y)<=darkLaw.most+60'));g('keys.clear()');
console.log('PASS crossings and their price, cold, detours, the end of the dark');

// Home from the far side of the first sun: around it with a big load, and never through the heat.
g('home.n=0;pilotID=5;settle();home.trips=1;home.arm=0;at(1,.5,1,400);headHome();globalThis.worst=1;for(let i=0;i<700&&cargo;i++){fly(1);worst=min(worst,vital)}');
assert(g('home.trips===2&&worst>.95&&shards>100'),g('JSON.stringify([home.trips,worst,shards,said])'));
assert.equal(g('home.suns'),0,'light that was not gathered there is not from there');
console.log('PASS the way home around the heat');

// Dusk: no heat and no end to raiders.
const peril=(k,r)=>g(`decide(["road",{seconds:.1,chance:1,raiders:0}],["pilot",{load:50,sunlight:0,health:1,armour:0,trips:1}],["place",{sun:${r},home:9,surface:9e4,of:${k}}],["skill",{job:'lamplighter',power:0}]).danger?.[0].rate||0`);
assert(peril(1,.1)>peril(0,.5)&&peril(0,.1)===0&&peril(2,.5)===0&&peril(3,.5)<peril(0,.5));
g('at(1,.42);fly(3)');assert(g('vital===1&&weather.line===0'));
// Rocks hold more, and light from there leaves its mark at home.
g(`belts.clear();globalThis.rock=belt(squareAt(suns[1].x+1,suns[1].y)).find(q=>q.hp);at(1,.3);sector(rock.n);resetFlight(rock.x+60,rock.y);fly(9)`);
assert(g('home.from===2&&cargo>=2*rock.cap'),g('JSON.stringify([home.from,cargo,rock.cap])'));
g('saveHome();globalThis.n0=stage;arrive(home.n,mooring().x,mooring().y);globalThis.m=home.from');assert(g('m')===2);
g('cargo=30;fly(3,()=>!cargo)');assert(g('home.suns===2&&home.from===0&&said.some(t=>/First light from Dusk/.test(t))'),g('said.join("|")'));
// Also when a courier takes all of it, and then the next load is not from there.
g('home.suns=0;home.used=20;home.crew={guard:1,courier:20};home.called=0;bare();at(0,.6,2,20);home.from=2;fly(1);sendCourier();fly(60,()=>home.sent)');
assert(g('!cargo&&home.sent===20&&home.suns===2&&home.from===0&&said.some(t=>/^First light from Dusk/.test(t))'),g('JSON.stringify([cargo,home.sent,home.suns,home.from,said])'));
g('fly(60,()=>!runner);home.crew={guard:1};home.used=0;home.from=0');
console.log('PASS Dusk');

// Pulse: the line moves with time, the same time for everybody. Armour does not stop a flare.
const line=(turn,arm)=>g(`decide(["sunshine",{seconds:.1,chance:1,awake:99,docked:0,shade:0}],["pilot",{load:0,sunlight:0,health:1,armour:${arm},trips:1}],["place",{sun:.4,home:9,surface:9e4,of:2,turn:${turn}}]).line[0].at`);
const rest=g('law.sun[2].rest'),peak=(1+rest)/2;
assert(line(.1,0)<.3&&line(peak,0)>line(.1,0)+.2&&line(peak,4)>.3&&line(.999,0)<line(.1,0)+.02);
g(`bare();time=0;at(2,.3);home.arm=0;globalThis.quiet=fly(200,()=>vital<1)`);
between(g('quiet'),rest*g('law.sun[2].beat')-2,g('law.sun[2].beat')*peak,'the first flare');assert(g('said.some(t=>/flare in \\d+ seconds/.test(t))'),g('said.join("|")'));
const gold=turn=>g(`(()=>{let n=0;for(let i=0;i<400;i++)n+=(decide(["sunshine",{seconds:.1,chance:i/400,awake:99,docked:0,shade:0}],["pilot",{load:0,sunlight:0,health:1,armour:0,trips:1}],["place",{sun:.3,home:9,surface:9e4,of:2,turn:${turn}}])['sunlight-falls']||[]).length;return n})()`);
assert(gold(.02)>gold(rest/2)&&gold(rest/2)>gold(rest-.02)&&gold(peak)===0);
console.log('PASS Pulse');

// Hollow: the load decides how deep one may be.
const hold=(r,load,s=6)=>g(`(()=>{at(3,${r},1,${load});vital=1;const a=share();fly(${s});return a-share()})()`);
g('bare()');assert(Math.abs(hold(.4,20))<.002,'a light spirit holds its place');assert(hold(.25,900,3)>.005,'a heavy one slides');assert(g('cargo<800&&said.some(t=>/Too heavy/.test(t))'),g('cargo+said.join("|")'));
g('at(3,.32,1,500);headHome();fly(200,()=>share()>.9)');assert(g('sunHere(me.x,me.y).k===3&&share()>.9&&cargo>5&&cargo<450'),'it lets go of the light, and then of the spirit: '+g('JSON.stringify([share(),cargo,said])'));
g('at(3,.1,1,100);fly(60,()=>port)');assert(g('port===home.n&&cargo===0&&said.some(t=>/swallowed/.test(t))'),g('said.join("|")'));
console.log('PASS Hollow');

// Gates stay within one sun.
g('at(1,.5);globalThis.gate=waygate(stage);resetFlight(gate.x,gate.y);openGate()');assert.equal(g('visible'),'gate');
const dial=n=>{g(`$("gateDest").value=${JSON.stringify(n)};$("gateForm").onsubmit({preventDefault(){}})`);return g('$("gateError").textContent')};
assert.match(dial(g('gateCode(tile(6,2))')),/do not reach across/);assert.match(dial(g('gateCode(squareAt(suns[1].x,suns[1].y))')),/no such gate/);
dial(g('globalThis.goal=squareAt(suns[1].x+3,suns[1].y-2);gateCode(goal)'));g('fly(2)');assert(g('stage===goal&&!visible'));
// To the own planet it does, with the light, and that light still counts as light of that sun.
g('at(1,.5,0,90);home.from=2;home.suns=0;globalThis.gate=waygate(stage);resetFlight(gate.x,gate.y);shards=10;openGate()');assert.match(dial(g('gateCode(goal)')),/empty hands/);
g('travel(home.n,comeHome)');assert(g('stage===home.n&&cargo===90'));g('fly(.5)');assert(g('cargo===0&&shards===100&&home.suns===2&&home.from===0&&said.some(t=>/First light from Dusk/.test(t))'),g('said.join("|")'));
console.log('PASS gates, and home from another sun');

// A flight goes on where it stopped, also out in the dark.
for(const place of ['at(3,.6,2,77)','at(1,1.3,2,77);home.from=2']){
 const disk=shelf(),a=start(disk);a(place+';fly(.1);saveHome()');const b=start(disk);
 assert(b('stage')===a('stage')&&Math.abs(b('me.x')-a('me.x'))<1.1&&b('cargo')===a('cargo')&&b('home.from')===a('home.from'),place)
}
console.log('PASS flights that go on far from home');
