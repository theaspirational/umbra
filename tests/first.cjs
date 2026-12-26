// SPDX-License-Identifier: MPL-2.0
// The first minutes: one thing at a time, and no way to get stuck beside the planet.
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2];
let stamp=10000;
const shelf=()=>{const m=new Map;return{m,getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
const calm=Object.create(Math,{random:{value:()=>.999}}); // no raiders by chance
for(const name of Object.getOwnPropertyNames(Math))if(name!=='random')calm[name]=Math[name];
function start(disk=shelf(),[W,H]=[390,844]){
 const g=load(file,null,'https://pilot.example/',{localStorage:disk,performance:{now:()=>stamp},Math:calm});
 g(`online=false;W=${W};H=${H};portrait=W<H*.93;compact=W<750||H<510;scale=viewScale=max(.49,min(1.48,H/765,W/(portrait?664:1150)));centX=W/2;centY=H*.56;canvas.setPointerCapture=()=>{};$('chat').hidden=true;settle()`);
 return g
}
const cue=g=>JSON.parse(g('JSON.stringify((c=>c&&{...c,at:c.spot&&c.spot.x!==undefined?[sx(c.spot.x),sy(c.spot.y)]:null})(cue()||null))'));
const fly=(g,s,n=30)=>{for(let i=0;i<s*n;i++){stamp+=1000/n;g(`for(let i=0;i<3;i++)flight(1/${3*n});cue()`)}};
const tap=(g,x,y)=>{stamp+=900;g(`for(const fn of [startTouch,endTouch])fn({type:'pointerup',pointerId:1,clientX:${x},clientY:${y},button:0})`)};
const early=g=>g("['switch','crew','forge','nest','boost'].filter(tooEarly).join()");

// Nothing but the planet, the spirit and one place to tap, on a phone and on a wide screen.
for(const size of [[390,844],[320,568],[844,390],[1440,900]])for(let i=0;i<12;i++){
 const g=start(shelf(),size);fly(g,3);
 assert.equal(early(g),'switch,crew,forge,nest,boost');
 const c=cue(g);assert(c&&c.id==='fly'&&c.words>0,'the first cue');
 assert(c.at[0]>=40&&c.at[0]<=size[0]-40&&c.at[1]>30&&c.at[1]<size[1]-60,'it is on the screen: '+c.at+' of '+size);
 assert(g(`(p=>hypot(p.x-(${c.at[0]}-centX)/viewScale-cx,p.y-(${c.at[1]}-centY)/viewScale-cy))(planetAt(stage))>radius()+20`),'and not on the planet');
}
console.log('PASS one place to tap on every screen');

// A tap beside the planet leaves home, whichever side it is on. A tap on it only says what it is.
for(let a=0;a<8;a++){
 const g=start();fly(g,2);
 const [x,y]=g(`(p=>[sx(p.x)+105*cos(${a*Math.PI/4+.2}),sy(p.y)+105*sin(${a*Math.PI/4+.2})])(planetAt(stage))`);
 tap(g,x,y);fly(g,4);assert(g("!port&&visible===''"),'stuck at home after a tap at '+a)
}
// The same for a guest at the planet of somebody else, on the other side: next door one flies.
for(let a=0;a<4;a++){
 const g=start();g("home.trips=3;home.shown=shards=40;home.used=3;home.crew={guard:4};looks.set('x',lookOf('x',1,{n:tile(gx(home.n)<0?6:-6,2),at:[300,-400],name:'Friend',size:80,glow:2,crew:{guard:2},grown:[],moons:[]}));goThere(looks.get('x'))");
 fly(g,2);assert(g("guest&&guest.name==='Friend'"));
 tap(g,...g(`[sx(guest.x)+(guest.r+40)*viewScale*cos(${a*Math.PI/2+.4}),sy(guest.y)+(guest.r+40)*viewScale*sin(${a*Math.PI/2+.4})]`));fly(g,4);assert(g("!guest&&visible===''"),'stuck at a friend after a tap at '+a)
}
const q=start();fly(q,2);tap(q,...q('(p=>[sx(p.x),sy(p.y)])(planetAt(stage))'));fly(q,1);
assert(q("port&&visible===''")&&/bring it light/.test(q('flash')));
// Straight on with empty hands: the way home shows before the dark does.
for(const [x,y] of [[1,0],[-1,0],[0,1],[0,-1]]){
 const g=start();fly(g,2);let t=0;for(;t<60&&early(g).includes('nest');t++){g(`steerTo({x:me.x+${600*x},y:me.y+${600*y}});cargo=0`);fly(g,1)}
 assert(t<20&&g('!port&&vital>.9'),'no way home after '+t+' s '+g('stage'))
}
console.log('PASS every tap leads away from home');

// Whoever follows the cues has light within seconds and brings it home in the first minute.
let slowest=0;
for(let i=0;i<20;i++){
 const disk=shelf(),g=start(disk);fly(g,2);const seen=[];
 for(let k=0;k<90&&!g('home.trips&&port&&idleCount()');k++){
  const c=cue(g);
  if(c&&seen.at(-1)!==c.id)seen.push(c.id);
  if(c&&c.id==='first'){assert(!early(g).includes('crew')&&c.spot==='crew'&&g('crewTotal()===1'));g('recruit()')}
  else if(c&&c.id==='home'){assert(!early(g).includes('nest'));g('homing')||g('goHome()')}
  else if(c&&c.at&&!g('target'))g('port')||c.id==='fly'?tap(g,...c.at):g(`steerTo({x:cx+(${c.at[0]}-centX)/viewScale,y:cy+(${c.at[1]}-centY)/viewScale})`);
  fly(g,1)
 }
 const took=g('age');slowest=Math.max(slowest,took);
 assert(g('home.trips>0&&idleCount()===1')&&took<75,'the first familiar came after '+took+' s: '+seen+g('JSON.stringify([visible,port,cargo,shards,stage,me.x,me.y,planetAt(stage),waygate(stage),!!target,flash])'));
 assert(seen[0]==='fly'&&seen.includes('home')&&seen.includes('first'),seen.join());
 fly(g,2);assert.equal(cue(g).id,'job');assert(!early(g).includes('crew')&&(g('home.trips>2')||early(g).includes('switch')));
 fly(g,5);g('shareOut()');fly(g,2);assert.notEqual((cue(g)||{}).id,'job')
}
console.log(`PASS from the first tap to the first familiar, ${slowest.toFixed(0)} s at the slowest`);

// What was done once is not pointed at again, not after a reload either.
const disk=shelf(),h=start(disk);
h("home.trips=2;shards=home.shown=40;home.used=3;home.crew={guard:2,courier:2};port=0;belts.set(home.n,Object.assign([],{h:habitat(home.n)}))");fly(h,3);
assert.equal(cue(h).id,'hire');h('recruit();learn("hire")');fly(h,1);assert.equal(cue(h).id,'job');h('shareOut();shards=0');fly(h,3);
assert.equal(cue(h).id,'map');h('setDepth(3);viewScale=.001');cue(h);h('homeView();viewScale=scale');fly(h,3);assert(!cue(h));
h('saveShards();saveHome()');const again=start(disk);fly(again,3);assert(!cue(again)&&again('learned.has("map")'));
h('sector(tile(-5,2));resetFlight(0,0);port=0;belts.set(stage,Object.assign([],{h:habitat(stage)}));cargo=60;raider({strength:14,speed:300})');fly(h,1);
assert.equal(cue(h).id,'boost');h('boostFinger=1');fly(h,.2);h('boostFinger=null');assert.notEqual((cue(h)||{}).id,'boost');
h('hunters=[];cargo=0');fly(h,.3);h('cargo=60');fly(h,2);assert.equal(cue(h).id,'courier');h('sendCourier()');fly(h,1);assert(!cue(h));
// One that is ignored gives up.
const deaf=start();deaf("home.trips=2;shards=home.shown=90;home.used=8;home.crew={guard:9};belts.set(home.n,Object.assign([],{h:habitat(home.n)}))");deaf('learn("hire")');
for(let i=0;i<3;i++){deaf('port=home.n');fly(deaf,6);assert.equal(cue(deaf).id,'armour');deaf('visible="help"');deaf('cue();visible=""')}
fly(deaf,3);assert.notEqual((cue(deaf)||{}).id,'armour');

// Who comes from 4.1 finds every button, and is told only what is new.
const old=shelf();
old.setItem('umbra/p3/rings/home',JSON.stringify({n:h('home.n'),name:'Old',shards:420,spent:340,shown:760,grown:[{k:0,l:3},{k:3,l:2}],used:8,arm:2,trips:14,met:1,flew:2,at:0}));
const v=start(old),bare="belts.set(home.n,Object.assign([],{h:habitat(home.n)}))";v(bare);fly(v,3); // no rock drifts to the door
assert.equal(early(v),'');assert.equal(cue(v).id,'job');
v('shareOut()');fly(v,1);assert.equal(cue(v).id,'hire','that they cost light now');for(let i=0;i<20&&(cue(v)||{}).id!=='suns';i++){v('shareOut();learn("hire")');v(bare);fly(v,1)}
assert.equal(cue(v).id,'suns');
// Another planet of the same pilot does not teach flying again.
v('makePlanet("Two")');v(bare);fly(v,2);assert(v('home.trips===0&&!novice()'));
console.log('PASS nothing is said twice, and nothing to an old hand')
