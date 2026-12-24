// SPDX-License-Identifier: MPL-2.0
// One hidden relic per square, and the record of those already found.
const tint=['#d5e3f5','#79ffac','#59dcff','#db99ff','#ffbc56'];
const graded=g=>law.relic.find(r=>r.grade===g)||law.relic[0];
const ranks=['Seeker','Voyager','Cartographer','Navigator','Starfarer'];
const archive=new Set;
let experience=0,stored=true,artifact;
const level=()=>min(law.levels[0].most,1+floor(sqrt(experience/law.levels[0].points)));
const rankAt=n=>min(4,floor(n/2));
function relic(n){
 let roll=rng(0x94af311^Math.imul(n,0x267792bf)),u=roll();
 let grade=[...law.relic].sort((a,b)=>a.below-b.below).find(r=>u<r.below)?.grade||0;
 const word=['Echo','Seed','Core','Spectrum','Key','Eye','Lens','Shard'][floor(roll()*8)];
 const sky=['Tides','Light','Dawn','Mist','Orbit','Eternity','Nova','Night'][floor(roll()*8)];
 let a=roll()*T,r=n===1?410:530+roll()*900;
 return {x:round(r*cos(a)),y:round(r*sin(a)),grade,name:word+' of '+sky+' · '+series(n),n}
}
function remember(n){
 if(!Number.isInteger(n)||n<1||n>9999||archive.has(n))return false;
 archive.add(n);experience+=graded(relic(n).grade).points;return true
}
function restoreArchive(){
 try{for(let n of JSON.parse(readLocal('relics')||'[]'))remember(n)}catch{}
}
restoreArchive();
addEventListener('storage',e=>{if(e.key===root+'relics')restoreArchive()});
function salvage(){
 if(!artifact||artifact.n!==stage)artifact=relic(stage);
 if(archive.has(stage)||distance(me,artifact)>48)return;
 let prior=level();restoreArchive();if(!remember(stage))return;stir(stage);
 stored=saveLocal('relics',JSON.stringify([...archive]));
 let g=artifact.grade;
 light=.28;ping(artifact,tint[g]);
 for(let i=0;i<4;i++)bell(330*2**(i/3),1,.12*i);
 alertMe((prior<level()?'Level '+level()+' · ':'')+graded(g).name+' · +'+graded(g).points+' XP',4);
 if(visible==='journey')showArchive()
}
function findable(){return artifact?.n===stage&&!archive.has(stage)&&distance(me,artifact)<330}
function drawRelic(){
 if(!findable())return;
 let p=artifact,x=sx(p.x),y=sy(p.y),col=tint[p.grade];
 if(edge(x,y,-22))return;
 c.save();c.globalAlpha=near(150,330);local(x,y,reduced?0:age*.75,1-.48*mapMix);
 flare(0,0,72,col,.88);
 for(let i=0;i<6;i++){
  path([0,-22,19,-11],null,col,1.7);
  path([0,-17,8,-6,0,0],i%2?col:white);c.rotate(T/6)
 }
 done();c.restore()
}
function jump(n){
 if(n===stage||n===1)return;
 panel();
 let p=waygate(n),angle=pilotID*2.399963;
 sector(n);resetFlight(p.x+round(65*cos(angle)),p.y+round(65*sin(angle)));
 me.a=-.58;me.energy=1;shots=[];moved=true;homeView(true);light=.71;
 alertMe(titleOf(n)+'  ·  '+axis(n),3);
 for(let i=0;i<5;i++)bell(196*2**(i/4),1.2,i*.12)
}
function showArchive(){
 $('journeyInfo').textContent=titleOf(stage)+' · '+axis(stage)+'   /   '+shards+' light at home';
 const n=level(),start=(n-1)**2*law.levels[0].points,finish=n*n*law.levels[0].points;
 $('rank').textContent='Level '+n+' · '+ranks[rankAt(n)];
 $('xp').textContent=experience+(n<law.levels[0].most?' / '+finish:'')+' XP';
 $('rankfill').style.width=(n===law.levels[0].most?100:100*(experience-start)/(finish-start))+'%';
 $('count').textContent='Relics · '+archive.size+(stored?'':' · This flight only');
 let list=$('collection');list.replaceChildren();
 if(!archive.size)list.textContent='Approach a hidden relic to collect it.';
 for(let i of [...archive].reverse().slice(0,40)){
  let a=relic(i),row=document.createElement('div'),tag=document.createElement('span');
  tag.style.color=tint[a.grade];tag.textContent=graded(a.grade).name;row.textContent=a.name;
  row.append(tag);list.append(row)
 }
 if(archive.size>40)list.append('Showing your last 40 finds.')
}
