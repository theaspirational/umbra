// SPDX-License-Identifier: MPL-2.0
// Experience, levels, the tree of skills and the bar. Whatever two devices did apart comes out the
// same on both, and nothing is lost or counted twice.
//   python3 cljs.py tests && node tests/skills.cjs .dev/tests.html [tree|sync|flight|friends] [an older edition]
const load=require('./compat.cjs'),net=require('./net.cjs'),assert=require('node:assert/strict');
const [,,file,part='']=process.argv;
const mulberry=a=>()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
function start(seed=1,disk=net.disk()){
 const maths=Object.create(Math),dice=mulberry(seed);for(const k of Object.getOwnPropertyNames(Math))maths[k]=Math[k];maths.random=dice;
 const g=load(file,null,'https://pilot.example/',{localStorage:disk,performance:{now:()=>1e4},Math:maths});
 g('W=393;H=780;centX=196;centY=437;scale=viewScale=.6;online=false;canvas.setPointerCapture=()=>{};settle()');g.disk=disk;return tools(g)}
const tools=g=>{
 g(`globalThis.xp=n=>{const m=maker;diary.x[m]=(diary.x[m]||0)+n;levelUp(999)};globalThis.ranksNow=()=>JSON.stringify(Object.fromEntries(talents().map(t=>[t.name,rank(t.name)]).filter(r=>r[1])));0`);
 g(`globalThis.makeHome=(crew,light)=>{const n=Object.values(crew).reduce((a,b)=>a+b,0)-1;home.used=n;home.shown=8.75*n+.75*n*(n-1);home.trips=9;home.fends=5;home.strays=0;home.siege=null;home.crew=crew;shards=light;belts.set(home.n,Object.assign([],{h:habitat(home.n)}));drops.length=0;hunters.length=0;wave=null;invaders=[];enterHome();saveShards();saveHome()};0`);
 g(`globalThis.run=(s,each)=>{for(let i=0;i<s*30;i++){age+=1/30;defend(1/30);practise(1/30);chores(1/30);if(each&&each())return}};0`);
 return g};
const J=(g,s)=>JSON.parse(g(`JSON.stringify(${s})`)),bar=g=>J(g,'onBar().map((p,i)=>p?talentNo(diary.b[i]).name:null)'),team=(guard,courier=0,lamplighter=0,gardener=0,weaver=0)=>JSON.stringify({guard,courier,lamplighter,gardener,weaver});

