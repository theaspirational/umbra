// SPDX-License-Identifier: MPL-2.0
// The page's half of the workbench. Only dev.py puts it into a game. The
// published file never has it, and check.py makes sure of that.
online=false; // other pilots are not part of an experiment
const umbraDev='__TOKEN__',benchSets=[],benchLast=new Map;
let benchFiles=RULES,benchGood=[],benchTrouble='',benchNote='';

// ---------- what an outside tool can ask for ----------
const bench={
 // The whole set at once: file name to text. All of it works or nothing changes.
 rules({files}){
  try{enact(files)}catch(e){benchTrouble=benchWhere(files,e.message);throw Error(benchTrouble)}
  benchGood.push(benchFiles);if(benchGood.length>50)benchGood.shift();
  let before=benchFiles;benchFiles=files;benchTrouble='';belts.clear();
  return{changed:benchDiff(before,files)}
 },
 // Facts in, facts out. The flight does not notice.
 ask({facts}){let r=program.ask(facts);return{facts:r.facts,fired:r.fired,stopped:r.spent,printed:r.said}},
 say({text}){if(!program.say)throw Error('This browser has no WebAssembly, so CLIPS cannot answer.');return program.say(text)},
 last(){return Object.fromEntries(benchLast)},
 tables(){return law},
 state(){
  return{square:titleOf(stage),stage,x:round(me.x),y:round(me.y),speed:round(hypot(me.vx,me.vy)),sun:exact(sunward()),ring:rings[ringOf(deepAt(me.x,me.y))],
   load:cargo,sunlight:rare,health:exact(vital),energy:exact(me.energy),armour:home.arm,balance:shards,trips:home.trips||0,atHome:!!port,
   raiders:hunters.map(h=>({gap:round(distance(h,me)),hits:h.hp,speed:round(h.speed),loot:h.loot})),seconds:round(age),engine:CLIPS?'CLIPS':'small'}
 },
 place({name}){if(!Object.hasOwn(benchPlaces,name))throw Error('Places: '+Object.keys(benchPlaces).join(', '));benchPlaces[name]();benchPlace=name;return bench.state()},
 // Runs inside the game, so it sees every variable and function of it.
 async js({text}){let v=await eval(text);return v===undefined?null:benchPlain(v)}
};
const benchPlain=v=>{try{return JSON.parse(JSON.stringify(v,(k,x)=>x instanceof Map?Object.fromEntries(x):x instanceof Set?[...x]:typeof x==='function'?'(function)':x))}catch{return String(v)}};
async function perform(o){
 try{if(!Object.hasOwn(bench,o.do))throw Error('Unknown: '+o.do);return{ok:true,value:await bench[o.do](o)}}
 catch(e){return{ok:false,error:e.message}}
}

// ---------- which piece is wrong ----------
const benchPieces=files=>Object.entries(files).flatMap(([file,text])=>pieces(text).map(p=>({...p,file})));
function benchWhere(files,why){
 let list=[];
 for(let[file,text]of Object.entries(files))try{list.push(...pieces(text).map(p=>({...p,file})))}catch(e){return'rules/'+file+'.clp:'+e.message.replace(/^Line (\d+): /,'$1 ')}
 let works=n=>{try{engine(list.slice(0,n).map(p=>p.code).join('\n')).close();return true}catch{return false}};
 if(works(list.length))return why;
 let a=0,b=list.length; // the first a pieces work, the first b do not
 while(b-a>1){let m=a+b>>1;if(works(m))a=m;else b=m}
 let p=list[a];
 return'rules/'+p.file+'.clp:'+p.line+' '+p.name+'\n'+why.replace(/^\s*ERROR:\s*$/m,'').trim()
}
function benchDiff(a,b){
 let old=new Map(benchPieces(a).map(p=>[p.kind+' '+p.name,p.code])),out=[];
 for(let p of benchPieces(b)){let k=p.kind+' '+p.name;if(old.get(k)!==p.code)out.push((old.has(k)?'changed ':'added ')+p.name);old.delete(k)}
 return[...out,...[...old.keys()].map(k=>'removed '+k.split(' ')[1])]
}
mend=(why,asked)=>{ // a set that loads can still go wrong in flight
 let files=benchGood.pop()||RULES;
 benchTrouble=why+'\nThe set before it is back in force. It was asked:\n'+asked;
 try{enact(files)}catch{enact(files=RULES)}
 benchFiles=files;benchMark();benchSend({trouble:benchTrouble})
};
watcher=(asked,r)=>benchLast.set(asked.match(/^\((\S+?)[\s)]/)[1],{asked:asked.split('\n'),answered:r.facts,...r.said&&{printed:r.said}});

// ---------- begin where it matters ----------
let benchPlace='';
function benchAt(x,y,load,more){ // x and y in squares from the sun
 let n=tile(round(x),round(y));if(visible)panel();
 sector(n);resetFlight((x-round(x))*span,(y-round(y))*span);updateSky();homeView(true);
 port=0;moved=true;cargo=load;rare=0;vital=1;me.energy=1;hotAt=0;home.trips||=1;wokeAt=-99;Object.assign(home,more)
}
const benchToward=(r,off=0)=>{let a=atan2(gy(home.n),gx(home.n))+off;return[r*rim*cos(a),r*rim*sin(a)]};
const benchPlaces={
 home(){cargo=rare=0;hunters=[];enterHome()},
 rich(){cargo=rare=0;hunters=[];shards=3000;home.arm=0;enterHome()},
 rim(){benchAt(...benchToward(.8,.4),0)},
 middle(){benchAt(...benchToward(.55),60)},
 raid(){benchAt(...benchToward(.6),150);let a=atan2(gy(home.n),gx(home.n));
  let s=decide(['road',{seconds:1e6,chance:0,raiders:0}],pilotFact(),placeFact())['raider-comes']?.[0]||{strength:8,speed:400};
  raider(s);Object.assign(hunters.at(-1),{x:me.x-600*cos(a),y:me.y-600*sin(a)})},
 heat(){benchAt(...benchToward(limits[0]+.03),90,{arm:0})},
 sun(){benchAt(...benchToward(limits.at(-1)+.04),200,{arm:limits.length-1})},
 again(){benchPlaces[benchPlace&&benchPlace!=='again'?benchPlace:'raid']()}
};

