// SPDX-License-Identifier: MPL-2.0
// Preserve p3 numbers while presenting a navigable grid.
const rarity=['Common','Uncommon','Rare','Epic','Legendary'];
const tint=['#d5e3f5','#79ffac','#59dcff','#db99ff','#ffbc56'],points=[20,35,60,110,240];
const ranks=['Seeker','Voyager','Cartographer','Navigator','Starfarer'];
const archive=new Set;
let experience=0,stored=true,scanUntil=0,artifact,selected=1,rosterKey='',chartKey='';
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
function scan(){
 if(!artifact||artifact.n!==stage)artifact=relic(stage);
 if(archive.has(stage))return;
 scanUntil=age+12+min(level(),18);
 alertMe('Relic · '+meters(distance(artifact,me))+' · Tap Relic',3)
}
function salvage(){
 if(!artifact||artifact.n!==stage||age>=scanUntil||archive.has(stage)||distance(me,artifact)>48)return;
 let prior=level();restoreArchive();if(!remember(stage))return;
 stored=saveLocal('relics',JSON.stringify([...archive]));
 let g=artifact.grade;
 scanUntil=0;light=.58;ping(artifact,tint[g],true);
 for(let i=0;i<4;i++)bell(330*2**(i/3),1,.12*i);
 alertMe((prior<level()?'Level '+level()+' · ':'')+rarity[g]+' · +'+points[g]+' XP',4);
 if(visible==='atlas')showArchive()
}
function findable(){return age<scanUntil&&artifact?.n===stage&&!archive.has(stage)}
function drawRelic(){
 if(!findable())return;
 let p=artifact,x=sx(p.x),y=sy(p.y),col=tint[p.grade];
 if(edge(x,y,46)){guide(p,col,meters(distance(p,me)));return}
 local(x,y,reduced?0:age*.75,mapMix>.5?.52:1);
 flare(0,0,72,col,.88);
 for(let i=0;i<6;i++){
  path([0,-22,19,-11],null,col,1.7);
  path([0,-17,8,-6,0,0],i%2?col:white);c.rotate(T/6)
 }
 done();
 if(mapMix<.5)label('⬡  '+Math.ceil(scanUntil-age)+'s',x,y+38,12,col,'center',700)
}
function arrival(){
 let a=airID*2.399963;
 resetFlight(round(118*cos(a)),round(118*sin(a)));me.a=-.58;me.energy=1;me.cd=0;shots=[];scanUntil=0
}
function jump(n){
 if(!publicMode||!Number.isInteger(n)||n<1||n>9999)return;
 panel();
 if(n===stage)return;
 if(airStage){if(dirtySky)sendSky();stopPublic()}
 sector(n);arrival();
 warp=1;light=.71;mine=theirs=-1e5;resonance=0;
 if(online)startPublic();
 updateSky();alertMe(titleOf(n)+'  ·  '+axis(n),3);
 for(let i=0;i<5;i++)bell(196*2**(i/4),1.2,i*.12)
}
function showArchive(){
 const n=level(),start=(n-1)**2*40,finish=n*n*40;
 $('rank').textContent='Level '+n+' · '+ranks[rankAt(n)];
 $('xp').textContent=experience+(n<99?' / '+finish:'')+' XP';
 $('rankfill').style.width=(n===99?100:100*(experience-start)/(finish-start))+'%';
 $('count').textContent='Relics · '+archive.size+' / 9,999'+(stored?'':' · This flight only');
 let list=$('collection');list.replaceChildren();
 if(!archive.size)list.textContent='Scan, then tap Relic to collect it.';
 for(let i of [...archive].reverse().slice(0,40)){
  let a=relic(i),row=document.createElement('div'),tag=document.createElement('span');
  tag.style.color=tint[a.grade];tag.textContent=rarity[a.grade];row.textContent=a.name;
  row.append(tag);list.append(row)
 }
 if(archive.size>40)list.append('Showing your last 40 finds.')
}
let chartX=0,chartY=0,overview=false,dragMap;
function focusTile(n){
 selected=n;chartX=gx(n);chartY=gy(n);overview=false;chartKey=''
}
function sigil(b,k,x,y,col){
 b.save();b.translate(x,y);b.lineWidth=1.45;b.strokeStyle=col;b.fillStyle=col+'2a';
 if(k===0){
  b.beginPath();b.moveTo(-10,-2);b.lineTo(-4,-9);b.lineTo(7,-6);b.lineTo(10,2);b.lineTo(2,9);b.lineTo(-7,6);b.closePath();b.fill();b.stroke();
  b.beginPath();b.moveTo(-4,-9);b.lineTo(1,-1);b.lineTo(-3,1);b.lineTo(2,9);b.stroke()
 }else if(k===1){
  b.beginPath();b.arc(0,0,9,PI,T);b.closePath();b.fill();b.stroke();
  for(let i=-1;i<2;i++){b.beginPath();b.moveTo(i*5,0);b.quadraticCurveTo(i*5+4,4,i*5,9);b.stroke()}
 }else{
  let n=k===2?6:3;
  for(let j=0;j<n;j++){
   b.beginPath();b.ellipse(0,k===4?0:-5,k===4?11:3.5,k===4?4:6,0,0,T);b.fill();b.stroke();b.rotate((k===4?PI:T)/n)
  }
 }
 b.restore()
}
function drawChart(){
 let b=$('spiral').getContext('2d'),at=new Set([...roster.values()].map(p=>p.at));
 b.setTransform(2,0,0,2,0,0);b.fillStyle='#030608';b.fillRect(0,0,490,350);
 b.textAlign='center';b.textBaseline='middle';
 if(overview){
  for(let i=1;i<=9999;i++){
   let x=245+gx(i)*3.4,y=175+gy(i)*3.4;
   b.fillStyle=at.has(i)?pink:lights[zone(i)]+(skies.has(i)?'ff':'4c');
   b.fillRect(x-1.45,y-1.45,2.9,2.9)
  }
  for(let n of [stage,selected]){
   b.strokeStyle=n===stage?ice:white;b.lineWidth=2;
   b.strokeRect(240+gx(n)*3.4,170+gy(n)*3.4,10,10)
  }
  return
 }
 for(let j=-2;j<=2;j++)for(let i=-3;i<=3;i++){
  let n=tile(chartX+i,chartY+j),x=245+i*70,y=175+j*70,k=zone(n),col=lights[k];
  b.fillStyle=col+(n===selected?'2f':skies.has(n)?'20':'0d');b.fillRect(x-34,y-34,68,68);
  b.strokeStyle=n===selected?white:n===stage?ice:col+'34';
  b.lineWidth=n===selected?2:1;b.strokeRect(x-33,y-33,66,66);
  let r=rng(n*7981);
  for(let l=0;l<11;l++){
   b.fillStyle=col+'55';b.fillRect(x-29+58*r(),y-29+58*r(),1.5,1.5)
  }
  sigil(b,k,x,y-10,col);
  b.font='bold 14px ui-monospace,DejaVu Sans Mono,monospace';b.fillStyle='#e4ecef';b.fillText(gx(n)+','+gy(n),x,y+16,60);
  if(at.has(n)){b.fillStyle=pink;b.beginPath();b.arc(x+23,y-23,4,0,T);b.fill()}
  if(n===stage){
   b.fillStyle=ice;b.beginPath();b.arc(x+me.x/80,y+me.y/80,3,0,T);b.fill();
   b.strokeStyle=ice;b.beginPath();b.arc(x+me.x/80,y+me.y/80,7,0,T);b.stroke()
  }
 }
}
function refreshAtlas(){
 let count=[...roster.values()].filter(p=>p.at===selected).length;
 $('ringname').textContent=overview?'101 × 99':axis(selected);
 $('zoom').textContent=overview?'Local':'All';
 $('dest').textContent=series(selected)+' · '+titleOf(selected);
 $('population').textContent=(archive.has(selected)?'Relic found':'Relic hidden')+(count?' · Pilots '+count:'')+' · ✦ '+(litCount.get(selected)||0);
 $('jump').disabled=!publicMode&&selected!==stage;
 $('jump').textContent=selected===stage?'Resume':atGate()?'Teleport':'Fly';
 let note='Drag to explore · Pick a tile to fly. Reach a gate to teleport.';
 if(atGate())note='Gate linked · Select a tile to teleport.';
 else if(selected!==stage){
  let q=courseEnd(selected),d=distance(q,me);
  note=(d/1000).toFixed(1)+' km · '+(d<14880?Math.ceil(d/248)+' s':Math.ceil(d/14880)+' min')+' by flight · Use a gate to teleport.'
 }
 $('mapnote').textContent=publicMode?note:'Private flight · Light five beacons to travel together.';
 let k=[chartX,chartY,overview,selected,stage,skies.size,...new Set([...roster.values()].map(p=>p.at))].join(',');
 if(chartKey!==k){chartKey=k;drawChart()}
}
const chart=$('spiral');
function chartPoint(e){
 let q=chart.getBoundingClientRect();
 return [(e.clientX-q.left)*490/q.width-245,(e.clientY-q.top)*350/q.height-175]
}
chart.onpointerdown=e=>{
 if(e.button!==0)return;
 chart.setPointerCapture(e.pointerId);
 dragMap={id:e.pointerId,p:chartPoint(e),x:chartX,y:chartY}
};
chart.onpointermove=e=>{
 let d=dragMap;
 if(!d||d.id!==e.pointerId||overview)return;
 let [x,y]=chartPoint(e),u=round((d.p[0]-x)/70),v=round((d.p[1]-y)/70);
 if(u||v)d.moved=true;
 if(d.moved){chartX=wrap(d.x+u,cols);chartY=wrap(d.y+v,rows);refreshAtlas()}
};
chart.onpointerup=e=>{
 let d=dragMap;if(!d||d.id!==e.pointerId)return;
 dragMap=null;if(d.moved)return;
 let [x,y]=chartPoint(e);
 if(overview){
  if(abs(x)>171.7||abs(y)>168.3)return;
  focusTile(tile(round(x/3.4),round(y/3.4)))
 }else selected=tile(chartX+round(cl(x,-244,244)/70),chartY+round(cl(y,-174,174)/70));
 refreshAtlas()
};
chart.onpointercancel=()=>dragMap=null;
chart.onkeydown=e=>{
 let i=['ArrowUp','ArrowRight','ArrowDown','ArrowLeft'].indexOf(e.key);
 if(i<0)return;
 e.preventDefault();focusTile(tile(gx(selected)+[0,1,0,-1][i],gy(selected)+[-1,0,1,0][i]));refreshAtlas()
};
$('centerSky').onclick=()=>{focusTile(stage);refreshAtlas()};
$('zoom').onclick=()=>{overview=!overview;refreshAtlas()};
$('jump').onclick=()=>selected===stage?panel():routeTo(selected);
function listPilots(){
 let dest=visible==='crew'?$('contacts'):$('traffic');
 let all=[...roster.values()].filter(p=>p.at).sort((a,b)=>(b.at===stage)-(a.at===stage)||a.at-b.at||a.id-b.id);
 let key=visible+stage+all.map(p=>'/'+p.id+'-'+p.at+'-'+nearby.has(p.id)).join('');
 if(key===rosterKey)return;
 rosterKey=key;dest.replaceChildren();
 for(let p of all){
  let b=document.createElement('button');
  b.textContent=pilotName(p.id)+' · '+series(p.at)+(p.at===stage?' · Fly to':' · Locate');
  b.onclick=()=>{if(p.at!==stage){panel('atlas');focusTile(p.at);refreshAtlas()}else if(nearby.has(p.id))meetPublic(p.id);else b.textContent='Locating pilot…'};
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