(async()=>{
 if(!part||part==='tree'){
 // ---------- levels ----------
 {const g=start();assert.deepEqual([g('level()'),g('pointsLeft()'),g('experience()')],[1,0,0]);
  for(const [xp,level] of [[39,1],[40,2],[159,2],[160,3],[360,4],[3240,10],[384160,99],[1e8,99]]){g(`relicPoints=${xp};levelUp(999)`);assert.equal(g('level()'),level,xp+' XP');assert.equal(g('pointsLeft()'),level-1)}
  // A save from before has only its relics, and they make the level they always made.
  const disk=net.disk({'umbra/m1/x':''}),old=start(2,disk);old('for(const n of [5,40,41,42,43,60])remember(n);saveRelics()');const was=old('experience()'),again=start(3,disk);
  assert(was>100&&again('experience()')===was&&again('pointsLeft()')===again('level()')-1&&again('archive.size')===6)}
 // Each enemy teaches by what it stood, and a horde does not teach without end.
 {const g=start(),t=(kind,hits,by='spirit')=>g(`decide(['fallen',{kind:'${kind}',hits:${hits},by:'${by}'}]).taught[0].points`);
  assert(t('rock',5)<t('shell',24)&&t('shell',24)<t('thicket',520)&&t('thicket',520)<12*t('rock',5));
  assert(t('burr',11,'familiars')===t('burr',11)/2&&t('burr',11,'friend')===t('burr',11)/2&&t('raider',9)>3*t('burr',9)&&Number.isFinite(t('rock',0)));
  g('for(let i=0;i<100;i++)earn("rock",5,"spirit")');const all=g('experience()'),one=t('rock',5);assert(Math.abs(all-100*one)<1.01,'parts of a point are kept');
  assert.equal(all,g('diary.x[maker]'))}
 console.log('PASS levels from relics stay as they were, and enemies add to them');

 // ---------- the tree ----------
 {const g=start(),all=J(g,'talents()'),by=Object.fromEntries(all.map(t=>[t.name,t]));
  assert.equal(new Set(all.map(t=>t.number)).size,all.length);assert.equal(new Set(all.map(t=>t.branch+t.tier+t.side)).size,all.length,'each has a place of its own');
  for(const t of all){assert(['fire','time','light'].includes(t.branch));if(t.after!=='none')assert(by[t.after].branch===t.branch&&by[t.after].tier<t.tier);
   const above=all.filter(o=>o.branch===t.branch&&o.tier<t.tier).reduce((n,o)=>n+o.most,0);assert(above>=t.spent,'there are enough above '+t.name);
   assert(g(`icons['${t.name}'].length`)>10&&g(`titleOfSkill('${t.name}')`)!==t.name)}
  assert.equal(g("learnSkill('rockets')"),null,'no point, no skill');
  g('xp(160)');assert.equal(g('pointsLeft()'),2);assert.equal(g("learnSkill('pulse')"),null,'not before what is above it');
  assert(g("learnSkill('rockets')"));assert.deepEqual(bar(g),['rockets',null,null,null],'it goes to a free place by itself');
  assert(g("learnSkill('pulse')"));assert.equal(g('pointsLeft()'),0);assert.equal(g("learnSkill('keen')"),null);assert.deepEqual(bar(g),['rockets','pulse',null,null]);
  g('xp(200)');assert.equal(g("learnSkill('neutron')"),null,'too few points in this branch');assert(g("learnSkill('keen')"));assert.deepEqual(bar(g),['rockets','pulse',null,null],'one that works by itself needs no place');
  g("putOnBar('pulse',3)");assert.deepEqual(bar(g),['rockets',null,null,'pulse']);g("putOnBar('rockets',3)");assert.deepEqual(bar(g),['pulse',null,null,'rockets'],'they change places');
  const back=start(9,g.disk);assert.equal(back('ranksNow()'),g('ranksNow()'));assert.deepEqual(bar(back),bar(g));assert.equal(back('level()'),4);
  g('forgetSkills()');assert.equal(g('ranksNow()'),'{}');assert.equal(g('pointsLeft()'),3);assert.deepEqual(bar(g),[null,null,null,null]);assert.equal(g('level()'),4,'the level stays');
  assert.equal(start(9,g.disk)('pointsLeft()'),3,'also after a new start')}
 // Whoever has all points may learn everything, and nothing beyond.
 {const g=start(4);g('xp(3e6)');for(let k=0;k<200;k++)g(`{const t=talents().filter(t=>!whyNot(t.name));if(t.length)learnSkill(t[floor(random()*t.length)].name)}`);
  assert(g('talents().every(t=>rank(t.name)===t.most&&whyNot(t.name)[0]==="full")'));assert(g('pointsLeft()')>0)}
 // Every sentence of the page can be said, with every rank.
 {const g=start(5);g('xp(3e6)');for(const t of J(g,'talents()'))for(let r=1;r<=t.most;r++){for(const w of J(g,`law.yields.filter(w=>w.of==='${t.name}')`))assert(g(`worth('${t.name}','${w.what}',${r})`)>0,t.name+' '+w.what)}
  assert(!g('law.yields.some(w=>!talent(w.of))'))}
 // The page asks the rules what is in the way, and the rules give one answer for each reason.
 {const g=start(6),why=n=>J(g,`whyNot('${n}')`);assert.deepEqual([why('rockets'),why('pulse'),why('neutron')],[['points',1],['after',0],['after',0]]);
  g('xp(160)');assert.equal(why('rockets'),null);g("learnSkill('rockets')");assert.equal(why('pulse'),null);g("learnSkill('pulse')");assert.deepEqual(why('neutron'),['above',3])}
 // The whole tree can be changed in the rules alone, also while the game runs, and nothing that was learned is lost by it.
 {const g=start(7);g(`xp(700);for(const n of ['rockets','pulse','slow'])learnSkill(n);globalThis.change=(...pairs)=>{let t=RULES.skills;for(const [a,b] of pairs){if(!t.includes(a))throw Error(a);t=t.replace(a,b)}enact({...RULES,skills:t})};0`);
  assert.equal(g('pointsLeft()'),1);
  g(`change(['(name slow) (title "Slow time")','(name slow) (title "Molasses")'],['(number 6) (branch time) (tier 1) (side 0) (most 3) (price 1)','(number 6) (branch light) (tier 1) (side 0.5) (most 3) (price 2)'])`);
  assert.deepEqual([g("titleOfSkill('slow')"),g('pointsLeft()'),g("rank('slow')"),g("talent('slow').branch")],['Molasses',0,1,'light']);assert.deepEqual(J(g,"whyNot('slow')"),['points',2]);
  g(`change(['(number 3) (branch fire) (tier 2) (side 0) (most 3) (price 1) (after rockets) (spent 1)','(number 3) (branch fire) (tier 2) (side 0) (most 3) (price 1) (after keen) (spent 1)'])`);
  assert.deepEqual([g("rank('pulse')"),g('pointsLeft()')],[0,2],'what the new way does not reach rests, and its point is free');g("learnSkill('keen')");assert.deepEqual([g("rank('pulse')"),g('pointsLeft()')],[1,0]);
  g(`change(['(school (start 0) (each 1))','(school (start 3) (each 2))'])`);assert.equal(g('pointsLeft()'),3+2*4-3-1+0);
  // One more rule: nobody learns a last rank before level 9.
  g(`change(['(school (start 0) (each 1))','(school (start 3) (each 2))'],['(test (and (< ?rank ?most)','(learning (level ?level))(test (and (or (< (+ ?rank 1) ?most) (>= ?level 9)) (< ?rank ?most)'])`);
  g("learnSkill('rockets');learnSkill('rockets')");assert.equal(g("rank('rockets')"),2);assert.deepEqual(J(g,"whyNot('rockets')"),['else',0]);g("xp(3000);learnSkill('rockets')");assert.equal(g("rank('rockets')"),3);
  // Taking all points back may cost light.
  g(`change(['(relearn (price 0))','(relearn (price 90))'])`);assert.deepEqual(J(g,'[mayForget(true,null,90),mayForget(true,null,89),mayForget(false,null,900),mayForget(true,{},900)]'),[{price:90},{why:'light'},{why:'away'},{why:'wave'}]);
  g('enact(RULES)');assert.equal(J(g,'mayForget(true,null,0)').price,0);assert.equal(g("titleOfSkill('slow')"),'Slow time');
  assert.throws(()=>g(`change(['(price 1)','(price x)'])`));assert.equal(g("rank('rockets')"),3,'rules that are wrong change nothing')}
 console.log('PASS a point for every level, a way down the tree, and all points back');
 }

 if(!part||part==='sync'){
 // ---------- two copies in any order ----------
 {const dice=mulberry(11),pick=a=>a[Math.floor(dice()*a.length)];
  for(let round=0;round<12;round++){
   const games=[0,1,2].map(i=>start(100*round+i));
   for(let k=0;k<40;k++){const g=pick(games);
    if(dice()<.4)g(`xp(${Math.floor(dice()*400)})`);else if(dice()<.7)g('{const t=talents().filter(t=>!whyNot(t.name));if(t.length)learnSkill(t[floor(random()*t.length)].name)}');
    else if(dice()<.3)g("putOnBar(talents()[floor(random()*15)].name,floor(random()*4))");else if(dice()<.1)g('forgetSkills()');
    if(dice()<.25){const h=pick(games);h(`adoptGrowth(${g('JSON.stringify(shareGrowth())')});0`)}}
   const sum=games.reduce((n,g)=>n+g('diary.x[maker]||0'),0);
   for(let k=0;k<3;k++)for(const g of games)for(const h of games)h(`adoptGrowth(${g('JSON.stringify(shareGrowth())')});0`);
   const said=games.map(g=>g('JSON.stringify([shareGrowth(),level(),pointsLeft()])+ranksNow()'));assert(said.every(s=>s===said[0]),said.join('\n'));
   assert.equal(games[0]('experience()'),sum,'what each of them earned, once');
   assert(games[0]('talents().reduce((n,t)=>n+rank(t.name),0)+pointsLeft()===level()-1'),'as many points as levels')}
 }
 // The same point spent on both: one skill waits for the next level, and none is gone.
 {const a=start(1),b=start(2);a('xp(40)');b(`adoptGrowth(${a('JSON.stringify(shareGrowth())')})`);a("learnSkill('rockets')");b("learnSkill('shield')");
  a(`adoptGrowth(${b('JSON.stringify(shareGrowth())')})`);assert.deepEqual([J(a,'JSON.parse(ranksNow())'),a('pointsLeft()')],[{rockets:1},0]);a('xp(120)');assert.deepEqual([J(a,'JSON.parse(ranksNow())'),a('pointsLeft()')],[{rockets:1,shield:1},0])}
 // Nonsense changes nothing but what makes sense in it.
 {const g=start(3);g('xp(700)');g("learnSkill('slow')");const was=g('JSON.stringify(shareGrowth())');
  for(const o of ['null','0','"x"','[]','{}','{x:[1,2],r:7,b:"abcd",t:-4}','{x:{bad:9,"<b>":9},e:"x",r:{"-1":3,"0":4,a:3},b:[1,2,3]}','{x:{abcdefgh:NaN,abcdefgi:-5}}'])g(`adoptGrowth(${o});0`);assert.equal(g('JSON.stringify(shareGrowth())'),was);
  g('adoptGrowth({r:{77:3}})');assert.equal(g('diary.r[77]'),3,'a skill from a later version is kept');assert.equal(g('pointsLeft()'),g('level()')-2,'and costs nothing here')}
 console.log('PASS three devices that did everything apart agree, and nothing is lost or doubled');

 // ---------- a file ----------
 {const g=start(6);g('xp(700)');g("learnSkill('slow');learnSkill('leap')");const text=g('packAll()'),h=start(7);h('xp(90);home.name="Other"');h(`globalThis.o=unpack(${JSON.stringify(text)});propose(o);if(offer)moveIn();0`);
  assert.deepEqual([h('experience()'),h('ranksNow()')],[790,'{"slow":1,"leap":1}']);h(`propose(unpack(${JSON.stringify(text)}));if(offer)moveIn();0`);assert.equal(h('experience()'),790,'the same file twice adds nothing');
  assert(!/"growth":\{/.test(g('packHome()')),'a planet for somebody else says nothing of you')}
 console.log('PASS a file carries level and skills, but not to somebody else');

 // ---------- linked devices ----------
 {const A=tools(await net.open(file)),B=tools(await net.open(file,{kind:'laptop'}));
  A(`makeHome(${team(6)},500);xp(400)`);A("learnSkill('rockets');saveGrowth()");B('xp(90);saveGrowth()');
  A('startPair()');for(let i=0;i<60&&!A('pair&&lanes.has(pair.code)');i++)await net.pass(240);await net.pass(600);
  B(`join(readCode(${JSON.stringify(A('pageLink(pair.code)'))}))`);await net.pass(6000);A('takeTurn();panel();enterHome()');await net.pass(4000);
  const same=async why=>{await net.until(30000,()=>A('growthMark()')===B('growthMark()'),why);assert.equal(A('ranksNow()')+A('experience()'),B('ranksNow()')+B('experience()'))};
  await same('linked');assert.equal(A('experience()'),490);
  A('xp(50);saveGrowth()');await same('more experience');A("learnSkill('shield')");await same('a new skill');
  // Quiet once they agree.
  await net.pass(15000);const mark=net.wire.length;await net.pass(30000);assert(net.wire.slice(mark).filter(m=>/\/s1\//.test(m.t)).length<=12,'no endless talk');
  // Both fly without a connection.
  net.lose=()=>true;B('takeTurn()');A('takeTurn()');A('xp(100);saveGrowth()');B('xp(1000);saveGrowth()');B("learnSkill('slow')");await net.pass(2000);net.lose=()=>false;
  B('takeTurn()');await same('after flights apart');assert.equal(A('experience()'),1640);assert.equal(A("rank('slow')"),1);
  net.close(A);net.close(B)}
 console.log('PASS linked devices share experience and skills, also after flights apart');

 // ---------- not open together, with a node ----------
 {const disk=net.disk();let A=tools(await net.open(file,{node:net.vault.url})),B=tools(await net.open(file,{kind:'laptop',disk,node:net.vault.url}));A(`makeHome(${team(6)},500)`);
  A('startPair()');for(let i=0;i<60&&!A('pair&&lanes.has(pair.code)');i++)await net.pass(240);await net.pass(600);B(`join(readCode(${JSON.stringify(A('pageLink(pair.code)'))}))`);await net.pass(8000);
  net.close(B);A('takeTurn();panel();enterHome()');await net.pass(3000);A("xp(400);learnSkill('swarm');learnSkill('grasp')");await net.pass(45000);net.close(A);await net.pass(2000);
  B=tools(await net.open(file,{kind:'laptop',disk,node:net.vault.url}));await net.until(30000,()=>B('experience()')===400,'the copy at the node');assert.equal(B('ranksNow()'),'{"grasp":1}');net.close(B)}
 console.log('PASS a node keeps them for a device that comes later');
 }

 if(!part||part==='flight'){
 const all=`xp(3e6);for(let k=0;k<200;k++){const t=talents().find(t=>!whyNot(t.name));if(t)learnSkill(t.name)}`;
 // ---------- raiders on the road ----------
 {const g=start(20);g(`makeHome(${team(1)},50);${all};port=0;cargo=50;me.x=1500;me.y=0;0`);
  g(`globalThis.raid=(hp,d=300)=>{hunters.length=0;raider({});const h=hunters[0];h.hp=h.cap=hp;h.speed=330;h.x=me.x+d;h.y=me.y;h.vx=h.vy=0;casts.length=0;gunner.shield=0;gunner.pulse=gunner.ray=null;slowTill=0;return h};globalThis.go=(s)=>{for(let i=0;i<s*30;i++){age+=1/30;hunt(1/30);practise(1/30)}};globalThis.use=n=>{putOnBar(n,0);for(const t of talents())if(readyAt(t.name))age+=60;gunner.shield=0;return useSkill(0)};0`);
  for(const name of ['rockets','pulse','neutron','swarm']){g('raid(6,200)');const xp=g('experience()');assert(g(`use('${name}')`),name);g('hunters[0]&&(hunters[0].t=0);go(name==="pulse"?7:4)'.replace('name',JSON.stringify(name)));assert.equal(g('hunters.length'),0,name+' beats a raider: '+g('hunters[0]&&hunters[0].hp'));assert(g('experience()')>xp,name+' '+g('experience()')+' '+xp+' '+g('level()'))}
  g('raid(20,900);globalThis.d0=distance(hunters[0],me);go(1);globalThis.wayPlain=d0-distance(hunters[0],me);raid(20,900);use("slow");raid(20,900);slowTill=age+6;slowPace=.25;go(1);globalThis.waySlow=900-distance(hunters[0],me);0');assert(g('waySlow')<.45*g('wayPlain'),'time is slow for raiders: '+g('waySlow')+' '+g('wayPlain'));
  g('cargo=50;raid(20,60);use("shield");hunters.length=0;raid(20,60);gunner.shield=age+5;go(2)');assert.equal(g('cargo'),50,'nothing is stolen through a shield');g('gunner.shield=0;go(1.5)');assert(g('cargo')<50);
  g('hunters.length=0;target=null;me.vx=300;me.vy=0;globalThis.x0=me.x;use("leap")');assert(Math.abs(g('me.x-x0')-g('worth("leap","far",3)'))<1);
  g('vital=.3;use("mend")');assert(g('vital')>.9);g('vital=1');assert.equal(g('use("mend")'),null,'nothing to mend, and no wait for it');assert.equal(g('waitLeft("mend")[1]>0'),false);
  g('hunters.length=0');for(const name of ['rockets','pulse','neutron','swarm','stasis','slow'])assert.equal(g(`use('${name}')`),null,name+' is not wasted on nobody');
  // Everything comes along into the next square.
  g('raid(20,300);use("rockets");go(.2);globalThis.r=casts[0];globalThis.rx=r.x-me.x;me.x+=4200;for(const h of hunters)h.x+=4200;for(const c of casts){c.x+=4200;for(const p of c.trail||[])p.x+=4200}crossTile()');assert(Math.abs(g('r.x-me.x-rx'))<.01&&g('abs(me.x)<2101'))}
 console.log('PASS every skill does on the road what the tree says');

 // ---------- in waves ----------
 {const g=start(21);g(`makeHome(${team(6)},500);${all};globalThis.foes=(n,kind='burr',hp=9,d=260)=>{invaders.length=0;for(let i=0;i<n;i++)invaders.push({kind,a:i*.12,d,x:d*cos(i*.12),y:d*sin(i*.12),vx:0,vy:0,hp,cap:hp,i,state:3,t:0,spin:0,sway:0,speed:0,slow:0,hit:-9,loot:0,next:1e9,called:true,far:false,s:1,to:d});casts.length=0;gunner.pulse=gunner.ray=null};home.crew.guard=0;0`);
  g('callWave(3);run(.1);globalThis.use=(n)=>{putOnBar(n,0);age+=0;const p=away();me.x=p.x+150;me.y=p.y;port=0;return cast(gunner,n,talent(n).most,0)};wave.at=age+1e6;wave.next=1e9;home.crew.guard=0;0');
  // The darts of the spirit itself stay out of it.
  g('globalThis.passBy=(s,each)=>{for(let i=0;i<s*30;i++){age+=1/30;gunner.dazed=age+9;practise(1/30);if(each)each()}};0');
  for(const [name,least] of [['rockets',4],['pulse',6],['neutron',3],['swarm',4]]){g('foes(8)');const xp=g('experience()');assert(g(`use('${name}')`));g('passBy(9)');const left=g('invaders.length');assert(8-left>=least,name+' beats '+(8-left));assert(g('experience()')>xp,name+' '+g('experience()')+' '+xp+' '+g('level()'))}
  // A shell is hard in front, but not for the neutron beam.
  g('const hurtBy=0');for(const [name,part] of [['pulse',.75],['neutron',1]]){const loss=k=>{g(`foes(1,'${k}',1e5,300)`);g(`use('${name}');passBy(1.5)`);return 1e5-g('invaders[0].hp')};const r=loss('shell')/loss('burr');assert(name==='neutron'?r>=.99:r<part&&r>.2,name+' on a shell: '+r)}
  // Time stands still in one place and is slow everywhere.
  g("foes(3,'burr',1e5,300);use('stasis');passBy(.3)");assert(g('invaders.every(q=>paceOf(q)===0)'));g("passBy(20)");assert(g('invaders.every(q=>paceOf(q)===1)'));
  g("foes(3,'burr',1e5,500);slowTill=0;use('slow');passBy(.3)");assert(g('invaders.every(q=>abs(paceOf(q)-worth("slow","pace",3))<1e-9)'));
  // A butterfly is safe from all of it.
  g("foes(1,'burr',1e5,200);foes(1,'butterfly',5,200);invaders.push({...invaders[0],kind:'burr',hp:1e5,cap:1e5,i:9});for(const n of ['rockets','pulse','neutron','swarm','slow'])use(n);passBy(6)");assert(g("invaders.some(q=>q.kind==='butterfly'&&q.hp===5&&paceOf(q)===1)"));
  // The heart mends, but never above whole.
  g('home.siege.h=wave.heart=3;use("mend")');assert(g('wave.heart===7&&home.siege.h===7'));g('home.siege.h=wave.heart=home.siege.f-1;use("mend")');assert(g('wave.heart===wave.full'));
  // Sparks shorten the waits, and a second tap does nothing.
  g("foes(3,'burr',1e5,300);putOnBar('rockets',0);age+=100;port=0;useSkill(0);globalThis.w=waitLeft('rockets')[1];globalThis.n=casts.length;useSkill(0)");assert(g('casts.length===n&&w>5'));g('takeSpark(4)');assert(Math.abs(g("w-waitLeft('rockets')[1]")-4*g('law.toolbar[0].spark'))<1e-6);
  assert(Math.abs(g("w/talent('rockets').wait")-(1-g("bonus('haste')")))<1e-9)}
 // With roots the heart is bigger, and nothing else about the stake changes.
 {const g=start(22);g(`makeHome(${team(9)},500)`);g('callWave(3)');const was=J(g,'home.siege');const h=start(22);h(`makeHome(${team(9)},500);xp(3e6);for(const n of ['grasp','grasp','shield','roots','roots'])learnSkill(n);callWave(3)`);const now=J(h,'home.siege');assert.equal(now.f-was.f,2);assert.deepEqual([now.g,now.c,now.p],[was.g,was.c,was.p])}
 // Farther grasp, faster companion, harder darts.
 {const g=start(23);assert(g('keen===1&&grasp===1&&lasting===1'));g('xp(3e6);learnSkill("keen");learnSkill("grasp")');assert(g('abs(keen-1.12)<1e-9&&abs(grasp-1.15)<1e-9'));g('forgetSkills()');assert(g('keen===1&&grasp===1'))}
 console.log('PASS and in a wave too, for the heart as well, and butterflies are safe');
 }

 if(!part||part==='friends'){
 // ---------- a friend uses a skill here ----------
 const addr=g=>g('ownKeys().address'),step=(g,ms)=>g(`for(let i=0;i<${Math.round(ms/40)};i++)flight(.04)`),both=async(ms,...games)=>{for(let t=0;t<ms;t+=120){for(const g of games)step(g,120);await net.pass(120)}};
 const till=async(f,label,...games)=>{for(let i=0;i<100;i++){if(f())return;await both(240,...games)}assert.fail('never: '+label)};
 const A=tools(await net.open(file)),B=tools(await net.open(file,{kind:'laptop'}));A(`makeHome(${team(6,2,2,2,2)},500);home.name='Solanum'`);B('home.trips=9;mining=()=>{};xp(3e6);for(const n of ["rockets","slow","shield","pulse","leap"])learnSkill(n);0');
 A('readyGuests();markShown();0');B(`openCard(${JSON.stringify(addr(A))},${JSON.stringify(A('guestKey()'))})`);await net.until(20000,()=>B(`!!looks.get('${addr(A)}')`),'a look');
 B(`goThere(looks.get('${addr(A)}'));0`);await till(()=>B('!!guest'),'docked',A,B);
 A('callWave(3);gunner.dazed=1e9;home.crew.guard=0');await till(()=>A('helpers.size')===1&&B('aided&&aided.skills'),'the helper',A,B);
 A('globalThis.used=[];{const c=cast;cast=(s,n,r,m)=>{used.push([n,r,s.id]);return c(s,n,r,m)}}0');
 await till(()=>B('aided.foes.some(q=>!q.far)'),'enemies',A,B);const xp=B('experience()');
 B('gunner.x;useSkill(0)');await till(()=>A('used.length')>0,'the rocket',A,B);await both(3000,A,B);
 assert.deepEqual(J(A,'used'),[['rockets',1,B('pilotID')]],'once, however often it is said');
 // The owner's rules decide: no rank there is not, no skill that needs no use, and nobody hurries.
 const w=A('guestKey()'),id=A('home.siege.b'),four=n=>[n>>>24&255,n>>>16&255,n>>>8&255,n&255],say=(...b)=>B(`seal('${w}',new Uint8Array(${JSON.stringify(b.flat())}))`);
 for(const [n,r] of [[1,1],[3,9],[3,0],[2,1],[99,1],[0,0]])say(5,four(id),four(5e8+n*20+r),four(B('pilotID')),n,r);say(5,four(id+1),four(9e8),four(B('pilotID')),3,1);say(5,four(id),four(9e8),four(4711),3,1);say(5);say(5,Array(40).fill(255));
 await both(2000,A,B);assert.equal(A('used.length'),1,A('JSON.stringify(used)'));
 await till(()=>B('experience()')>xp||A('!wave'),'the guest learns from it',A,B);
 // An owner with an older game knows no skills: the guest is told, and nothing is used up.
 if(A('!!wave')){B('aided.skills=false;age+=60;0');assert.equal(B('useSkill(0)'),null);assert.match(B('flash'),/older/)}
 net.close(A);net.close(B);
 console.log('PASS a friend can use skills here, and the owner decides what they do');
 }
 process.exit(0);
})().catch(e=>{console.error(e);process.exit(1)});
