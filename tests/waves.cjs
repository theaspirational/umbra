// SPDX-License-Identifier: MPL-2.0
// Waves against planets with teams of different size and make, while the spirit is away, rests at
// home or flies at them. The table in the README comes from here. It is a simulation, not data from players.
//   python3 cljs.py tests && node tests/waves.cjs .dev/tests.html [waves a row] [crews, such as 20,45]
const load=require('./compat.cjs');
const [,,file,runs=12,crews='6,20,45,61']=process.argv;
const mulberry=a=>()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
const maths=Object.create(Math),dice=mulberry(11);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];maths.random=dice;
const g=load(file,null,'https://pilot.example/',{Math:maths,performance:{now:()=>1e4},crypto:{getRandomValues:a=>{for(let i=0;i<a.length;i++)a[i]=dice()*4294967296;return a}}});
g('W=393;H=780;centX=196;centY=437;scale=viewScale=.6;online=false;settle()');
const share=(c,jobs,first={})=>{const o={guard:0,courier:0,lamplighter:0,gardener:0,weaver:0,...first},n=Object.values(first).reduce((a,b)=>a+b,0);for(let i=0;i<c-n;i++)o[jobs[i%jobs.length]]++;return o};
const teams={
 'shared out':c=>share(c,['guard','courier','lamplighter','gardener','weaver']),
 'half are guards':c=>share(c,['weaver','courier','gardener','lamplighter'],{guard:Math.ceil(c/2)}),
 'guards only':c=>share(c,['guard']),
 'weavers and couriers, one guard':c=>share(c,['weaver','courier'],{guard:1}),
 'no guards':c=>share(c,['weaver','courier','gardener','lamplighter'])
};
// One wave. The planet has grown as far as its familiars say, and keeps six tenths of all it ever got.
g(`globalThis.oneWave=(crew,c,light,luck,spirit)=>{
 const steps=c-1;
 home.used=steps;home.shown=8.75*steps+.75*steps*(steps-1);home.trips=9;home.fends=5;home.crew=crew;shards=light;belts.set(home.n,Object.assign([],{h:habitat(home.n)}));
 drops.length=0;hunters.length=0;wave=null;invaders=[];enterHome();cargo=0;
 muster(decide(['arrival',{light:90,chance:0,luck,peace:1e6}],['keep',{light,crew:c,waves:5}],['pilot',{load:0,sunlight:0,health:1,armour:0,trips:9}])['wave-comes'][0]);
 const came=wave.came;
 if(spirit!=='rests'){port=0;const p=away();me.x=p.x+(spirit==='away'?6e4:400);me.y=p.y}
 let t=0,last=null;const dt=1/30;
 while(wave&&t<400){age+=dt;t+=dt;
  if(spirit==='meets'&&invaders.length){ // at cruising speed to the nearest one
   let best=null,d0=1e9;const gap=fromSpirit();for(const q of invaders){const d=gap(q);if(d<d0){d0=d;best=q}}
   const s=spotOf(best),l=hypot(s.x-me.x,s.y-me.y)||1,v=Math.min(248*dt,Math.max(0,l-150));me.x+=(s.x-me.x)/l*v;me.y+=(s.y-me.y)/l*v}
  last={through:wave.through,lost:wave.lost};
  defend(dt);chores(dt)}
 return {came,...last,net:shards-light,held:last.through?0:1}
}`);
console.log(`${'Waves on a planet'.padEnd(52)} spirit  wave    kept  came  through  clean  knocked loose or drunk  light after it`);
for(const c of crews.split(',').map(Number))for(const [team,make] of Object.entries(teams))for(const spirit of ['away','rests','meets'])for(const [kind,luck] of [['rocks',.1],['sippers',.5],['both',.9]]){
 const steps=c-1,light=Math.max(40,Math.round(.6*(8.75*steps+.75*steps*(steps-1))));
 const sum={came:0,through:0,lost:0,net:0,held:0};
 for(let i=0;i<runs;i++){const r=JSON.parse(g(`JSON.stringify(oneWave(${JSON.stringify(make(c))},${c},${light},${luck},'${spirit}'))`));for(const k in sum)sum[k]+=r[k]/runs}
 console.log(`${c} familiars, ${team}`.padEnd(52),spirit.padEnd(7),kind.padEnd(6),String(light).padStart(5),sum.came.toFixed(0).padStart(5),((100*sum.through/sum.came).toFixed(0)+'%').padStart(8),((100*sum.held).toFixed(0)+'%').padStart(6),sum.lost.toFixed(0).padStart(23),((sum.net>0?'+':'')+sum.net.toFixed(0)).padStart(15))
}
