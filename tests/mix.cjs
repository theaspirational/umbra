// SPDX-License-Identifier: MPL-2.0
// Everything in one flight: raiders, familiars, linked devices, other suns, other planets.
const net=require('./net.cjs'),assert=require('node:assert/strict'),file=process.argv[2];
const both=(...G)=>G.map(g=>g('JSON.stringify([shards,home.sent,cargo,stage,home.from,home.suns])'));
const fly=async(s,...G)=>{for(let i=0;i<s*8;i++){for(const g of G)g('for(let i=0;i<6;i++)flight(1/48)');await net.pass(120)}};
(async()=>{
 const A=await net.open(file),bare=g=>g("for(const s of suns)for(let i=-9;i<10;i++)for(let j=-9;j<10;j++){const n=squareAt(s.x+i,s.y+j);if(!inDark(n))belts.set(n,Object.assign([],{h:habitat(n)}))}random=()=>.999");
 A('home.trips=5;shards=home.shown=600;home.used=22;home.crew={guard:6,courier:12,lamplighter:0,gardener:0,weaver:5};saveShards();saveHome()');
 const B=await net.open(file,{kind:'laptop'});for(const g of [A,B])bare(g);
 A('takeTurn();startPair()');await net.until(9000,()=>A('!!pair&&lanes.has(pair.code)'),'a code');
 B(`join(readCode(${JSON.stringify(A('pageLink(pair.code)'))}))`);await net.until(15000,()=>B('!!link&&(!link.fresh||!!offer)'),'a link');B("offer&&$('take').onclick()");
 await net.until(20000,()=>B('shards===600')&&A('!resting()')!==B('!resting()'),'one planet on both');

 // A courier is on its way with a part of the load, a raider has another part, and the other device takes over.
 for(let round=0;round<4;round++){
  const [g,h]=A('resting()')?[B,A]:[A,B],had=g('shards');
  g('arrive(tile(-4,3),0,0);port=0;moved=true;cargo=300;rare=40;home.called=0');await fly(.5,g);
  g('sendCourier()');for(let i=0;i<120&&!g('home.sent');i++)await fly(.25,g);
  const part=g('home.sent');assert(part>10&&g('cargo')===300-part,both(A,B).join());
  g('raider({strength:14,speed:400});hunters[0].x=me.x+30;hunters[0].y=me.y;hunters[0].hp=99');await fly(.3,g);
  const left=g('cargo');assert(left<300-part&&g('hunters[0].loot')===300-part-left);
  if(round%2)await fly(1,g);
  h('takeTurn()');await net.until(20000,()=>h('!resting()')&&g('resting()')&&h('cargo')===left,'the flight on the other device: '+both(A,B));
  await fly(12,A,B);
  assert.equal(h('shards'),had+part,'the light of the courier is there once');assert.equal(h('home.sent'),0);assert(h('!runner&&!hunters.length'));
  await net.until(20000,()=>g('shards')===had+part,'and the other device knows');
  if(round<2)continue;
  // Back again at once: what this device remembers of its own courier does not bring the light twice.
  g('takeTurn()');await net.until(20000,()=>g('!resting()')&&h('resting()'),'back');await fly(12,A,B);
  assert.equal(g('shards'),had+part,'not twice');assert(g('!runner'))
 }
 console.log('PASS a courier, a thief and a change of devices, and all light is counted once');

 // From Dusk with a raider behind, over to the other device, through the dark and home.
 const [g,h]=A('resting()')?[B,A]:[A,B],had=g('shards');
 g('(s=>arrive(squareAt(s.x,s.y+4),0,0))(suns[1]);port=0;moved=true;hunters=[];cargo=200;rare=0;home.from=2;home.suns=0;home.crew={guard:6}');await fly(.4,g);
 g('raider({strength:9,speed:330})');await fly(.6,g);assert(g('sunHere(me.x,me.y).k===1&&hunters.length===1'));
 h('takeTurn()');await net.until(20000,()=>h('!resting()')&&g('resting()')&&h('cargo')>100,'at Dusk on the other device');
 assert(h('sunHere(me.x,me.y).k===1&&home.from===2&&!hunters.length'),both(A,B).join());
 // Home may lie on the far side of the first sun, and the dark burns more of the load then.
 h('headHome()');for(let i=0;i<200&&h('cargo');i++)await fly(5,h);
 assert(h('home.suns===2&&home.from===0')&&h('shards')>had+20,both(A,B).join());
 await net.until(20000,()=>g('home.suns===2')&&g('shards')===h('shards'),'its first light on both: '+both(A,B));
 console.log('PASS from another sun home, begun on one device and finished on the other');

 // Another planet while a guard still has a raider to shoot, and back: nobody comes along.
 h('hunters=[];raider({strength:20,speed:300});makePlanet("Two")');await fly(1,h);assert(h('!hunters.length&&!bolts.length&&!runner&&others.size===1&&shards<30'));
 h('travelTo([...others.keys()][0])');await fly(2,h);assert(h('shards')===g('shards')||h('others.size===1'));
 console.log('PASS another planet in the middle of a fight');
 process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
