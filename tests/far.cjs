// SPDX-License-Identifier: MPL-2.0
// A bot with human-like delays flies to the other suns and back, and the table says what that brings.
// The numbers in the README come from here. It is a simulation, not data from players.
//   python3 cljs.py tests && node tests/far.cjs .dev/tests.html [trips a row] [rows] [rules as JSON: {"file":"text"}, or 0] [gates: 1 goes home through the nearest gate]
const {Worker,isMainThread,workerData,parentPort}=require('node:worker_threads'),load=require('./compat.cjs');

// Sun, how close the bot dares to go there, when to turn back, armour.
const ROWS=[['Dusk, no armour',1,.42,120,0],['Dusk, a big load',1,.42,400,0],['Pulse, no armour',2,.3,160,0],['Pulse, armour 2',2,.22,260,2],['Pulse, armour 4',2,.12,400,4],
 ['Hollow, staying high',3,.55,300,0],['Hollow, diving',3,.2,300,0],['Hollow, diving for more',3,.2,600,0]];

const bot=`globalThis.bot={log:[],wait:0,phase:'home',pass(){ // home through the gate of this square, or toward it first: two seconds to tap it and choose, while the flight stands still
 const t=this.cur;if(pendingGate)return true;const w=waygate(stage);if(w.y>1e5||home.n===stage&&distance(me,away())<2500)return false;
 openGate();travel(home.n,comeHome);if(!t.asked||t.t-t.asked>4)t.t+=2;t.asked=t.t;return true},
step(K,DEEP,FULL,dt,GATES){
 const B=this,s=suns[K],rule=B.rule||=law.sun[K],reach=s.reach*span;let t=B.cur;flight(dt);if(shots.length>6)shots.length=0;if(sparks.length>30)sparks.length=0;
 const X=gX()-s.x*span,Y=gY()-s.y*span,r=hypot(X,Y)/reach;
 if(t){t.t+=dt;if(hunters.length>B.h)t.raids++;B.h=hunters.length;let l=hunters.reduce((a,h)=>a+h.loot,0);if(l>B.l)t.lost+=l-B.l;B.l=l;if(cargo>t.top)t.top=cargo;
  if(B.phase!=='near'&&!t.there&&r<1){t.there=t.t;t.landed=cargo}
  if(weather.out>500)t.dark+=dt;
  if(home.trips!==B.tr||(B.phase!=='near'&&port&&!cargo)){t.burn=home.trips===B.tr?1:0;t.got=wealth()-B.sh;t.from=B.phase+(t.burn?': '+flash.split(' · ')[0]:'');B.log.push(t);B.cur=null;B.phase='home';return}}
 if((B.wait-=dt)>0)return;
 B.wait=.35+random()*.5;moved=true;
 if(B.phase==='home'){B.setup();B.tr=home.trips;B.sh=wealth();B.h=B.l=0;B.cur=t={t:0,raids:0,lost:0,burn:0,top:0,got:0,there:0,dark:0,landed:0};B.phase='near';B.nerve=.15+.4*random()}
 const near=hunters.filter(h=>!h.loot).sort((a,b)=>distance(a,me)-distance(b,me))[0];
 if(near&&!B.saw){B.saw=1;B.wait=.6+random()*1.6;B.heed=random()<.8;return}if(!hunters.length)B.saw=0;
 if(near&&B.heed&&distance(near,me)<800){let u=me.x-near.x,v=me.y-near.y,l=hypot(u,v)||1;
  // Away from it, along the way home if there is a load, and never toward a sun that bites.
  const c=sunHere(me.x,me.y),cx0=gX()-c.x*span,cy0=gY()-c.y*span,cr=hypot(cx0,cy0),bite=max(weather.line,weather.burden)+.12-sunward();u/=l;v/=l;
  if(B.phase==='back'){let q=away(),h=hypot(q.x-me.x,q.y-me.y)||1;u+=.7*(q.x-me.x)/h;v+=.7*(q.y-me.y)/h}
  if(bite>0){let k=4*bite/.12;u+=k*cx0/cr;v+=k*cy0/cr}
  l=hypot(u,v)||1;steerTo({x:me.x+u/l*900,y:me.y+v/l*900});
  boostFinger=distance(near,me)<420&&me.energy>.15?1:null;B.wait=.3;if(cargo>FULL*.6)B.phase='back';return}
 const thief=hunters.find(h=>h.loot);if(thief&&B.heed&&distance(thief,me)<800){steerTo(thief);boostFinger=me.energy>.15?1:null;B.wait=.3;return}
 boostFinger=null;
 const pick=(ok,far)=>{let best=null,d0=1e9;for(let q of rays){let d=distance(q,me);if(d<900&&d<d0&&ok(q.x,q.y)){d0=d;best={x:q.x+q.vx*d/300,y:q.y+q.vy*d/300}}}
  if(!best)for(let q of drops)if(q.n===stage){let d=distance(q,me);if(d<500&&d<d0){d0=d;best=q}}
  if(!best){let m=null;for(let q of belt(stage))if(q.hp||age>q.reset&&q.reset!==1/0){let d=distance(me,q);if(d<d0&&ok(q.x,q.y)){d0=d;m=q}}
   if(m&&d0<far){let a=atan2(m.y-me.y,m.x-me.x),k=d0<130?0:d0-90;best={x:me.x+k*cos(a),y:me.y+k*sin(a)};if(!k){B.wait=.4;return true}}}
  if(best)steerTo(best);return!!best};
 const at=(x,y)=>hypot(gx(stage)*span+x-s.x*span,gy(stage)*span+y-s.y*span)/reach,ring=R=>{let a=atan2(Y,X)+.12/R;steerTo({x:me.x-X+cos(a)*R*reach,y:me.y-Y+sin(a)*R*reach})};
 if(B.phase==='near'){ // a first load at home, then to the edge that is closest to the sun, gathering on the way
  if(cargo>=fare(s)*1.3+8){B.phase='go';embark(s);return}
  if(!pick(()=>true,2600)){let a=atan2(s.y,s.x),R=.72*rim*span;steerTo({x:cos(a)*R-gx(stage)*span,y:sin(a)*R-gy(stage)*span})}return}
 if(B.phase==='go'){if(r<.93){B.phase='get';t.go=t.t}else{if(homing!==s&&!(rays.length&&weather.out>500))embark(s);
   if(weather.out>500&&rays.length){let q=rays.find(q=>distance(q,me)<2200);if(q&&random()<.8)steerTo({x:q.x,y:q.y})}
   boostFinger=me.energy>.5?1:null}return}
 if(B.phase==='get'){
  if(cargo>=FULL||t.t-t.go>320||vital<B.nerve){B.phase='back';return}
  if(rule.beat){const line=rule.heat*limits[home.arm],safe=line+rule.swell+.03,left=(rule.rest-turnOf(s))*rule.beat,need=max(0,safe-r)*reach/235+2+B.nerve*4;
   if(left<need||left<0){if(r<safe)ring(safe+.03);else pick((x,y)=>at(x,y)>safe,1500);return}
   const deep=max(DEEP,line+.03);if(!pick((x,y)=>at(x,y)>deep,1100)||r>deep+.25)if(r>deep+.06)steerTo({x:me.x-X*(1-(deep+.03)/r),y:me.y-Y*(1-(deep+.03)/r)});return}
  if(rule.pull){const deep=max(DEEP,weather.burden+.07);if(r<weather.burden+.03){steerTo({x:me.x+X/r*.2,y:me.y+Y/r*.2});boostFinger=me.energy>.3?1:null;return}
   if(r>deep+.2)steerTo({x:me.x-X*(1-(deep+.05)/r),y:me.y-Y*(1-(deep+.05)/r)});else if(!pick((x,y)=>at(x,y)>deep,1600))ring(deep+.08);return}
  if(r>DEEP+.2)steerTo({x:me.x-X*(1-DEEP/r),y:me.y-Y*(1-DEEP/r)});else if(!pick((x,y)=>at(x,y)>DEEP-.2,2200))ring(DEEP);return}
 if(B.phase==='back'){if(!t.left){t.left=t.t;t.full=cargo}if(GATES&&cargo&&sunHere(me.x,me.y)===s&&B.pass()){boostFinger=me.energy>.1?1:null;return}if(homing!=='home'&&!(rays.length&&weather.out>500))headHome();
  if(weather.out>500&&rays.length){let q=rays.find(q=>distance(q,me)<2200);if(q&&random()<.8)steerTo({x:q.x,y:q.y})}
  boostFinger=me.energy>.6||rule.pull&&r<weather.burden+.05&&me.energy>.1?1:null}
}}`;

