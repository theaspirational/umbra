// SPDX-License-Identifier: MPL-2.0
// Waves that the player calls: what is at stake is said before, nothing else is ever lost, and
// neither a closed page nor a file nor another device changes that.
//   python3 cljs.py tests && node tests/siege.cjs .dev/tests.html [play|pages]
const load=require('./compat.cjs'),net=require('./net.cjs'),assert=require('node:assert/strict');
const [,,file,part='']=process.argv;
const mulberry=a=>()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
const helpers=g=>{
 g(`globalThis.makeHome=(crew,light,trips=9)=>{const n=Object.values(crew).reduce((a,b)=>a+b,0)-1;home.used=n;home.shown=8.75*n+.75*n*(n-1);home.trips=trips;home.fends=5;home.held=0;home.strays=0;home.siege=null;home.crew=crew;shards=light;
  belts.set(home.n,Object.assign([],{h:habitat(home.n)}));drops.length=0;hunters.length=0;wave=null;invaders=[];enterHome();saveShards();saveHome()}`);
 g(`globalThis.run=(s,each)=>{for(let i=0;i<s*30;i++){age+=1/30;defend(1/30);chores(1/30);if(each&&each())return}}`);
 g(`globalThis.state=()=>JSON.stringify({light:shards,crew:crewTotal(),jobs:home.crew,arm:home.arm,size:radius(),spent:home.spent,used:home.used,siege:home.siege,wave:!!wave})`);
 // Nobody shoots, so that everything lands.
 g(`globalThis.giveUp=()=>{run(900,()=>{gunner.dazed=age+9;return !wave})}`);
 return g};
function start(seed=1,disk=net.disk()){
 const maths=Object.create(Math),dice=mulberry(seed);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];maths.random=dice;
 const g=load(file,null,'https://pilot.example/',{localStorage:disk,performance:{now:()=>1e4},Math:maths});
 g('W=393;H=780;centX=196;centY=437;scale=viewScale=.6;online=false;canvas.setPointerCapture=()=>{};settle()');
 g.disk=disk;return helpers(g)}
const S=g=>JSON.parse(g('state()')),team=(guard,courier=0,lamplighter=0,gardener=0,weaver=0)=>JSON.stringify({guard,courier,lamplighter,gardener,weaver}),none=n=>team(0,n);