// ---------- a new build keeps the flight ----------
const benchKept=['stage','cargo','rare','vital','port','moved','track','hunters','rays','ringNow','benchPlace'];
function benchStash(){
 saveHome();
 let keep=Object.fromEntries(benchKept.map(k=>[k,eval(k)]));
 keep.me={...me,trail:[]};keep.hunters=hunters.map(h=>({...h,trail:[]}));keep.drops=drops.map(d=>({...d,start:d.start-age}));keep.homing=homing;keep.target=target;
 sessionStorage.setItem('umbra-bench',JSON.stringify(keep))
}
function benchBack(){
 let s=sessionStorage.getItem('umbra-bench');if(!s)return;sessionStorage.removeItem('umbra-bench');
 let v=JSON.parse(s);sector(v.stage);resetFlight(v.me.x,v.me.y);updateSky();
 stage=v.stage;cargo=v.cargo;rare=v.rare;vital=v.vital;port=v.port;moved=v.moved;track=v.track;hunters=v.hunters;rays=v.rays;ringNow=v.ringNow;benchPlace=v.benchPlace;
 Object.assign(me,v.me);drops.push(...v.drops.map(d=>({...d,start:d.start+age})));homing=v.homing;target=v.target;wokeAt=-99
}

// ---------- the line to dev.py ----------
const benchSend=body=>typeof fetch==='function'&&fetch('/answer',{method:'POST',headers:{'X-Umbra':umbraDev},body:JSON.stringify(body)}).catch(()=>{});
const benchDo=body=>fetch('/do',{method:'POST',headers:{'X-Umbra':umbraDev},body:JSON.stringify(body)}).then(r=>r.json());
function benchMark(){
 let box=$('bench');if(!box?.firstChild)return;
 let[dot,menu]=box.children;
 dot.textContent=(benchTrouble?'✕ ':'● ')+(benchTrouble||benchNote||'rules in force').split('\n').slice(0,6).join('\n');dot.style.color=benchTrouble?'#ff8a7a':'#8effc9'
}
function benchLine(){
 let box=document.createElement('div');box.id='bench';
 box.style.cssText='position:fixed;left:50%;top:6px;transform:translateX(-50%);max-width:min(560px,60vw);font:12px/1.4 ui-monospace,monospace;text-align:center;z-index:9';
 box.innerHTML='<button style="all:unset;cursor:pointer;white-space:pre-wrap;padding:3px 9px;border-radius:9px;background:#05111fd9"></button><div hidden style="margin-top:4px;padding:7px;border-radius:9px;background:#05111ff2"></div>';
 document.body.append(box);let[dot,menu]=box.children;
 dot.onclick=async()=>{menu.hidden=!menu.hidden;dot.blur();if(menu.hidden)return;
  let add=(s,f)=>{let b=document.createElement('button');b.textContent=s;b.style.cssText='margin:2px;font:12px ui-monospace,monospace;cursor:pointer';b.onclick=async()=>{b.blur();menu.hidden=true;let r=await f();if(r&&!r.ok){benchTrouble=r.error;benchMark()}};menu.append(b)};
  menu.replaceChildren();
  for(let name in benchPlaces)add(name,()=>perform({do:'place',name}));
  menu.append(document.createElement('br'));add('undo',()=>benchDo({do:'undo'}));
  for(let name of (await benchDo({do:'sets'})).value||[])add('use '+name,()=>benchDo({do:'use',name}))
 };
 benchMark();
 let tab='p'+pilotID+floor(now()*1e3),line=new EventSource('/events?t='+umbraDev+'&p='+tab);
 addEventListener('pagehide',()=>fetch('/answer',{method:'POST',keepalive:true,headers:{'X-Umbra':umbraDev},body:JSON.stringify({bye:tab})}));
 line.onmessage=async e=>{
  let o=JSON.parse(e.data);
  if(o.do==='reload'){ // code changed: look whether it can run at all, then take the flight along
   try{new Function(await(await fetch('/source?t='+umbraDev)).text())}catch(x){benchTrouble='The code does not parse: '+x.message;benchMark();benchSend({trouble:benchTrouble});return}
   benchStash();location.reload();return
  }
  let r=await perform(o);
  if(o.do==='rules')benchNote=r.ok&&r.value.changed.length?r.value.changed.join(', '):benchNote;
  benchMark();benchSend({id:o.id,...r})
 };
 line.onerror=()=>{benchNote='dev.py is not running';benchMark()};line.onopen=()=>{benchNote='';benchMark()};
 addEventListener('error',e=>benchSend({trouble:'JavaScript: '+e.message+' at '+e.lineno+':'+e.colno}));
 benchBack()
}
if(typeof EventSource==='function')setTimeout(benchLine);
