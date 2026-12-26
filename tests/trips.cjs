// SPDX-License-Identifier: MPL-2.0
// A bot with human-like delays flies whole trips, and the table says what they bring.
// The numbers in the README come from here. It is a simulation, not data from players.
//   python3 cljs.py tests && node tests/trips.cjs .dev/tests.html [trips a row] ['{"guard":1}'] [rows] [race: 0 leaves rich places to the gatherers] [gates: 1 goes home through the nearest gate]
const {Worker,isMainThread,workerData,parentPort}=require('node:worker_threads'),load=require('./compat.cjs');

// How far out (1 is the edge), when to turn back, armour.
const PLACES=[['Rim, no armour',.85,40,0],['Middle Ring, no armour',.5,90,0],['Inner edge, armour 1',.36,150,1],['Sun Ring, armour 2',.26,250,2],['Sun Ring, armour 3',.16,350,3],['Beside the sun, armour 4',.11,400,4],
 ['Around home, no armour',0,30,0],['Past the line, armour 2',.18,250,2]];

const bot=`globalThis.bot={log:[],wait:0,phase:'home',saw:0,heed:1,pass(){ // home through the gate of this square, or toward it first: two seconds to tap it and choose, while the flight stands still
 const t=this.cur;if(pendingGate)return true;const w=waygate(stage);if(w.y>1e5||distance(me,away())<distance(me,w)+1500)return false;
 openGate();travel(home.n,comeHome);if(!t.asked||t.t-t.asked>4)t.t+=2;t.asked=t.t;return true},
step(X,FULL,dt,RACE,GATES){ // X 0 is the home square
 const B=this,has=typeof umbraDoor.sendCourier==='function',all=()=>wealth()+(has?home.sent:0);
 let t=B.cur;flight(dt);if(shots.length>6)shots.length=0;if(sparks.length>30)sparks.length=0;
 if(t){t.t+=dt;if(hunters.length>B.h)t.raids++;B.h=hunters.length;
  let l=hunters.reduce((a,h)=>a+h.loot,0);if(l>B.l)t.lost+=l-B.l;B.l=l;if(cargo>t.top)t.top=cargo;
  if(has&&umbraDoor.gatherers){if(gatherers.some(g=>distance(g,me)<900))t.met=1;const b=bounty;if(B.b&&B.b!==b&&B.b.rung&&B.b.mine+B.b.theirs){t.mine+=B.b.mine;t.theirs+=B.b.theirs}B.b=b}
  if(t.t<5)B.tr=home.trips;if(home.trips!==B.tr||B.phase!=='home'&&port&&!cargo&&t.t>9){t.burn=home.trips===B.tr?1:0;
   if(!B.dock)B.dock=t.t;if(t.t-B.dock<(has&&home.sent?40:0))return;
   t.got=all()-B.sh;t.t=B.dock;B.dock=0;B.log.push(t);B.cur=null;B.phase='home';return}}
 if((B.wait-=dt)>0)return;
 B.wait=.35+random()*.5;moved=true;
 if(B.phase==='home'){if(B.setup)B.setup();B.tr=home.trips;B.sh=all();B.h=B.l=B.dock=0;B.cur={t:0,raids:0,lost:0,burn:0,top:0,got:0,go:0,met:0,mine:0,theirs:0};t=B.cur;B.phase='go';B.nerve=.1+.45*random();
  let c=atan2(gy(home.n),gx(home.n))+(random()-.5)*1.1;let p=planetAt(home.n);B.goal=X?[cos(c)*X*rim*span,sin(c)*X*rim*span]:[gx(home.n)*span+p.x+(random()-.5)*2000,gy(home.n)*span+p.y+(random()-.5)*2000]}
 if(has&&courierLoad>=Math.min(30,FULL/3)&&cargo>=FULL*(B.phase==='back'||hunters.length?.3:.7))sendCourier();
 const near=hunters.filter(h=>!h.loot).sort((a,b)=>distance(a,me)-distance(b,me))[0];
 if(near&&!B.saw){B.saw=1;B.wait=.6+random()*1.6;B.heed=random()<.8;return}if(!hunters.length)B.saw=0;
 if(near&&B.heed&&distance(near,me)<800){ // run from it, boosting when it is close
  let u=me.x-near.x,v=me.y-near.y,l=hypot(u,v)||1,q=away();if(GATES&&cargo>FULL*.5){if(atGate()&&B.pass())return;if(distance(me,q)>distance(me,waygate(stage))+1500)q=waygate(stage)}let hx=q.x-me.x,hy=q.y-me.y,hl=hypot(hx,hy)||1;
  // With home in sight and guards around it, straight there.
  let k=has&&hl<2600?4:.7,ax=u/l+k*hx/hl,ay=v/l+k*hy/hl;if(GATES&&cargo>FULL*.5&&k>1){B.phase='back';if(B.pass()){boostFinger=me.energy>.15?1:null;B.wait=.3;return}}steerTo(k>1&&hl<500?mooring():{x:me.x+ax*900,y:me.y+ay*900});
  boostFinger=distance(near,me)<420&&me.energy>.15?1:null;B.wait=.3;B.phase=cargo>FULL*.5?'back':B.phase;return}
 const thief=hunters.find(h=>h.loot);if(thief&&B.heed&&distance(thief,me)<800){steerTo(thief);boostFinger=me.energy>.15?1:null;B.wait=.3;return}
 boostFinger=null;
 if(vital<B.nerve)B.phase='back';
 if(B.phase==='go'){let g={x:B.goal[0]-gx(stage)*span,y:B.goal[1]-gy(stage)*span};
  if(distance(me,g)<600){B.phase='get';t.go=t.t}else{steerTo(g);boostFinger=me.energy>.6?1:null}}
 if(B.phase==='get'){
  // A rich place that is ripe: straight there, with a boost, if the bot is one that races.
  if(RACE&&has&&umbraDoor.bounty&&age>bounty.ripe&&cargo<FULL){const q=spotHere(bounty),d=distance(me,q);if(d>bounty.r&&d<2600){steerTo(q);boostFinger=me.energy>.12?1:null;B.wait=.3;return}}
  if(cargo>=FULL||t.t-t.go>300){B.phase='back';return}
  let best=null,d0=1e9;for(let r of rays){let d=distance(r,me);if(d<700&&d<d0){d0=d;best={x:r.x+r.vx*d/300,y:r.y+r.vy*d/300}}}
  if(!best)for(let q of drops)if(q.n===stage){let d=distance(q,me);if(d<500&&d<d0){d0=d;best=q}}
  if(!best){let m=null;for(let q of belt(stage))if(q.hp||age>q.reset&&q.reset!==1/0){let d=distance(me,q);if(d<d0){d0=d;m=q}}
   if(m&&d0<2600&&hypot(gx(stage)*span+m.x,gy(stage)*span+m.y)/(rim*span)>X-.09&&(X||stage===home.n)){let a=atan2(m.y-me.y,m.x-me.x),k=d0<200?0:d0-110;best={x:me.x+k*cos(a),y:me.y+k*sin(a)};if(!k){B.wait=.4;return}}}
  if(best)steerTo(best);else if(!target){let R=X||.8,a=atan2(gy(stage)*span+me.y,gx(stage)*span+me.x)+(random()<.5?-1:1)*.12/R;if(!X){steerTo({x:B.goal[0]-gx(stage)*span,y:B.goal[1]-gy(stage)*span});return}steerTo({x:cos(a)*X*rim*span-gx(stage)*span,y:sin(a)*X*rim*span-gy(stage)*span})}
  else if(random()<.05)target=null}
 if(B.phase==='back'){let q=away();if(!(GATES&&cargo&&B.pass()))steerTo(distance(me,q)<400?mooring():q);if(!cargo&&!port&&vital>.95){B.phase='go'}if(burn(sunward())||me.energy>.7)boostFinger=me.energy>.1?1:null}
}}`;

