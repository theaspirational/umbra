// SPDX-License-Identifier: MPL-2.0
// The tail passes over to the planet: the light counts at once, only the look of
// it takes time, no light jumps or crosses the planet, and the view stays put.
//   python3 cljs.py tests && node tests/homecoming.cjs .dev/tests.html
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const file=process.argv[2];
const shelf=()=>{const m=new Map;return{m,get length(){return m.size},key:i=>[...m.keys()][i],getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
function start({disk=shelf(),still=false}={}){
 const g=load(file,null,'https://pilot.example/',{localStorage:disk,performance:{now:()=>1e4},matchMedia:q=>({matches:still&&/reduced-motion/.test(q)})});
 // One planet for every run, well inside its square: from the edge the way would lead through the cold or the next square.
 g('W=390;H=844;centX=195;centY=.56*H;portrait=compact=true;scale=viewScale=.587;online=false;home.id="bcdefghjkmnpqrst";home.n=tile(-6,2);settle();arrived=()=>{}');
 // As much of a canvas as the drawing asks for. What is drawn as a diamond is a light of the tail.
 g('globalThis.dots=[];for(const k of ["save","restore","beginPath","moveTo","lineTo","stroke","fill","fillRect","arc","translate","rotate","scale","setLineDash"])c[k]=()=>{};flare=()=>{};diamond=(x,y,r,color)=>dots.push([(x-centX)/viewScale+cx,(y-centY)/viewScale+cy,color==="#ffe2a0"])');
 // On the way home with a load and nothing gathered on the way, so many metres away, at full speed, with a flown path behind.
 g(`globalThis.bringIn=(n,gold=0,far=900,kept=300)=>{home.trips=9;home.flew=2;home.used=60;home.shown=shards=kept;belts.set(home.n,Object.assign([],{h:habitat(home.n)}));drops.length=0;hunters=[];nextFire=1e9;port=0;moved=true;
  const p=away();me.x=p.x-.8*far;me.y=p.y-.6*far;me.vx=198;me.vy=149;track=[];for(let i=125;i>0;i--)track.push({x:me.x-i*10.4,y:me.y-i*7.8+40*sin(i/9)});cargo=n;rare=gold;flown=min(56,pow(n,.8));homeView(true);steerTo(mooring())}`);
 g('globalThis.glance=()=>{dots=[];const z=[viewScale,cx,cy];viewScale=.587;const p=away();cx=p.x;cy=p.y;cargo?drawTail():drawPours();[viewScale,cx,cy]=z;return JSON.stringify(dots.map(l=>[l[0]-p.x,l[1]-p.y,l[2]]))}');
 return g
}
const fly=(g,s)=>g(`for(let i=0;i<${Math.round(s*60)};i++)flight(1/60)`);
const until=(g,what,most=20)=>{for(let i=0;i<most*60;i++){if(g(what))return i/60;g('flight(1/60)')}assert.fail('never: '+what)};

// ---------- the light is safe from the first moment ----------
for(const n of [1,5,60,900]){
 const disk=shelf(),g=start({disk});g(`bringIn(${n},${Math.floor(n/4)})`);
 const was=g('radius()');until(g,'!cargo');
 assert.equal(g('shards'),300+n);assert.equal(g('pours.length'),1);assert.equal(g('home.trips'),10);
 assert.equal(g('inAir()'),n,'all of it is still on its way');assert(g('home.shown')<300.5&&g('radius()')<was+.1,'the planet has not grown yet');
 // The page closes in this very moment.
 const again=start({disk});assert.equal(again('shards'),300+n);assert.equal(again('cargo'),0);assert.equal(again('pours.length'),0);
 again('belts.set(home.n,Object.assign([],{h:habitat(home.n)}));drops.length=0;enterHome()');fly(again,12);assert.equal(again('home.shown'),300+n,'and what the planet did not take in yet comes later');
 // It grows as the lights come down, never past what is there.
 let last=g('home.shown'),steps=0,t=0;
 while(g('inAir()')>0){fly(g,1/30);t+=1/30;const now=g('home.shown');assert(now>=last&&now<=300+n-g('inAir()')+1e-6);if(now>last)steps++;last=now;assert(t<6,'it takes too long')}
 assert(t>1&&(n<9||steps>20),'it takes its time: '+t);
 until(g,'!pours.length',3);fly(g,2);assert.equal(g('home.shown'),300+n);assert(g('port===home.n'))
}
console.log('PASS the light is counted and saved at once, and the planet grows as it comes down');

// ---------- how it moves ----------
for(const [n,gold] of [[5,0],[60,20],[900,300]])for(const far of [900]){
 const g=start();g(`bringIn(${n},${gold},${far})`);let tail;
 while(g('cargo')){tail=JSON.parse(g('glance()'));g('flight(1/60)')}
 let last=JSON.parse(g('glance()')),worst=0,low=1e9;
 assert.equal(last.length,tail.length,'no light is lost or added');
 for(let i=0;i<last.length;i++)assert(Math.hypot(last[i][0]-tail[i][0],last[i][1]-tail[i][1])<18&&last[i][2]===tail[i][2],'it begins as the tail was, gold in front');
 // In a frame no light moves further than fast light would, and none crosses the planet.
 for(let k=0;k<60*6&&last.length;k++){
  g('flight(1/60)');const now=JSON.parse(g('glance()')),r=g('radius()');
  if(now.length===last.length)for(let i=0;i<now.length;i++)worst=Math.max(worst,Math.hypot(now[i][0]-last[i][0],now[i][1]-last[i][1]));
  for(const l of now)low=Math.min(low,Math.hypot(l[0],l[1])-r);
  last=now
 }
 assert(!last.length,'all of them are down');assert(worst<1500/60,'a light jumps '+worst);assert(low>-9&&low<9,'they go to the ground and no deeper '+low)
}
console.log('PASS the tail flows on from where it was, around the planet and down to the ground');

// Standing still, with no path behind, as after a jump: the lights leave one by one.
const j=start();j('bringIn(80,0,900);track=[];const m=mooring();me.x=m.x;me.y=m.y;me.vx=me.vy=0;target=null');
until(j,'!cargo');assert(j('pours[0].lights.length>30'));
const spread=()=>{const l=JSON.parse(j('glance()'));return Math.max(...l.map(p=>Math.hypot(p[0]-l.at(-1)[0],p[1]-l.at(-1)[1])))};
assert(spread()<20);fly(j,.5);const half=spread();fly(j,.5);assert(half>60&&spread()>half,'they string out '+half);until(j,'!pours.length',8);
// Light picked up beside the planet comes home piece by piece, and never piles up.
j('globalThis.most=0;for(let i=0;i<40;i++){cargo+=1;for(let k=0;k<12;k++)flight(1/60);most=max(most,pours.length)}');
assert(j('most<=8&&shards===420'),j('most+" "+shards'));fly(j,9);assert(j('home.shown===420&&!pours.length'));
// Flying past without a stop is enough: the light goes down and the planet grows.
const w=start();w('bringIn(60);steerTo({x:away().x+3000,y:away().y+2000})');until(w,'!cargo');fly(w,6);assert(w('!port&&home.shown===360&&!pours.length'));
// Whoever asked their device for less motion sees no flight at all.
const q=start({still:true});q('bringIn(60)');until(q,'!cargo');const first=q('glance()');q('flight(1/60)');fly(q,.4);
const spots=s=>JSON.parse(s).map(l=>[Math.hypot(l[0],l[1])]);spots(first).forEach(([d],i)=>assert(Math.abs(d-spots(q('glance()'))[i][0])<17));
fly(q,3);assert(q('!pours.length&&home.shown===360'));
console.log('PASS after a jump, piece by piece, in passing and with less motion');

// ---------- the view ----------
const v=start();assert(v('viewScale')>v('scale')*1.2,'the game opens close to the planet');
v('bringIn(60)');let most=0;while(!v('port')||v('pours.length')){v('flight(1/60)');most=Math.max(most,v('viewScale'))}
fly(v,3);most=Math.max(most,v('viewScale'));assert(most<=v('scale')*1.0001,'nobody is pulled closer by flying home '+most);assert(v('atHome()&&depth===0'));
v('findSpirit()');fly(v,2);assert(v('abs(viewScale-fitHome())<.01'),'Find me still comes close');
v('const p=away();steerTo({x:p.x+900,y:p.y})');fly(v,6);assert(v('!port&&abs(viewScale-scale)<.01'));
v('steerTo(mooring())');fly(v,7);assert(v('port&&abs(viewScale-scale)<.01'),'the next time the view stays where it is again');
v('bringIn(60);setDepth(1.2)');until(v,'port');fly(v,5);assert(v('abs(depth-1.2)<1e-9'),'a view from afar stays afar');
// Home with empty hands, and through a gate with a load: at once, but no closer either.
v('homeView();resetFlight(waygate(stage).x,waygate(stage).y);port=0;const q=tile(-5,2);sector(q);cargo=0;goHome()');fly(v,2);assert(v('port===home.n&&abs(viewScale-scale)<.01'),'Home does not zoom');
v('port=0;sector(tile(-5,2));resetFlight(900,900);cargo=80;flown=33;comeHome()');fly(v,.2);assert(v('!cargo&&pours.length===1&&viewScale<=scale*1.0001'),'a tail that came through a gate winds around the planet too');
console.log('PASS the view does not come closer by itself');

// ---------- the number ----------
const k=start();k('globalThis.told=[];label=(s,x,y)=>told.push([String(s),x,y]);globalThis.read=n=>{told=[];drawLight();const p=away();return told.some(t=>t[0]===String(n)&&hypot(t[1]-sx(p.x),t[2]-sy(p.y))<radius()*viewScale)}');
k('bringIn(60)');until(k,'!cargo');until(k,'written()===1');assert(k('read(300)'),'it stands on the planet and still says what was there');
let numbers=[];while(k('pours.length')){k('flight(1/60)');const n=k('(drawLight(),+told.at(-1)[0])');if(n!==numbers.at(-1))numbers.push(n)}
assert(numbers.length>15&&numbers.every((n,i)=>!i||n>numbers[i-1])&&numbers.at(-1)===360,'and grows light by light '+numbers);
k('steerTo({x:away().x+1500,y:away().y})');fly(k,7);assert(k('written()===0&&(told=[],drawLight(),told.length===0)'),'out of sight it stands at the top again');
k('setDepth(3.5)');fly(k,1);assert(k('written()===0'),'and so it does on the far map');
k('homeView();enterHome();home.trips=0;others.clear()');assert(k('(told=[],drawLight(),told.length===0)'),'a newcomer has nothing to read yet');
console.log('PASS the light at home is written on the planet, and at the top when the planet is out of sight');

// ---------- a friend comes home ----------
const f=start();
f(`{const l=lookOf('k1friend',1,{n:home.n,at:[away().x+900,away().y],name:'Friend',size:80,glow:2,crew:{},idle:0,grown:[],moons:[],suns:0});looks.set(l.a,l)}
 globalThis.sendOne=(n,x,y,tail,gold)=>{const d=new DataView(new ArrayBuffer(28));d.setUint8(0,6);d.setUint32(2,77);d.setUint32(6,n);d.setInt32(10,round((gx(home.n)*span+x)*10));d.setInt32(14,round((gy(home.n)*span+y)*10));d.setUint8(25,tail);d.setUint8(26,gold);online=true;hear(new Uint8Array(d.buffer));online=false}`);
f('globalThis.L=[...looks.values()][0];sendOne(1,L.x+500,L.y,40,10);for(let i=0;i<60;i++)crowd(1/30);sendOne(2,L.x+200,L.y,40,10);for(let i=0;i<60;i++)crowd(1/30)');
assert(f('pours.length===0&&pilots.get(77).flow>30'));
f('sendOne(3,L.x+190,L.y,0,0)');
assert(f('pours.length===1&&pours[0].lights.length>30&&abs(pours[0].gold-pours[0].flow/4)<.01&&pilots.get(77).flow===0'),'the tail of a friend goes into the planet of the friend');
assert(f('inAir()===0&&!pouring()'),'and is no light of ours');const mine=f('[shards,home.shown]');fly(f,7);
assert(f('!pours.length'));assert.deepEqual([...f('[shards,home.shown]')],[...mine]);
f('sendOne(4,L.x-1500,L.y+900,40,0);for(let i=0;i<60;i++)crowd(1/30);sendOne(5,L.x-1500,L.y+900,0,0)');assert(f('pours.length===0'),'out in the open a tail only fades');
console.log('PASS a friend brings light to a planet we know');
