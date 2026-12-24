// SPDX-License-Identifier: MPL-2.0
// A planet travels as one text file: JSON with a checksum against damage, not
// against cheating. Phones share .txt and refuse endings they do not know.
// Version 1 lists exactly one planet. The fields are in PROTOCOL.md.
let offer=0;
const tame=(v,top=1e9)=>min(top,max(0,floor(+v)||0)),sumOf=o=>checkSky(enc.encode(JSON.stringify(o)));
function planetOf(v){ // whatever a file or an old save says becomes a planet that can be played
 let a=v.at,there=n=>Number.isInteger(n)&&n>0&&n<=cols*rows&&inside(n);
 if(!there(v.n))throw 0;
 return{n:v.n,name:tidy(String(v.name||'').slice(0,16))||titleOf(v.n),shards:tame(v.shards),spent:tame(v.spent),shown:tame(v.shown),
  grown:[...v.grown||[]].slice(0,12).map(g=>g&&titles[tame(g.k)]?{k:tame(g.k),l:max(1,tame(g.l,5))}:null),
  used:tame(v.used,60),flew:tame(v.flew,2),trips:tame(v.trips),arm:tame(v.arm,4),met:tame(v.met,1),
  at:there(a?.[1])?[tame(a[0]),a[1],cl(+a[2]||0,-2100,2100),cl(+a[3]||0,-2100,2100),min(tame(a[4]),tame(a[0])),cl(+(a[5]??1)||0,.6,1)]:0}
}
function pack(stars=[]){
 saveHome();
 let o={umbra:1,note:'A copy of a planet. Anyone who has this file can use it.',world:WORLD,saved:Date.now(),planets:[{...home,shards}],relics:[...archive],stars:stars.map(([n,a])=>[n,btoa(String.fromCharCode(...a))])};
 return JSON.stringify({...o,sum:sumOf(o)})
}
function unpack(text){
 let{sum,...o}=JSON.parse(text);
 if(o.umbra>1)throw'This file comes from a newer Umbra. Update the game, then open it again.';
 if(o.umbra!==1||o.world!==WORLD||sum!==sumOf(o)||o.planets.length!==1)throw 0;
 return{text,saved:o.saved,planet:planetOf(o.planets[0]),relics:[...o.relics],stars:o.stars.map(([n,s])=>{
  let a=Uint8Array.from(atob(s),c=>c.charCodeAt(0));if(a.length!==512)throw 0;return[n,a]
 })}
}
// Planets replaced on this device wait here, the latest first.
function shelf(){try{return[...JSON.parse(readLocal('shelf')||'[]')]}catch{return[]}}
const untouched=()=>!wealth()&&!cargo&&home.name===titleOf(home.n);
function moveIn(){ // the present planet goes to the shelf first, or nothing happens at all
 let{planet,relics,stars,text}=offer,list=shelf().filter(t=>t!==text),bare=untouched();
 if(!bare)list.unshift(pack());
 if(!saveLocal('shelf',JSON.stringify(list.slice(0,12)))&&!bare){offer=0;carry('This browser has no room to keep your present planet, so nothing has changed.');return}
 cargo=rare=warm=hotAt=0;vital=1;calm=age+5;belts.clear();shots=[];
 shards=planet.shards;delete planet.shards;Object.assign(home,planet);
 for(let n of relics)remember(n);for(let[n,a]of stars)absorb(n,a);
 saveLocal('relics',JSON.stringify([...archive]));
 wake();saveHome();saveLocal('shards',String(shards));saveLocal('moved',String(now()+random()));
 panel();light=.7;alertMe(home.name+' is here',3);for(let i=0;i<5;i++)bell(262*2**([0,4,7,12,16][i]/12),1.4,i*.09)
}
// The same game open twice would write the old planet back over the new one.
addEventListener('storage',e=>{if(e.key===root+'moved'){gone=true;location.reload()}});
function propose(o){offer=o;if(untouched())moveIn();else carry()}
function carry(say=''){
 let tell=(id,p,when)=>$(id).textContent=p.name+'\n✦ '+(p.shards+p.spent)+' light gathered, '+p.shards+' left\nArmour '+p.arm+' · '+p.grown.filter(Boolean).length+' things grown'+(p.at?'\n'+p.at[0]+' light on the way':'')+when;
 $('carried').textContent=say;$('pick').hidden=$('back').hidden=!!offer;$('swap').hidden=!offer;
 if(offer){
  let p=offer.planet;saveHome();
  tell('mine',{...home,shards},'');tell('theirs',p,'\nSaved '+new Date(offer.saved).toLocaleString('en',{dateStyle:'medium',timeStyle:'short'}));
  $('older').hidden=p.shards+p.spent>=wealth()
 }
 $('shelf').replaceChildren(...shelf().flatMap(t=>{try{
  let o=unpack(t),b=document.createElement('button');b.textContent='Bring back '+o.planet.name+' · ✦ '+(o.planet.shards+o.planet.spent);b.onclick=()=>propose(o);return b
 }catch{return[]}}))
}
async function receive(file){
 if(!file)return;
 try{
  if(file.size>6e6)throw 0;
  let a=new Uint8Array(await file.arrayBuffer());
  if(magic.every((x,i)=>x===a[i]))carry('Stars added · '+mergeSnapshot(a));
  else propose(unpack(plain.decode(a)))
 }catch(e){offer=0;carry(e.trim?e:'This is not a planet from this game, or the file is damaged. Nothing has changed.')}
}
$('carry').onclick=()=>panel('carry');
$('pack').textContent=coarse?'Send a copy':'Save a copy';
$('pack').onclick=()=>hand(new File([pack([...skies])],'umbra-planet-'+new Date().toISOString().slice(0,10)+'.txt',{type:'text/plain'}),'Planet saved to a file');
$('open').onclick=()=>$('file').click();
$('file').onchange=e=>{receive(e.target.files[0]);e.target.value=''};
$('take').onclick=moveIn;$('keep').onclick=()=>{offer=0;carry('Your planet stays as it was.')};
addEventListener('dragover',e=>e.preventDefault());
addEventListener('drop',e=>{e.preventDefault();panel('carry');receive(e.dataTransfer.files[0])});
