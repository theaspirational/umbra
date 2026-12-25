// SPDX-License-Identifier: MPL-2.0
// Planets are solid, heavy, turn, and stand on orbits, the same for everybody.
const load=require('./compat.cjs'),assert=require('node:assert/strict'),file=process.argv[2];
let stamp=10000,wall=1.8e12;
class Clock extends Date{static now(){return wall}}
const start=()=>{const g=load(file,null,'https://pilot.example/',{performance:{now:()=>stamp},Date:Clock,Math:Object.assign(Object.create(Math,Object.getOwnPropertyDescriptors(Math)),{random:()=>.999})});
 g('W=390;H=844;scale=viewScale=.6;centX=195;centY=440;online=false;settle();compete=()=>{};arrived=()=>{};learned.add("map")');return g};
const grown=g=>g("home.used=60;home.shown=shards=4000;home.trips=9;home.crew={guard:61};belts.clear();enterHome()");
const fly=(g,s,each='')=>{for(let i=0;i<s*30;i++){stamp+=1000/30;g(`for(let i=0;i<3;i++)flight(1/90);${each}`)}};
const height="(q=>hypot(me.x-q.x,me.y-q.y)-radius())(away())";

// From every side to every other the way leads around, and it ends where it was meant to.
for(const big of [false,true]){
 const g=start();if(big)grown(g);assert.equal(g('radius()'),big?300:120);
 g('belts.set(stage,Object.assign([],{h:habitat(stage)}));globalThis.spotAt=(a,h)=>(q=>({x:q.x+(radius()+h)*cos(a),y:q.y+(radius()+h)*sin(a)}))(away())');
 for(let i=0;i<8;i++)for(const turn of [Math.PI,2.6,.7]){
  g(`(p=>resetFlight(p.x,p.y))(spotAt(${i*.785},260));port=0;globalThis.lowest=1e9;globalThis.end=spotAt(${i*.785+turn},260);steerTo(end);end.x+=gX()-me.x;end.y+=gY()-me.y`);
  fly(g,big?11:8,`lowest=min(lowest,${height})`);
  assert(g("lowest")>=17.9,'into the ground: '+g("lowest"));assert(g('hypot(gX()-end.x,gY()-end.y)')<3,'never arrived: '+g('hypot(gX()-end.x,gY()-end.y)')+' '+[big,i,turn])
 }
 // A tap on the ground of a planet, or a flight straight home, never leads inside either.
 g('(p=>resetFlight(p.x,p.y))(spotAt(2,900));lowest=1e9;goHome()');fly(g,14,`lowest=min(lowest,${height})`);assert(g("lowest")>17&&g('port===home.n'),'home from the far side');
}
console.log('PASS nobody flies through a planet, and every way around it arrives');

// Falling is quicker than climbing, more so at a big planet, and whoever stops stays.
const time=(g,from,to)=>{g(`(p=>resetFlight(p.x,p.y))(spotAt(1,${from}));port=0;steerTo(spotAt(1,${to}))`);const t=g('age');for(let i=0;i<900&&g('!!target');i++)fly(g,1/30);return g('age')-t};
const costs=[false,true].map(big=>{const g=start();if(big)grown(g);g('belts.set(stage,Object.assign([],{h:habitat(stage)}));globalThis.spotAt=(a,h)=>(q=>({x:q.x+(radius()+h)*cos(a),y:q.y+(radius()+h)*sin(a)}))(away())');
 const up=time(g,120,700),down=time(g,700,120);assert(up>down);
 g('(p=>resetFlight(p.x,p.y))(spotAt(1,160))');const x=g('[me.x,me.y]');fly(g,3);assert.deepEqual([...g('[me.x,me.y]')],[...x],'it holds its place');
 return[up,down]});
assert(costs[1][0]-costs[1][1]>costs[0][0]-costs[0][1]&&costs[1][0]/costs[1][1]<1.6,'a pull, not a wall: '+costs);
console.log('PASS weight:',costs.map(([u,d],i)=>['small','big'][i]+' planet, up '+u.toFixed(1)+' s, down '+d.toFixed(1)+' s').join('; '));

// Raiders have to go around as well, and still find you.
{const g=start();g(`sector(tile(-5,2));keepLook(lookOf('x',1,{n:stage,at:[0,0],name:'Rock',size:118}));belts.set(stage,Object.assign([],{h:habitat(stage)}));globalThis.q=looks.get('x');resetFlight(q.x+500,q.y);port=0;cargo=80;raider({strength:99,speed:300});hunters[0].x=q.x-600;hunters[0].y=q.y+3;globalThis.lowest=1e9`);
 fly(g,9,'if(hunters.length)lowest=min(lowest,hypot(hunters[0].x-q.x,hunters[0].y-q.y)-q.r)');
 assert(g('lowest')>=11.9&&g('lowest')<60,'a raider in the ground: '+g('lowest'));assert(g('cargo<80'),'it was held up for ever')}
console.log('PASS raiders go around too');

// The clock turns the planets, so two devices see the same side, and a day has an end.
{const a=start(),b=start();assert.equal(a('spinOf(77)'),b('spinOf(77)'));const s=a('spinOf(77)'),d=a('dayOf(77)')*1000;wall+=d/4;assert(Math.abs((a('spinOf(77)')-s+7)%(2*Math.PI)-(Math.PI/2+7)%(2*Math.PI))<1e-3);wall+=d*.75;assert(Math.abs(a('spinOf(77)')-s)<1e-3);
 assert(a('homeSquares.every(n=>dayOf(n)>=130&&dayOf(n)<230)'));
 // Day is on the side of the sun: a step that way comes nearer to it.
 assert(a('homeSquares.every(n=>{const p={x:300,y:-200},s=sunwardFrom(n,p),d=(x,y)=>hypot(gx(n)*span+x,gy(n)*span+y);return d(p.x+cos(s),p.y+sin(s))<d(p.x,p.y)-.999})'))}
console.log('PASS one day for everybody, with the sun on its bright side');

// A relic under a planet lies beside it instead, and planets of friends make room for each other.
{const g=start();let hidden=0;
 for(const n of g('homeSquares').filter((_,i)=>i%3===0)){
  g(`home.n=${n};home.id='abcdefgh'+String(${n}).padStart(4,'0');home.shown=4000;enterHome();artifact=null;archive.clear();belts.set(stage,Object.assign([],{h:habitat(stage)}));flight(1/90)`);
  assert(g('distance(artifact,away())>=radius()+100'),'a relic in the ground of '+n);if(g('distance(relic(stage),away())<radius()+100'))hidden++}
 assert(hidden>0,'the case was never met');
 g("for(let i=0;i<5;i++)keepLook(lookOf('p'+i,1,{n:home.n,at:[placeOf(home).x,placeOf(home).y],name:'P'+i,size:118}))");
 const p=JSON.parse(g('JSON.stringify([placeOf(home),...looks.values()].map(q=>[q.x,q.y]))'));
 for(const q of p)for(const r of p)if(q!==r)assert(Math.hypot(q[0]-r[0],q[1]-r[1])>600,'two planets touch')}
console.log('PASS relics stay in reach, planets in one square keep apart');
