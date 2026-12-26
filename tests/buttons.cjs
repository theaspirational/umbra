// SPDX-License-Identifier: MPL-2.0
// What is at hand beside the own planet: the same from every distance of the view, on every screen,
// and no button lies on another one.
//   python3 cljs.py tests && node tests/buttons.cjs .dev/tests.html
const load=require('./compat.cjs'),net=require('./net.cjs'),assert=require('node:assert/strict');
const file=process.argv[2],ids=['help','audio','boost','home','nest','forge','switch','crew','send','call','burst','rise','art1','art2','art3','art4'];
const start=(w=412,h=776)=>{const g=load(file,null,'https://pilot.example/',{localStorage:net.disk(),performance:{now:()=>1e4},innerWidth:w,innerHeight:h,devicePixelRatio:1});
 g(`online=false;for(const k of ['setTransform','save','restore','translate','rotate','scale','beginPath','closePath','moveTo','lineTo','arc','ellipse','fill','stroke','fillText','strokeText','fillRect','roundRect','rect','clip','drawImage','setLineDash','quadraticCurveTo','bezierCurveTo'])c[k]=()=>{};c.measureText=t=>({width:7*String(t).length});c.createRadialGradient=c.createLinearGradient=()=>({addColorStop(){}});document.createElement=()=>({getContext:()=>c,append(){},setAttribute(){},style:{}});resize();W=${w};H=${h};settle();home.used=24;home.shown=900;home.spent=846;home.trips=29;home.fends=3;home.crew={guard:9,courier:4,lamplighter:4,gardener:4,weaver:3};shards=54;diary.x[maker]=6e4;levelUp(999);for(const n of ['rockets','keen','pulse'])learnSkill(n);
  belts.set(home.n,Object.assign([],{h:habitat(home.n)}));hunters.length=0;drops.length=0;wave=null;
  globalThis.placeAt=(far,load=0)=>{port=0;moved=true;cargo=load;target=null;homing=null;const p=away();me.x=p.x-radius()-far;me.y=p.y;me.vx=me.vy=0}`);
 return g};
const look=(g,depth)=>g(`homeView();if(${depth}){viewScale=scale;setDepth(${depth});depth=want}viewScale=scale*exp(-depth);hud()`);
const shown=g=>ids.filter(i=>g(`$('${i}').hidden===false&&!!$('${i}').style.left`)&&!g(`$('${i}').hidden`));
const at=(g,i)=>JSON.parse(g(`JSON.stringify(['left','top','width','height'].map(k=>parseFloat($('${i}').style[k])))`));

const HOME=['forge','call','crew','rise','art1','art2','art3','art4'];
for(const [w,h] of [[412,776],[360,640],[320,568],[390,844],[430,932],[768,1024],[800,360],[1280,720]]){
 const g=start(w,h);
 for(const depth of [0,.6,1.4,3,5])for(const far of [null,140,630]){
  far===null?g('cargo=0;enterHome()'):g(`placeAt(${far})`);look(g,depth);const now=shown(g),where=[w,h,'view '+depth,'at '+(far??'home')].join(' ');
  for(const i of HOME)assert(now.includes(i),i+' is missing: '+where);
  assert.equal(now.includes('boost'),far!==null,where);assert.equal(now.includes('home'),depth>0,where);assert(!now.includes('nest'),where);
  if(depth<1)assert(now.includes('switch'),where);
  now.forEach((i,k)=>{const a=at(g,i);assert(a[0]>=-1&&a[0]+a[2]<=w+1&&a[1]>=0,i+' is outside: '+where);
   for(const j of now.slice(0,k)){const b=at(g,j),x=Math.min(a[0]+a[2],b[0]+b[2])-Math.max(a[0],b[0]),y=Math.min(a[1]+a[3],b[1]+b[3])-Math.max(a[1],b[1]);assert(x<=4||y<=4,i+' lies on '+j+': '+where)}})
 }
}
console.log('PASS wave, armour, familiars, level and skills beside the planet, from every distance and on every screen');

{const g=start(),edge=g('law.arena[0].edge');assert.equal(edge,640);
 // Outside of the zone there is the road.
 g(`placeAt(${edge+20})`);for(const depth of [0,1.4]){look(g,depth);const now=shown(g);assert(['forge','call','crew'].every(i=>!now.includes(i))&&now.includes('nest')&&now.includes('rise'))}
 assert(!g('callWave(1)')&&!g('wave'));
 // A load in tow: the way home stays, the wave can be called, the courier is of no use so near.
 g('placeAt(400,60);courierLoad=20');look(g,.6);{const now=shown(g);assert(now.includes('nest')&&now.includes('call')&&!now.includes('crew')&&!now.includes('send'))}
 // On the road the courier is there from afar as well.
 g('placeAt(1500,60);courierLoad=20');look(g,1);assert(shown(g).includes('send'));
 // Called from the edge of the zone, with a view from afar: the wave comes and the view turns to it.
 g('courierLoad=0;placeAt(630)');look(g,3);assert(g('callWave(1)'));g('age+=1/30;defend(1/30)');assert(g('wave.call===1&&fighting&&depth<2'));g('hud()');{const now=shown(g);assert(now.includes('burst')&&!now.includes('call'))}
}
{const g=start();
 // One that came by itself: the button stays, and its page says why it has to wait.
 g(`enterHome();muster({rocks:4,moths:0,'rock-hits':3,'moth-hits':3,stake:5,seconds:9})`);look(g,0);assert(shown(g).includes('call'));g('panel("siege")');assert.match(g('$("callNote").textContent'),/on its way already/);g('panel()');assert(!g('callWave(1)'));
 g('wave=null;invaders=[];placeAt(900);panel("siege")');assert.match(g('$("callNote").textContent'),/nearer/);g('panel()');
 // A new player: not before the first familiar or the third flight.
 for(const [used,trips,there] of [[0,0,false],[0,2,false],[0,3,true],[1,1,true]]){g(`home.used=${used};home.trips=${trips};home.crew={guard:1};enterHome()`);look(g,0);assert.equal(shown(g).includes('call'),there,used+' '+trips)}
}
console.log('PASS from where a wave can be called, with a load, from afar, and why not now');
process.exit(0);
