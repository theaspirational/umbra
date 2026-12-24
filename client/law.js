// SPDX-License-Identifier: MPL-2.0
// The game asks, the rules decide. Every number and decision of the game is in
// rules/*.clp. This file is the only door between them and the code.
//
// An engine is one function. It takes the text of the rules and gives back
//   tables                 the facts from deffacts, as [name, {slot: value}]
//   ask(facts, most)       puts facts down as text, runs the rules, takes the
//                          facts away again. Returns {facts, fired, spent, said}
//   say(expression, most)  optional: answers the console in plain text
//   close()
// or throws an Error with a message for the person who wrote the rules. Two are
// here: CLIPS below, and the small one in small.js. A third needs nothing else.
const RULES=__RULES__,patience=1e3,effort=2e5; // RULES: file name to text

function clipsEngine(x){
 x._initialize();
 // A copy of the fresh memory brings the module back after a crash.
 const fresh=new Uint8Array(x.memory.buffer).slice(),top=x.__stack_pointer.value;
 const write=s=>{let a=enc.encode(s);new Uint8Array(x.memory.buffer,x.buffer(a.length),a.length).set(a);return a.length};
 const read=(from=0,to=x.length())=>new TextDecoder().decode(new Uint8Array(x.memory.buffer,x.text()+from,to-from));
 const guard=f=>{
  try{return f()}catch(e){ // the stack ran out, or the memory
   if(e.rules)throw e;
   let a=new Uint8Array(x.memory.buffer);a.fill(0);a.set(fresh);x.__stack_pointer.value=top;
   throw Object.assign(Error('The rules ran out of memory. Does something call itself?'),{crash:true})
  }
 };
 const wrong=s=>Object.assign(Error(s),{rules:true});
 return text=>guard(()=>{
  let e=x.create();
  if(!x.load(e,write(text))){let s=read();x.destroy(e);throw wrong(plainError(s))}
  let mark=x.start(e),tables=JSON.parse(read());
  return{tables,
   ask:(facts,most=patience)=>guard(()=>{
    let fired=x.decide(e,mark,write(facts),most,effort),from=x.said();
    if(fired<0)throw wrong(plainError(read()));
    return{facts:JSON.parse(read(from)),fired,spent:!!x.halted(),said:from?read(0,from):''} // said: what a rule or a trace printed
   }),
   say:(s,most=effort)=>guard(()=>{let ok=x.answer(e,write(s),most);return(ok?read():plainError(read()))+(x.halted()?'\nStopped: it ran for too long.':'')}),
   close:()=>x.destroy(e)}
 })
}
const plainError=s=>s.replace(/\[[A-Z]+\d+\] ?/g,'').replace(/\bMAIN::/g,'').replace(/\n{2,}/g,'\n').trim();

// ---------- reading a rule text ----------
// Splits it into pieces such as (defrule ...). A comment belongs to the piece below it.
function pieces(text){
 let list=[],depth=0,from=0,start=0,line=1,at=1;
 for(let m of text.matchAll(/;[^\n]*|"(?:\\[^]|[^"\\])*"|[()\n"]/g)){
  let s=m[0];
  if(s==='('){if(!depth++){start=m.index;at=line}}
  else if(s===')'){
   if(!depth--)throw Error('Line '+line+': one ) too many');
   if(!depth){
    let end=m.index+1,code=text.slice(start,end),[,kind='',name='']=code.match(/^\(\s*([^\s()";]+)\s*([^\s()";]*)/)||[];
    if(name)name=name.replace(/^MAIN::/,'');
    list.push({kind,name,code,line:at,text:text.slice(from,end).replace(/^\s*\n/,'').trimEnd()});from=end
   }
  }else if(s==='"')throw Error('Line '+line+': a " is never closed');
  line+=s.split('\n').length-1
 }
 if(depth)throw Error('Line '+at+': a ( is never closed');
 return list
}