function fly({file,place:[name,X,FULL,arm],trips,crew,seed,race,gates}){
 const mulberry=a=>()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
 const maths=Object.create(Math),dice=mulberry(seed);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];maths.random=dice;
 let square=0;
 const g=load(file,null,'https://pilot.example/',{Math:maths,performance:{now:()=>1e4},crypto:{getRandomValues:a=>{for(let i=0;i<a.length;i++)a[i]=dice()*4294967296;return a}}});
 g('W=393;H=780;centX=196;centY=437;scale=viewScale=.6;online=false;settle()');g(bot);
 // Every trip starts rested at home, with the same armour and the same familiars.
 g(`bot.setup=()=>{enterHome();home.arm=${arm};home.trips=9;cargo=rare=0;vital=1;${X?'belts.clear();':''}${crew?`home.crew=${JSON.stringify(crew)};`:''}if('shade' in umbraDoor){home.called=0;shade=skill('weaver')}}`);
 for(let i=0;g('bot.log.length')<trips&&i<trips*600;i++)g(`for(let i=0;i<45;i++)bot.step(${X},${FULL},1/45,${race},${gates})`);
 return JSON.parse(g('JSON.stringify(bot.log)'))
}
if(!isMainThread)parentPort.postMessage(fly(workerData));
else{
 const [,,file,trips=60,crew,only,race=1,gates=0]=process.argv,parts=4,cores=Math.max(1,require('node:os').availableParallelism()-1);
 const jobs=PLACES.flatMap((place,i)=>!(only?only.includes(i):i<6)?[]:Array.from({length:parts},(_,k)=>({i,file,place,trips:Math.ceil(trips/parts),crew:crew&&JSON.parse(crew),seed:77+i*100+k,race:+race,gates:+gates})));
 const logs=[];let next=0;
 const work=async()=>{while(next<jobs.length){const j=jobs[next++];(logs[j.i]||=[j.place[0]]).push(...await new Promise((ok,no)=>new Worker(__filename,{workerData:j}).once('message',ok).once('error',no)))}};
 Promise.all(Array.from({length:cores},work)).then(()=>{
  console.log(`${'Trips by a bot'.padEnd(26)} light  minutes  a minute  raiders  robbed  burned  gatherers  rich places: yours, theirs`);
  for(const [name,...L] of logs.filter(Boolean)){const n=L.length,sum=k=>L.reduce((a,t)=>a+t[k],0),share=f=>(100*L.filter(f).length/n).toFixed(0)+'%';
   console.log(name.padEnd(26),(sum('got')/n).toFixed(0).padStart(5),(sum('t')/n/60).toFixed(1).padStart(8),(sum('got')/sum('t')*60).toFixed(0).padStart(9),share(t=>t.raids).padStart(8),share(t=>t.lost).padStart(7),share(t=>t.burn).padStart(7),share(t=>t.met).padStart(10),(sum('mine')/n).toFixed(1).padStart(18),(sum('theirs')/n).toFixed(1).padStart(7))}
 })
}
