// SPDX-License-Identifier: MPL-2.0
// Holds the rules against v4.1.0, where the same decisions were still code, on a
// planet where no familiar works yet and no gatherer comes, by a pilot who needs no lesson, and
// the two engines against each other. No wave sets out for the planet either.
const load=require('./compat.cjs'),assert=require('node:assert/strict'),zlib=require('node:zlib'),fs=require('node:fs');
const [,,file,before,minutes=4,seeds=3,first=1]=process.argv;
const mulberry=a=>()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
function open(path,seed,extras={},patch=s=>s,planet=null){
 const maths=Object.create(Math);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];let dice=mulberry(seed);maths.random=()=>dice();
 let html=fs.readFileSync(path,'utf8'),m=html.match(/const packed='([^']+)'/)[1];
 html=html.replace(m,()=>zlib.deflateSync(patch(zlib.inflateSync(Buffer.from(m,'base64')).toString())).toString('base64'));
 const g=load(path,html,'https://pilot.example/',{Math:maths,performance:{now:()=>1e4},crypto:{getRandomValues:a=>a.fill(seed*7919+1)},...planet&&{localStorage:{getItem:k=>k.endsWith('/home')?planet:null,setItem(){}}},...extras});
 g('W=800;H=600;centX=400;centY=339;scale=viewScale=1;online=false;settle()');
 dice=mulberry(seed); // loading the code and choosing a planet rolled them too
 return g
}
// The old game rolls its dice in the middle of a condition. Both get the same roll for the same moment.
const dice="()=>{let x=sin(age*12.9898)*43758.5453;return x-floor(x)}";
const old=(seed,extras)=>open(before,seed,extras,s=>{
 for(const [a,b] of [['random()<dt*peril','ROLL()<dt*peril'],['random()<dt*rayRate','ROLL()<dt*rayRate']]){assert.equal(s.split(a).length,2,a);s=s.replace(a,b)}
 return s.replace('(()=>{','(()=>{\nconst ROLL='+dice+';')
});
// What 4.16 changed about planets, taken back.
const WORLD="enact({...RULES,planet:RULES.planet.replace('(size (start 120) (more 32.5) (light 20) (most 300))','(size (start 46) (more 13) (light 20) (most 118))').replace('(ground 0.4)','(ground 0)')});onOrbit=(n,p)=>p;bodies=()=>[];Object.assign(placeOf(home),{...placeOf({n:home.n,id:'before'})});";
// The new game knows more squares to live in, so both get the planet that the old one chose.
// Its planet is as small as it was, off the orbits, without weight and no obstacle: see WORLD.
const same=(seed,extras,planet)=>{const g=open(file,seed,extras,s=>s,planet);g(WORLD+'enterHome();novice=()=>false;home.crew={};compete=()=>{};arrived=()=>{};pace=0;exact=v=>v;roll='+dice);return g};
// A pilot of few habits: out, gather, home, spend. It looks only at what both games have.
const pilot=bold=>`globalThis.fly=(function(){
 let plan='out',goal,until=0,think=0,draw=0,turn=()=>{draw=(draw*16807+11)%2147483647;return draw/2147483647};
 return{hot:0,log:{trips:0,stolen:0,burned:0,raids:0,minutes:0},step(dt){
  let L=this.log,h0=hunters.length,c0=cargo,s0=shards,a0=age;
  flight(dt);L.minutes+=dt/60;
  if(hunters.length>h0)L.raids++;if(hunters.some(h=>h.loot&&!h.seen&&(h.seen=1)))L.stolen++;if(shards>s0)L.trips++;if(flash.startsWith('Burned')&&notice>3.9&&age>this.hot)L.burned++,this.hot=age+3;
  if((think-=dt)>0)return;think=.4+.4*turn();moved=true;
  if(plan==='out'){if(!port&&distance(me,planetAt(stage))<900&&stage===home.n&&!cargo&&until>age)return;
   if(port)forge();
   let r=${bold?'[.62,.42,.3,.2,.11]':'[.8,.62,.45,.33,.2]'}[min(4,home.arm+floor(turn()*2))],a=atan2(gy(home.n),gx(home.n))+(turn()-.5)*1.6;goal=[r*rim*span*cos(a),r*rim*span*sin(a)];plan='go'}
  let at={x:goal[0]-gx(stage)*span,y:goal[1]-gy(stage)*span};
  if(plan==='go'){steerTo(at);boostFinger=me.energy>.5?1:null;if(distance(at,me)<500){plan='get';until=age+40+50*turn()}if(!${bold}&&vital<.5)plan='back'}
  else if(plan==='get'){boostFinger=null;let q=rays[0]||drops.find(d=>d.n===stage)||belt(stage).filter(q=>q.hp&&distance(q,me)<1500).sort((p,q)=>distance(p,me)-distance(q,me))[0];if(q)steerTo(q);if(age>until||!${bold}&&vital<.45||cargo>400)plan='back'}
  else if(plan==='back'){if(!homing)headHome();boostFinger=hunters.length&&me.energy>.2?1:null;if(!cargo){if(!homing&&!target&&!port)steerTo(mooring());if(port){plan='out'}else if(stage!==home.n)headHome()}}
 }}})()`;
const look='JSON.stringify([stage,me.x,me.y,me.energy,cargo,rare,vital,shards,home.arm,home.shown,home.trips||0,hunters.map(h=>[h.x,h.y,h.hp,h.loot,h.speed]),drops.length,rays.length,port])';
const apart=(a,b,path='')=>{ // where two states differ by more than the last digits of a number
 if(Array.isArray(a)){if(a.length!==b?.length)return path+' length '+a.length+' / '+b?.length;for(let i=0;i<a.length;i++){let d=apart(a[i],b[i],path+'.'+i);if(d)return d}return''}
 return a===b||Math.abs(a-b)<=1e-6*Math.max(1,Math.abs(a))?'':path+' '+a+' / '+b
};
module.exports={open,old,same,WORLD,pilot,look,apart};
if(require.main===module){
let sum=[],total=0;
for(let seed=+first;seed<+first+ +seeds;seed++){
 const a=old(seed),b=same(seed,{},a('JSON.stringify(home)'));a(pilot(seed%2));b(pilot(seed%2));
 for(let i=0;i<minutes*60*5;i++){
  a('for(let i=0;i<18;i++)fly.step(1/90)');b('for(let i=0;i<18;i++)fly.step(1/90)');
  const d=apart(JSON.parse(a(look)),JSON.parse(b(look)));
  if(d){console.log('seed',seed,'after',(i/5).toFixed(1),'s:',d,a(look).slice(0,400),b(look).slice(0,400));process.exitCode=1;break}
 }
 sum.push(JSON.parse(b('JSON.stringify(fly.log)')));total+=b('wealth()')
}
const count=k=>sum.reduce((a,l)=>a+l[k],0);
assert(!process.exitCode,'the flights drift apart');
console.log('PASS',Math.round(count('minutes')),'minutes of flight as in v4.1.0, step by step:',count('trips'),'trips,',total,'light,',count('raids'),'raiders,',count('stolen'),'thefts,',count('burned'),'burned out')
}