(async()=>{
 if(part!=='pages'){
 // ---------- what is said before ----------
 const a=start(),bet=(light,crew)=>JSON.parse(a(`JSON.stringify([1,2,3,4,5,6].map(l=>decide(['dare',{level:l}],['keep',{light:${light},crew:${crew},waves:0}])).map(r=>r['at-stake']?.[0]||r['too-poor'][0]))`));
 assert.deepEqual(bet(1000,40).map(s=>[s.light,s.crew,s.prize]),[[0,0,5],[100,0,20],[340,0,80],[1000,0,240],[1000,10,700],[1000,20,0]]);
 for(const light of [0,59,60,130,399,400,5000,90000])for(const crew of [1,2,3,11,61])for(const s of bet(light,crew))if(!s.least){
  assert(s.light<=light&&s.crew<=Math.max(0,crew-2)&&(s.light===0?s.prize===5:s.prize<=s.light),JSON.stringify([light,crew,s]));
  assert(Number.isInteger(s.light)&&Number.isInteger(s.crew))}
 assert.equal(bet(100,20)[3].least,200,'a planet with little light has nothing to stake');
 // The page. All the light goes only after a second tap that is no double tap.
 const page=()=>{a("$('mightList').replaceChildren=(...r)=>{globalThis.mightRows=r}");a(`globalThis.made=[];document.createElement=t=>{const e={tag:t,kids:[],append(...k){e.kids.push(...k)},setAttribute(){},style:{}};return e}`)};
 page();a(`makeHome(${team(6,2,2,2,2)},500)`);a("$('panel').scrollTop=0;panel('siege')");
 const row=l=>a(`mightRows[${l-1}].kids.map(k=>k.textContent).join(' | ')`),tap=l=>a(`mightRows[${l-1}].kids.find(k=>k.tag==='button').onclick()`);
 assert.match(row(1),/Drizzle \| Nothing at stake/);assert.match(row(2),/50 of 500 light/);assert.match(row(4),/all 500 light/);assert.match(row(5),/all 500 light and 4 familiars/);assert.match(row(6),/nobody holds it/);
 tap(5);assert(!a('wave')&&!a('home.siege'),'one tap only asks');assert.match(row(5),/you lose all 500 light that this planet keeps, and 4 familiars scatter/);
 tap(5);assert(!a('wave'),'a double tap is no answer');
 tap(4);assert(!a('wave')&&!/you lose/.test(row(5))&&/you lose all 500/.test(row(4)),'another strength asks anew');
 a('performance.now=()=>12000');tap(4);assert(a('wave.call===4&&home.siege.g===500&&visible===""'));
 const b=start();b(`makeHome(${team(6)},500)`);b("$('mightList').replaceChildren=()=>{};goFarNot=0");
 b('port=0;me.x+=me.x>0?-1500:1500');assert(!b('callWave(1)'),'only near home');b(`makeHome(${team(6)},500);callWave(2)`);assert.equal(b('callWave(1)'),null,'one at a time');
 console.log('PASS what is at stake is said before, and all of it only after a second tap');

 // ---------- a wave is lost ----------
 for(const [level,light,crew] of [[1,0,0],[2,50,0],[3,170,0],[4,500,0],[5,500,4],[6,500,8]]){
  const g=start(level),team16=team(0,16);g(`makeHome(${team16},500);home.arm=2`);const was=S(g);
  g(`callWave(${level})`);g('giveUp()');const now=S(g);
  assert(!now.wave&&!now.siege,'it is over');assert.equal(was.light-now.light,light,'level '+level);assert.equal(was.crew-now.crew,crew);
  assert.deepEqual([now.arm,now.size,now.spent,now.used],[was.arm,was.size,was.spent,was.used],'and nothing else');
  assert(Object.values(now.jobs).reduce((x,y)=>x+y,0)<=now.crew);
  assert.match(g('flash'),level===6?/you held \d+ round/:/broke the heart/);
  assert.equal(g(`home.sieges[${level-1}][0]`),1)
 }
 // Light that came home meanwhile was not at stake. Couriers bring some too.
 {const g=start(3);g(`makeHome(${none(16)},500);callWave(4);run(5);shards+=77;giveUp()`);assert.equal(S(g).light,77)}
 {const g=start(3);g(`makeHome(${none(16)},500);callWave(4);run(5);shards=20;giveUp()`);assert.equal(S(g).light,0,'never below nothing')}
 // Nothing can be spent or moved away while it is at stake.
 {const g=start(4);g(`makeHome(${none(9)},900);callWave(4);forge()`);assert(g('home.arm===0&&shards===900'));assert.equal(g("makePlanet('Second')"),null);assert.equal(g('others.size'),0);
  g(`others.set('x',{p:newPlanet('Second'),v:{},u:{},w:0,f:[]});travelTo('x')`);assert(g('home.name!=="Second"&&!!wave'))}
 console.log('PASS a lost wave takes what was said, light and familiars, and nothing else');

 // ---------- scattered familiars come back ----------
 {const g=start(5);g(`makeHome(${team(4,4,4,4,4)},500);callWave(5);giveUp()`);assert.equal(g('astray()'),5);assert.equal(g('crewTotal()'),15);
  assert.equal(g('nextPrice()'),37,'they are not simply replaced, and the next one is no cheaper for it');
  g('cargo=10;goFarNot=0;deliver()');assert.equal(g('astray()'),4);g('deliver({light:130,health:1})');assert.equal(g('astray()'),1);assert(g('idleCount()')===4,'and wait for a job');
  g('deliver({light:900,health:1});deliver({light:900,health:1})');assert(g('astray()')===0&&g('crewTotal()')===20);
  const p=JSON.parse(g('JSON.stringify(planetOf({n:home.n,used:9,strays:99,crew:{guard:50}}))'));assert(p.strays===8&&p.crew.guard===2,'a made up file has no more than there can be')}
 console.log('PASS familiars that scattered come home with the light');

 // ---------- a wave is held ----------
 {const g=start(6);g(`makeHome(${team(30,4,8,8,8)},500);callWave(3)`);const h=g('wave.full');assert(h>12,'gardeners give the heart roots');g('port=0;run(900,()=>!wave)');
  assert.match(g('flash'),/^Storm held · \+80 light/);assert(g('shards===580&&home.sieges[2][1]===1&&!home.siege'))}
 // The last strength is never held, whoever fights: here everybody shoots a hundred times as hard.
 {const g=start(7);g(`makeHome(${team(61)},500);callWave(6);globalThis.top=0;run(3000,()=>{lent=1e3;for(const q of [...invaders])if(q.d<700&&q.kind!=='comet')calledHit(q,40);top=max(top,wave?wave.round:0);return !wave})`);
  assert(!g('wave')&&g('shards===0')&&g('top')>8,'gone after '+g('top')+' rounds')}
 console.log('PASS a prize for a wave that is held, and one strength that nobody holds');

 }
 if(part!=='play'){
 // ---------- a page that closes ----------
 for(let seed=0;seed<6;seed++){
  const disk=net.disk();let g=start(20+seed,disk);g(`makeHome(${team(1,15)},500);callWave(5)`);let last=g('wave.heart'),round=1,starts=0;
  while(starts++<40){
   g(`run(${21+13*(starts%5)},()=>!wave)`);if(!g('!!wave'))break;
   assert(g('wave.heart')<=last&&g('wave.round')>=round);last=g('wave.heart');round=g('wave.round');
   if(seed%2)g('saveHome()');                                  // some close properly, some are simply gone
   g=start(100*seed+starts,disk);assert.deepEqual([S(g).light,S(g).siege.g,S(g).siege.c],[500,500,4]);g('run(.1)');
   assert(g('wave.call===5&&wave.heart===home.siege.h'));assert(g('wave.heart')<=last&&g('wave.round')===round,'the same round, the same heart')
  }
  if(g('!!wave'))g('giveUp()');
  const now=S(g);assert(!now.siege&&now.light===0&&now.crew===12,'lost once, and all of it: '+JSON.stringify(now));
  const again=S(start(1,disk));assert(!again.siege&&again.light===0&&again.crew===12,'also after one more reload')
 }
 // The file with the planet carries the wave along. Nonsense in it is cut to size.
 {const g=start(9);g(`makeHome(${none(16)},500);callWave(5);run(12)`);const text=g('pack()'),h=start(10);h(`globalThis.o=unpack(${JSON.stringify(text)});become(o.planet,{chosen:true});saveAll();run(.1)`);
  assert(h('wave.call===5&&home.siege.g===500&&home.siege.c===4'));h('giveUp()');assert.deepEqual([S(h).light,S(h).crew],[0,12]);
  const odd=v=>JSON.parse(g(`JSON.stringify(planetOf({n:home.n,siege:${JSON.stringify(v)}}).siege||null)`));
  for(const v of [null,0,'x',{},{l:7},{l:-1},{l:'<b>'}])assert.equal(odd(v),null);
  assert.deepEqual(odd({l:4,k:99,h:500,f:20,g:-5,c:1e9,p:1e9,b:'x',t:NaN}),{l:4,k:5,h:20,f:20,b:0,t:0,g:0,c:99,p:240})}
 console.log('PASS a reload and a file go on with the same round, the same heart and the same stake');

 // ---------- linked devices ----------
 {const A=helpers(await net.open(file)),B=helpers(await net.open(file,{kind:'laptop'}));
  A(`makeHome(${none(16)},500)`);A('startPair()');for(let i=0;i<60&&!A('pair&&lanes.has(pair.code)');i++)await net.pass(240);await net.pass(600);
  B(`join(readCode(${JSON.stringify(A('pageLink(pair.code)'))}))`);await net.pass(6000);
  A('takeTurn();panel();enterHome()');await net.pass(3000);assert(!A('resting()')&&B('resting()'));
  A('callWave(5);run(12)');await net.pass(3000);assert.equal(B('home.siege&&home.siege.b'),A('home.siege.b'),'the other device knows at once');
  assert.equal(B('!!wave'),false);
  B('takeTurn()');await net.pass(4000);assert(A('resting()')&&!B('resting()'));B('run(.2)');
  assert(B('wave.call===5&&home.siege.g===500')&&B('wave.heart')===A('home.siege.h'),'and goes on with it');
  B('giveUp()');await net.pass(5000);assert.deepEqual([S(B).light,S(B).crew,S(A).light,S(A).crew,S(A).siege],[0,12,0,12,null],'lost on both');
  A('takeTurn()');await net.pass(4000);A('run(1)');assert(S(A).light===0&&!A('wave'),'and not once more');net.close(A);net.close(B)}
 console.log('PASS linked devices share the wave and its end');
 }
})().catch(e=>{console.error(e);process.exit(1)});
