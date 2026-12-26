// SPDX-License-Identifier: MPL-2.0
// The rules give one answer: in CLIPS, in the small engine, in any order of
// firing, and the same one that v4.1.0 worked out in code.
const load=require('./compat.cjs'),assert=require('node:assert/strict'),fs=require('node:fs'),zlib=require('node:zlib');
const {open}=require('./rules.cjs');
const [,,file,before]=process.argv,old=open(before,1);
// Both live on the planet that the old game chose, since the new one knows more squares.
const planet=old('JSON.stringify(home)'),big=open(file,1,{},s=>s,planet),small=open(file,1,{CLIPS:null},s=>s,planet);
assert(big('!!program.say')&&!small('program.say'));
const wasm=new WebAssembly.Module(zlib.inflateSync(Buffer.from(fs.readFileSync(file,'utf8').match(/const engine='([^']+)'/)[1],'base64')));
assert.deepEqual(WebAssembly.Module.imports(wasm),[],'the engine cannot reach anything outside');

// Every question with random facts, from ordinary to silly.
let s=7;const u=()=>(s=s*48271%2147483647)/2147483647,int=n=>Math.floor(u()*n),of=(...a)=>a[int(a.length)];
const pilot=()=>['pilot',{load:of(0,int(9),int(500),int(5000)),sunlight:0,health:u(),armour:int(6),trips:int(3)}];
const place=()=>['place',{sun:u()*1.02,home:of(u(),u()*12),surface:of(-20,u()*300,u()*40000),of:int(4),turn:u(),out:of(0,0,int(900),u()*30000)}];
const skill=(job,most)=>['skill',{job,power:of(0,u()*most)}],none=job=>['skill',{job,power:0}];
const questions={
 team:()=>[['team',{job:of('guard','courier','lamplighter','gardener','weaver'),size:int(62)}]],
 errands:()=>[['errands',{out:int(2)}],pilot(),place(),skill('courier',400)],
 square:()=>[['square',{depth:u(),own:int(2)}],skill('gardener',.4)],
 finished:()=>[['finished',{kind:of('asteroid','creature'),hits:1+int(9),depth:u(),of:int(4),rich:of(1,1,2,3)}]],
 caught:()=>[['caught',{kind:of('light','sunlight'),pieces:1+int(40)}]],
 gate:()=>[['gate',{sun:u(),of:int(4),apart:int(2),planet:int(2)}],pilot()],
 road:()=>[['road',{seconds:of(.1,.14,1),chance:of(u(),u()*.02),raiders:int(4),people:of(0,0,int(5))}],pilot(),place(),skill('guard',2e3),skill('lamplighter',4),...Array.from({length:int(4)},(_,id)=>['raider',{id,gap:u()*2500,ground:u()*4000,age:u()*40,loot:of(0,int(90))}])],
 field:()=>[['field',{seconds:of(1,1.1),chance:of(u(),u()*.05),luck:of(u(),u()*.05),gatherers:int(4),rich:int(2),people:of(0,0,int(4))}],[...pilot().slice(0,1),{...pilot()[1],trips:int(9)}],place(),...Array.from({length:int(4)},(_,id)=>['gatherer',{id,gap:u()*4500,age:u()*180,load:int(80)}])],
 touch:()=>{let p=pilot();p[1].sunlight=int(p[1].load+1);return[['touch',{strength:1+int(30)}],p]},
 struck:()=>[['struck',{strength:1+int(3),loot:of(0,int(200))}],place()],
 sunshine:()=>[['sunshine',{seconds:of(.1,.14,1),chance:of(u(),u()*.05),awake:u()*20,docked:int(2),shade:of(0,u()*30)}],pilot(),place()],
 'burned-out':()=>[['burned-out'],pilot()],
 purse:()=>[['purse',{light:int(3000)}],pilot()],
 recruit:()=>[['purse',{light:int(120)}],['planet',{light:0,used:int(62)}]],
 dealing:()=>[['dealing',{chosen:of(0,5,10,50,100,int(400)),earned:of(0,int(9),int(300)),word:of(0,int(60)),owes:of(0,int(20),int(120)),quiet:u()*60,others:of(0,int(40),int(400)),together:of(0,10,30,100,300)}]],
 returned:()=>[['returned',{units:1+int(100),today:of(0,int(12))}]],
 reference:()=>[['reference',{units:int(200),known:int(100),days:u()*300}]],
 planet:()=>[['planet',{light:int(9000),used:int(61)}]],
 arrival:()=>[['arrival',{light:int(400),chance:of(u(),u()*.3),luck:u(),peace:of(1e6,u()*200)}],['keep',{light:of(int(60),int(3000)),crew:1+int(61),waves:of(0,int(9))}],[...pilot().slice(0,1),{...pilot()[1],trips:int(9)}]],
 lands:()=>[['lands',{kind:of('rock','sipper','shell'),stake:of(1,u()*20),veil:int(3)}],['keep',{light:of(0,int(9),int(3000)),crew:1+int(61),waves:int(9)}],['stand',{job:'gardener',power:of(0,u()*.6)}]],
 broken:()=>[['broken',{kind:of('rock','sipper','shell'),hits:1+int(40),loot:of(0,int(30))}]],
 dare:()=>[['dare',{level:1+int(6)}],['keep',{light:of(int(60),int(3000)),crew:1+int(61),waves:0}]],
 planting:()=>[['planting',{level:1+int(6)}],['stand',{job:'gardener',power:of(0,u()*.6)}]],
 'next-round':()=>[['next-round',{level:1+int(6),number:1+int(30)}]],
 learning:()=>[['learning',{points:int(4),level:1+int(60)}],['known',{name:'none',rank:1,above:0}],...['rockets','keen','pulse','splinters','neutron','slow','mend'].map(name=>['known',{name,rank:int(4),above:int(9)}])],
 regret:()=>[['regret',{docked:int(2),wave:of(0,0,1),light:int(3)}]],
 fallen:()=>[['fallen',{kind:of('raider','rock','shell'),hits:of(0,u()*20,int(900)),by:of('spirit','familiars','friend')}]],
 ram:()=>[['ram',{kind:of('burr','rock','boulder','squint','sting','thicket','shell','murk','grudge'),veil:int(3),heart:1+int(30)}]],
 'load-home':()=>[['load-home',{light:int(900),astray:int(30)}]],
 'stood-by':()=>[['stood-by',{level:int(7),seconds:u()*90}]],
 'wave-over':()=>[['wave-over',{came:1+int(27),through:of(0,int(9))}]]
};
const answer=(g,facts)=>g('JSON.stringify(decide(...'+JSON.stringify(facts)+'))');
const used=new Set;let asked=0;
big('watcher=(a,r)=>{globalThis.firedNow=r.fired}');
for(const strategy of ['depth','random','breadth','complexity']){
 big('program.say("(set-strategy '+strategy+')")');
 for(const [name,make] of Object.entries(questions))for(let i=0;i<(strategy==='depth'?600:200);i++){
  const facts=make(),a=answer(big,facts);assert.equal(a,answer(small,facts),name+' '+JSON.stringify(facts));
  for(const k in JSON.parse(a))used.add(k);asked++
 }
}
const names=big(`pieces(Object.values(RULES).join('\\n')).filter(p=>p.kind==='defrule').map(p=>[p.name,p.code.match(/\\(assert \\((\\S+)/)[1],p.code.split('(assert').length-1,p.code.split('=>').length-1].join(' ')).join('\\n')`).split('\n').map(l=>l.split(' '));
for(const [name,gives,asserts,arrows] of names){assert(asserts==='1'&&arrows==='1',name+' must answer with one fact');assert(used.has(gives.replace(/\)+$/,'')),name+' was never seen to fire')}
console.log('PASS',names.length,'rules,',asked,'questions, CLIPS and the small engine agree in four orders of firing');

// The same decisions as in v4.1.0, to four decimals.
const near=(a,b,why,by=6e-5)=>assert(Math.abs(a-b)<=by,why+': '+a+' / '+b);
const ask=(...f)=>JSON.parse(answer(big,f)),alone=(o={})=>['pilot',{load:0,sunlight:0,health:1,armour:0,trips:1,...o}],at=(sun,home=5)=>['place',{sun,home,surface:9e3}];
for(let i=0;i<=1000;i++){
 const x=i/1000;
 for(let a=0;a<5;a++)near(big(`burn(${x},${a})`),old(`burn(${x},${a})`),'heat at '+x);
 near(ask(['road',{seconds:.1,chance:1,raiders:0}],at(x),none('lamplighter')).danger?.[0].rate||0,old(`peril(${x})`),'raiders at '+x);
 const p=old(`rayRate(${x})`);
 if(p>1e-3)for(const [k,yes] of [[-2e-4,true],[2e-4,false]])assert.equal(!!ask(['sunshine',{seconds:1,chance:p+k,awake:9,docked:0}],alone(),at(x))['sunlight-falls'],yes,'sunlight at '+x)
}
for(let shown=0;shown<9000;shown++)assert.equal(big(`ripe(${shown},home.used)`),old(`home.shown=${shown};ripe()`),'what a planet of an older version has earned at '+shown);
const both=s=>assert.equal(big(s),old(s),s);
for(let n=1;n<=361;n++){both(`relic(${n}).grade+' '+deepOf(${n})+' '+ringOf(deepOf(${n}))`);if(old(`inside(${n})`))near(big(`squareRule(${n}).back`),old(`refill(${n})`),'regrowth in '+n,.02)}
for(let xp=0;xp<4e5;xp+=997)assert.equal(big(`relicPoints=${xp};level()`),old(`experience=${xp};level()`),xp+" XP");
const rocks=g=>JSON.parse(g('JSON.stringify(Array.from({length:361},(_,i)=>i+1).filter(inside).flatMap(n=>belt(n).map(q=>[n,q.i,q.x,q.y,q.cap].join())))')),A=new Set(rocks(old)),B=new Set(rocks(big));
const gone=[...A].filter(q=>!B.has(q)).length,came=[...B].filter(q=>!A.has(q)).length;assert(gone+came<=2);
console.log('PASS heat, raiders, sunlight, growth, relics and regrowth as in v4.1.0. Of',A.size,'asteroids and creatures',gone,'gone,',came,'new');

// Rules that are wrong, endless or bottomless leave the last good set in force.
const set=text=>big(`(()=>{try{enact({...RULES,mine:${JSON.stringify(text)}});return''}catch(e){return e.message}})()`),fine=()=>assert.equal(ask(['purse',{light:90}],alone())['armour-made'][0].price,80);
for(const [text,why] of [['(defrule a (raod) => (assert (say (text 1)))','never closed'],['(defrule a (place (son 1)) => (assert (say (text 1))))','son'],['(defrule a (road) => (assert (say (txt 1))))','txt'],['(deffacts sun (heat (start 1)))','armour'],['(deffacts more (worth (kind x) (light much)))','NUMBER|allowed|type'],['(defrule a (road) => (assert (gift (load lots))))','allowed types'],['(system "ls")','.']]){
 assert.match(set(text),new RegExp(why));fine()
}
for(const text of ['(defrule a (road) (danger (rate ?r)) => (assert (danger (rate (+ ?r 1)))))','(defrule a (road) => (while TRUE do (+ 1 1)))','(deffunction f (?n) (+ 1 (f ?n))) (defrule a (road) => (assert (gift (load (f 1)))))','(defrule a (road) => (assert (gift (load (/ 1 0)))))','(defrule a (road) => (assert (gift (load (nth$ 1 (create$ lots))))))']){
 assert.equal(set(text),'',text);
 assert.equal(answer(big,[['road',{seconds:.1,chance:1,raiders:0}],alone(),at(.5)]),'{}');fine() // stopped, and the built-in set is back
}
for(const f of ['open "x" y','system "ls"','load "x"','time','random','exit','run','reset','clear','build "x"'])assert.match(big(`program.say(${JSON.stringify('('+f+')')})`),/Missing function/);
assert.equal(set('(defrule bonus (road) => (assert (gift (load 5))))'),'');
assert.equal(big('cargo=3;decide(["road",{seconds:1,chance:1,raiders:0}]);cargo'),8);
const m0=big('enact(RULES);CLIPS.memory.buffer.byteLength');big('for(let i=0;i<300;i++)enact(RULES);for(let i=0;i<60000;i++)decide(["square",{depth:i%997/997,own:0}])');
assert(big('CLIPS.memory.buffer.byteLength')-m0<3e6,'memory grows');
console.log('PASS broken, endless and bottomless rules, closed doors, steady memory')