function fly({file,row:[name,K,DEEP,FULL,arm],trips,seed,rules,gates}){
 const mulberry=a=>()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
 const maths=Object.create(Math),dice=mulberry(seed);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];maths.random=dice;
 const g=load(file,null,'https://pilot.example/',{Math:maths,performance:{now:()=>1e4},crypto:{getRandomValues:a=>{for(let i=0;i<a.length;i++)a[i]=dice()*4294967296;return a}}});
 g('W=393;H=780;centX=196;centY=437;scale=viewScale=.6;online=false;settle();skyTime=()=>age');
 if(rules)g(`enact({...RULES,...${rules}})`);
 g(bot);
 // A home on this side of the first sun, no more than 70 degrees from the way there.
 g(`for(let s=suns[${K}],i=0;i<500;i++){let a=atan2(gy(home.n),gx(home.n))-atan2(s.y,s.x);if(abs(atan2(sin(a),cos(a)))<1.2)break;Object.assign(home,newPlanet(''))}`);
 g(`bot.setup=()=>{enterHome();home.arm=${arm};home.trips=1;cargo=rare=0;vital=1;belts.clear();drops.length=0;home.called=1}`);
 for(let i=0;g('bot.log.length')<trips&&i<trips*900;i++)g(`for(let i=0;i<40;i++)bot.step(${K},${DEEP},${FULL},1/40,${gates})`);
 return JSON.parse(g('JSON.stringify(bot.log)'))
}
if(!isMainThread)parentPort.postMessage(fly(workerData));
else{
 const [,,file,trips=24,only,rules,gates=0]=process.argv,parts=8,cores=Math.max(1,require('node:os').availableParallelism());
 const rows=only?only.split(',').map(Number):ROWS.map((_,i)=>i);
 const jobs=Array.from({length:parts},(_,k)=>rows.map(i=>({i,file,row:ROWS[i],trips:Math.ceil(trips/parts),rules:+rules===0?undefined:rules,gates:+gates,seed:77+i*100+k}))).flat();
 const logs=[];let next=0;
 const work=async()=>{while(next<jobs.length){const j=jobs[next++];(logs[j.i]||=[j.row[0]]).push(...await new Promise((ok,no)=>new Worker(__filename,{workerData:j}).once('message',ok).once('error',no)))}};
 Promise.all(Array.from({length:cores},work)).then(()=>{
  console.log(`${'Trips by a bot'.padEnd(22)} light  minutes  a minute  there at  with  in the dark  most  raiders  robbed  lost it all  gathering`);
  for(const [name,...L] of logs.filter(Boolean)){const n=L.length,sum=k=>L.reduce((a,t)=>a+(t[k]||0),0),share=f=>(100*L.filter(f).length/n).toFixed(0)+'%',mean=k=>sum(k)/n;
   console.log(name.padEnd(22),mean('got').toFixed(0).padStart(5),(mean('t')/60).toFixed(1).padStart(8),(sum('got')/sum('t')*60).toFixed(0).padStart(9),(mean('there')/60).toFixed(1).padStart(9),mean('landed').toFixed(0).padStart(5),(mean('dark').toFixed(0)+'s').padStart(12),mean('top').toFixed(0).padStart(5),share(t=>t.raids).padStart(8),share(t=>t.lost).padStart(7),share(t=>t.burn).padStart(9),(L.reduce((a,t)=>a+(t.left||t.t)-(t.go||t.t),0)/n).toFixed(0)+'s '+(mean('full')-mean('landed')).toFixed(0),JSON.stringify(L.filter(t=>t.burn).map(t=>t.from).reduce((a,k)=>(a[k]=(a[k]||0)+1,a),{})))}
 })
}
