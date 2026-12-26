// SPDX-License-Identifier: MPL-2.0
// How often each strength of a called wave is held, by planets of different size: by the familiars
// alone, by a spirit that fights without a thought for weak spots (blunt), by one that flies to them, and with friends. The table in the README comes from here. It is a bot, not players.
//   python3 cljs.py tests && node tests/sieges.cjs .dev/tests.html [waves a cell] [crews] [strengths] [friends]
const load=require('./compat.cjs'),{fork}=require('node:child_process'),os=require('node:os');
const [,,file,runs=8,crews='3,8,18,32,50,61',levels='1,2,3,4,5,6',friends='0']=process.argv;
if(!process.send){
 const jobs=[];for(const l of levels.split(','))for(const c of crews.split(','))for(const f of friends.split(','))for(const how of +f?['fights']:['rests','blunt','fights'])jobs.push({l:+l,c:+c,f:+f,how});
 const todo=[...jobs].sort((a,b)=>b.l-a.l||b.c-a.c);
 const next=w=>{const j=todo.shift();j?w.send(j):w.kill()};
 for(let i=0;i<Math.min(os.cpus().length,jobs.length);i++){const w=fork(__filename,process.argv.slice(2));w.on('message',m=>{if(m.done)Object.assign(jobs.find(j=>j.l===m.l&&j.c===m.c&&j.f===m.f&&j.how===m.how),m);next(w)})}
 process.on('exit',()=>{
  console.log('strength  familiars  friends  spirit   held   rounds  minutes  heart left  dazed');
  for(const j of jobs)console.log(String(j.l).padStart(8),String(j.c).padStart(10),String(j.f).padStart(8),' '+j.how.padEnd(7),(Math.round(100*j.held)+'%').padStart(5),j.rounds.toFixed(1).padStart(8),(j.t/60).toFixed(1).padStart(8),(Math.round(100*j.heart)+'%').padStart(11),j.dazed.toFixed(1).padStart(6))
 })
}else{
 const mulberry=a=>()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
 process.on('message',job=>{
  const maths=Object.create(Math),dice=mulberry(job.l*1000+job.c*10+job.f);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];maths.random=dice;
  const g=load(file,null,'https://pilot.example/',{Math:maths,performance:{now:()=>1e4},crypto:{getRandomValues:a=>{for(let i=0;i<a.length;i++)a[i]=dice()*4294967296;return a}}});
  g('W=393;H=780;centX=196;centY=437;scale=viewScale=.6;online=false;settle()');
  g(`globalThis.oneSiege=(level,c,friends,fights)=>{
   const n=c-1,crew={guard:0,courier:0,lamplighter:0,gardener:0,weaver:0},jobs=['guard','weaver','guard','gardener','guard','lamplighter','courier','guard'];for(let i=0;i<c;i++)crew[jobs[i%8]]++;
   home.used=n;home.shown=8.75*n+.75*n*(n-1);home.trips=9;home.fends=5;home.strays=0;home.siege=null;home.crew=crew;shards=Math.max(400,Math.round(.6*home.shown));belts.set(home.n,Object.assign([],{h:habitat(home.n)}));
   drops.length=0;hunters.length=0;wave=null;invaders=[];enterHome();cargo=0;helpers.clear();
   if(!callWave(level))throw Error('not called');
   for(let i=0;i<friends;i++)helpers.set(i+1,shooter(i+1));
   const p=away(),all=[gunner,...helpers.values()],spots=all.map((s,i)=>({x:200*cos(i*2.4),y:200*sin(i*2.4),think:0,goal:null}));
   if(fights)port=0;
   // From where one is soft. Blunt is a player who never learned it.
   const side=q=>fights==='blunt'?null:q.kind==='shell'?q.a:q.kind==='boulder'?crackOf(q):q.kind==='squint'?q.a+PI:q.kind==='thicket'?[0,1,2].filter(k=>q.knots[k]>0).map(k=>knotOf(q,k))[0]:null;
   let last=null,dazed=0;const dt=1/30;
   while(wave&&age-wave.born<1500){age+=dt;
    // A person thinks four times a second: to the nearest one that comes, but not too close, or to a spark. And no better than so.
    if(fights)all.forEach((s,i)=>{const at=spots[i];
     if((at.think-=dt)<0){at.think=.25+.3*random();let best=null,d0=1e9;for(const q of invaders){if(q.kind==='sting'||q.far)continue;if(q.kind==='butterfly'){if(!q.state&&hypot(q.x-at.x,q.y-at.y)<400){best=q;break}continue}const own=hypot(q.x,q.y)+.6*hypot(q.x-at.x,q.y-at.y);if(own<d0){d0=own;best=q}}
      let goal=null;const e=embers.find(e=>hypot(e.x-at.x,e.y-at.y)<260);
      if(e)goal=[e.x,e.y];else if(best&&best.kind==='butterfly')goal=[best.x+best.vx*.4,best.y+best.vy*.4];else if(best&&side(best)!=null){const a=side(best)+.7*(random()-.5);goal=[best.x+220*cos(a),best.y+220*sin(a)]}
      else if(best){const l=hypot(best.x-at.x,best.y-at.y)||1,k=Math.max(0,l-(best.kind==='murk'&&fights!=='blunt'?150:300))/l;goal=[at.x+(best.x-at.x)*k+60*(random()-.5),at.y+(best.y-at.y)*k+60*(random()-.5)]}
      at.goal=goal}
     if(at.goal){const u=at.goal[0]-at.x,v=at.goal[1]-at.y,l=hypot(u,v)||1,k=Math.min(l,248*dt)/l;at.x+=u*k;at.y+=v*k}
     if(i===0){me.x=p.x+at.x;me.y=p.y+at.y}else{s.x=at.x;s.y=at.y}
     if(i&&isFull(s)&&invaders.filter(q=>apartFrom(s,q)<430).length>3)setOff(p,s,invaders,hurt);
     if(!i&&isFull(gunner)&&invaders.filter(q=>apartFrom(gunner,q)<430).length>3)wantsBurst=true});
    if(isDazed(gunner))dazed+=dt;
    last={k:wave.round,heart:wave.heart/wave.full,t:age-wave.born};
    defend(dt);chores(dt)}
   const r=home.sieges[level-1];return{held:flash.includes(' held · ')?1:0,rounds:last.k,t:last.t,heart:last.heart,dazed}}`.replace(/isFull/g,'full').replace(/isDazed/g,'dazedNow'));
  g('globalThis.dazedNow=s=>age<s.dazed');
  const sum={held:0,rounds:0,t:0,heart:0,dazed:0};
  for(let i=0;i<runs;i++){const r=JSON.parse(g(`JSON.stringify(oneSiege(${job.l},${job.c},${job.f},${JSON.stringify(job.how==='rests'?'':job.how)}))`));for(const k in sum)sum[k]+=r[k]/runs}
  process.send({...job,...sum,done:1})
 });
 process.send({ready:1})
}