// ---------- the set of rules in force ----------
const engine=typeof CLIPS==='object'&&CLIPS?clipsEngine(CLIPS):smallEngine;
let program,law={},numbers=new Set,watcher=null,mend=()=>enact(RULES);
function enact(files){ // all of it works, or the set in force stays
 let text=Object.values(files).join('\n'),list=pieces(text),next=engine(text),book={},kinds=new Set;
 for(let[name,slots]of next.tables)(book[name]||=[]).push(slots);
 for(let p of list)if(p.kind==='deftemplate')for(let[,s]of p.code.matchAll(/\(slot\s+([^\s()]+)\s*\(type NUMBER\)/g))kinds.add(p.name+' '+s);
 try{
  for(let name of['flight','familiar','pull','ring','asteroid','theft','armour','waking','size','steps','growth','relic','levels'])
   if(!book[name])throw Error('The game needs a ('+name+' ...) fact.');
  for(let[name,slots]of next.tables)honest(name,slots,kinds)
 }catch(e){next.close();throw e}
 try{program?.close()}catch{}
 program=next;numbers=kinds;law=book;settleLaw()
}
function honest(name,slots,kinds=numbers){
 for(let s in slots)if(kinds.has(name+' '+s)&&!Number.isFinite(slots[s]))throw Error('('+name+' ('+s+' '+slots[s]+')) is not a number')
}
// Tables that the code reads on every frame, unpacked once.
let limits,armour,ringStart,rings,flightLaw,familiarLaw,pullLaw,asteroidLaw,theftLaw,sizeLaw;
function settleLaw(){
 let by=(list,k)=>Object.fromEntries(list.map(a=>[a[k],a])),sorted=(list,k)=>[...list].sort((a,b)=>a[k]-b[k]);
 let steps=sorted(law.armour,'level');limits=steps.map(a=>a.holds);armour=steps.map(a=>a.costs).filter(Boolean);
 let r=sorted(law.ring,'depth');ringStart=r.map(a=>a.depth);rings=r.map(a=>a.name);
 [flightLaw]=law.flight;[asteroidLaw]=law.asteroid;[theftLaw]=law.theft;[sizeLaw]=law.size;
 familiarLaw=by(law.familiar,'task');pullLaw=by(law.pull,'of');
 squareLaw.clear();ripeKey=''
}

// Four decimals are plenty for the rules, and short facts are the same on every
// device. Answers are cut the same way and sorted, so no engine can show its habits.
let exact=v=>round(v*1e4)/1e4;
const trimmed=slots=>{for(let k in slots)if(typeof slots[k]==='number')slots[k]=exact(slots[k]);return slots};
const factText=([name,slots])=>'('+name+Object.entries(slots||{}).map(([k,v])=>' ('+k+' '+(typeof v==='number'?exact(v):v)+')').join('')+')';
function decide(...facts){ // decide(['purse',{light:90}]) gives {'armour-made':[{level:1,price:80}]}
 let asked=facts.map(factText).join('\n'),r,why;
 try{
  r=program.ask(asked);
  if(r.spent)why='The rules went round in circles and were stopped.';
  else for(let[name,slots]of r.facts)honest(name,trimmed(slots))
 }catch(e){why=e.message}
 if(why){mend(why,asked);return{}} // the game goes on with a set that worked
 let out={};
 for(let[name,slots]of r.facts.map(f=>[f,JSON.stringify(f)]).sort((a,b)=>a[1]<b[1]?-1:1).map(f=>f[0]))(out[name]||=[]).push(slots);
 watcher?.(asked,r);
 for(let s of out.say||[])alertMe(String(s.text),2.6);
 for(let g of out.gift||[]){cargo=max(0,cargo+round(g.load));rare=min(rare,cargo);vital=cl(vital+g.health,0,1);me.energy=cl(me.energy+g.energy,0,1)}
 return out
}

// ---------- the questions ----------
// Facts are gathered here and nowhere else, so another device can ask the same.
const sunward=()=>hypot(gx(stage)+me.x/span,gy(stage)+me.y/span)/rim;
const pilotFact=()=>['pilot',{load:cargo,sunlight:rare,health:vital,armour:home.arm,trips:home.trips||0}];
const placeFact=()=>['place',{sun:sunward(),home:homeward()/span,surface:distance(me,away())-radius()}];
const burn=(x,a=home.arm)=>decide(['sunshine',{seconds:0,chance:1,awake:1e6,docked:0}],['pilot',{load:0,sunlight:0,health:1,armour:a,trips:1}],['place',{sun:x,home:9,surface:9999}]).burns?.[0].rate||0;
const squareLaw=new Map;
function squareRule(n){ // how full a square is and how fast it fills again
 let own=+(n===home.n),depth=exact(deepOf(n)),key=depth+' '+own,a=squareLaw.get(key); // equally far squares are alike
 if(!a){let r=decide(['square',{depth,own}]);squareLaw.set(key,a={share:r.filled?.[0].share??0,back:r.regrows?.[0].seconds??1e9})}
 return a
}
let ripeKey='',ripeNow=0;
const planetFact=()=>['planet',{light:floor(home.shown),used:home.used}];
function ripe(){ // steps earned and not yet taken
 let key=floor(home.shown)+' '+home.used;
 if(key!==ripeKey){ripeKey=key;ripeNow=decide(planetFact()).ripe?.[0].steps??0}
 return ripeNow
}
enact(RULES);
