// SPDX-License-Identifier: MPL-2.0
// Preserve p3 numbers while presenting a navigable grid.
const rarity=['Common','Uncommon','Rare','Epic','Legendary'];
const tint=['#d5e3f5','#79ffac','#59dcff','#db99ff','#ffbc56'],points=[20,35,60,110,240];
const ranks=['Seeker','Voyager','Cartographer','Navigator','Starfarer'];
const archive=new Set;
let experience=0,stored=true,artifact,rosterKey='';
const level=()=>min(99,1+floor(sqrt(experience/40)));
const rankAt=n=>min(4,floor(n/2));
function relic(n){
 let roll=rng(0x94af311^Math.imul(n,0x267792bf)),u=roll();
 let grade=u<.01?4:u<.055?3:u<.2?2:u<.46?1:0;
 const word=['Echo','Seed','Core','Spectrum','Key','Eye','Lens','Shard'][floor(roll()*8)];
 const sky=['Tides','Light','Dawn','Mist','Orbit','Eternity','Nova','Night'][floor(roll()*8)];
 let a=roll()*T,r=n===1?410:530+roll()*900;
 let lights=beacons(n);
 for(let tries=0;tries<8&&lights.some(b=>hypot(r*cos(a)-b.x,r*sin(a)-b.y)<118);tries++)a+=T/8;
 return {x:round(r*cos(a)),y:round(r*sin(a)),grade,name:word+' of '+sky+' · '+series(n),n}
}
function remember(n){
 if(!Number.isInteger(n)||n<1||n>9999||archive.has(n))return false;
 archive.add(n);experience+=points[relic(n).grade];return true
}
function restoreArchive(){
 try{for(let n of JSON.parse(readLocal('relics')||'[]'))remember(n)}catch{}
}
restoreArchive();
addEventListener('storage',e=>{if(e.key===root+'relics')restoreArchive()});
function salvage(){
 if(!artifact||artifact.n!==stage)artifact=relic(stage);
 if(archive.has(stage)||distance(me,artifact)>48)return;
 let prior=level();restoreArchive();if(!remember(stage))return;
 stored=saveLocal('relics',JSON.stringify([...archive]));
 let g=artifact.grade;
 light=.28;ping(artifact,tint[g],true);
 for(let i=0;i<4;i++)bell(330*2**(i/3),1,.12*i);
 alertMe((prior<level()?'Level '+level()+' · ':'')+rarity[g]+' · +'+points[g]+' XP',4);
 if(visible==='journey')showArchive()
}
function findable(){return artifact?.n===stage&&!archive.has(stage)&&distance(me,artifact)<330}
function drawRelic(){
 if(!findable())return;
 let p=artifact,x=sx(p.x),y=sy(p.y),col=tint[p.grade];
 if(edge(x,y,-22))return;
 local(x,y,reduced?0:age*.75,mapMix>.5?.52:1);
 flare(0,0,72,col,.88);
 for(let i=0;i<6;i++){
  path([0,-22,19,-11],null,col,1.7);
  path([0,-17,8,-6,0,0],i%2?col:white);c.rotate(T/6)
 }
 done()
}
function arrival(){
 let a=airID*2.399963;
 resetFlight(round(118*cos(a)),round(118*sin(a)));me.a=-.58;me.energy=1;me.cd=0;shots=[]
}
function jump(n){
 if(!publicMode||!Number.isInteger(n)||n<1||n>9999)return;
 panel();
 if(n===stage)return;
 if(airStage){if(dirtySky)sendSky();stopPublic()}
 sector(n);arrival();
 let p=waygate(n),angle=airID*2.399963;
 resetFlight(p.x+round(65*cos(angle)),p.y+round(65*sin(angle)));
 moved=true;homeView(true);
 warp=1;light=.71;mine=theirs=-1e5;resonance=0;
 if(online)startPublic();
 updateSky();alertMe(titleOf(n)+'  ·  '+axis(n),3);
 for(let i=0;i<5;i++)bell(196*2**(i/4),1.2,i*.12)
}
function showArchive(){
 $('journeyInfo').textContent=titleOf(stage)+' · '+axis(stage)+'   /   '+shards+' shards';

 const n=level(),start=(n-1)**2*40,finish=n*n*40;
 $('rank').textContent='Level '+n+' · '+ranks[rankAt(n)];
 $('xp').textContent=experience+(n<99?' / '+finish:'')+' XP';
 $('rankfill').style.width=(n===99?100:100*(experience-start)/(finish-start))+'%';
 $('count').textContent='Relics · '+archive.size+' / 9,999'+(stored?'':' · This flight only');
 let list=$('collection');list.replaceChildren();
 if(!archive.size)list.textContent='Approach a hidden relic to collect it.';
 for(let i of [...archive].reverse().slice(0,40)){
  let a=relic(i),row=document.createElement('div'),tag=document.createElement('span');
  tag.style.color=tint[a.grade];tag.textContent=rarity[a.grade];row.textContent=a.name;
  row.append(tag);list.append(row)
 }
 if(archive.size>40)list.append('Showing your last 40 finds.')
}
function listPilots(){
 let dest=$('contacts');
 let all=[...roster.values()].filter(p=>p.at).sort((a,b)=>(b.at===stage)-(a.at===stage)||a.at-b.at||a.id-b.id);
 let key=visible+stage+all.map(p=>'/'+p.id+'-'+p.at+'-'+nearby.has(p.id)).join('');
 if(key===rosterKey)return;
 rosterKey=key;dest.replaceChildren();
 for(let p of all){
  let b=document.createElement('button');
  b.textContent=pilotName(p.id)+' · '+titleOf(p.at)+(p.at===stage?' · Fly to':' · Locate');
  b.onclick=()=>{if(p.at!==stage){panel();locateWorld(p.at)}else if(nearby.has(p.id))meetPublic(p.id);else b.textContent='Locating pilot…'};
  dest.append(b)
 }
}
$('everyone').onclick=()=>switchPublic(true);
$('alone').onclick=()=>switchPublic(false);
$('node').value=custom;
$('useNode').onclick=()=>{
 let s=$('node').value.trim();
 if(!configureNode(s)){$('nodeNote').textContent='Use a wss:// URL without credentials or parameters.';return}
 custom=s||'__NODE__';saveLocal('node',custom);$('nodeNote').textContent='Node selected';switchPublic(true)
};
