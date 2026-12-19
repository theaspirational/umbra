// SPDX-License-Identifier: MPL-2.0
// Consecutive sectors share an orbit. Their five biomes use the original sky cycle.
const colors=['#fdb65f','#75e6ff','#fc90bf','#8af8bc','#b5a0ff'];
const rarity=['Звичайний','Незвичайний','Рідкісний','Епічний','Легендарний'];
const tint=['#d5e3f5','#79ffac','#59dcff','#db99ff','#ffbc56'],points=[20,35,60,110,240];
const ranks=['Шукач','Мандрівник','Картограф','Навігатор','Зореплавець'];
const archive=new Set,flights=new Map;
let experience=0,stored=true,scanUntil=0,artifact,selected=1,ring=0,rosterKey='',chartKey='';
const level=()=>min(99,1+floor(sqrt(experience/40)));
const rankAt=n=>min(4,floor(n/2));
function relic(n){
 let roll=rng(0x94af311^Math.imul(n,0x267792bf)),u=roll();
 let grade=u<.01?4:u<.055?3:u<.2?2:u<.46?1:0;
 const word=['Відлуння','Зерно','Осереддя','Спектр','Ключ','Око','Лінза','Осколок'][floor(roll()*8)];
 const sky=['припливу','проміння','світанку','туману','орбіти','вічності','наднової','мороку'][floor(roll()*8)];
 let a=roll()*T,r=n===1?410:530+roll()*900;
 let lights=beacons(n);
 for(let tries=0;tries<8&&lights.some(b=>hypot(r*cos(a)-b.x,r*sin(a)-b.y)<118);tries++)a+=T/8;
 return {x:round(r*cos(a)),y:round(r*sin(a)),grade,name:word+' '+sky+' · '+series(n),n}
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
 alertMe('Артефакт · '+meters(distance(artifact,me))+' · летіть до ⬡',3)
}
function salvage(){
 if(!artifact||artifact.n!==stage||age>=scanUntil||archive.has(stage)||distance(me,artifact)>48)return;
 let prior=level();restoreArchive();if(!remember(stage))return;
 stored=saveLocal('relics',JSON.stringify([...archive]));
 let g=artifact.grade;
 scanUntil=0;light=.58;ping(artifact,tint[g],true);
 for(let i=0;i<4;i++)bell(330*2**(i/3),1,.12*i);
 alertMe((prior<level()?'Рівень '+level()+' · ':'')+rarity[g]+' · +'+points[g]+' XP',4);
 if(visible==='atlas')showArchive()
}
function findable(){return age<scanUntil&&artifact?.n===stage&&!archive.has(stage)}
function drawRelic(){
 if(!findable())return;
 let p=artifact,x=sx(p.x),y=sy(p.y),col=tint[p.grade];
 if(edge(x,y,46)){guide(p,col,'⬡ '+meters(distance(p,me)));return}
 local(x,y,age*.75,mapMix>.5?.52:1);
 flare(0,0,72,col,.88);
 for(let i=0;i<6;i++){
  path([0,-22,19,-11],null,col,1.7);
  path([0,-17,8,-6,0,0],i%2?col:white);c.rotate(T/6)
 }
 done();
 if(mapMix<.5)label('⬡  '+Math.ceil(scanUntil-age)+' с',x,y+38,12,col,'center',700)
}
function arrival(){
 let a=airID*2.399963;
 resetFlight(round(118*cos(a)),round(118*sin(a)));me.a=-.58;me.energy=1;me.cd=0;shots=[];scanUntil=0
}
function jump(n){
 if(!publicMode||!Number.isInteger(n)||n<1||n>9999)return;
 panel();
 if(n===stage)return;
 flights.set(stage,bits);
 sector(n);arrival();bits=flights.get(n)||0;gate=bits===31;
 warp=1;light=.71;mine=theirs=-1e5;resonance=0;
 if(online)startPublic();
 updateSky();alertMe(series(n)+'  /  '+names[(n-1)%5],3);
 for(let i=0;i<5;i++)bell(196*2**(i/4),1.2,i*.12)
}
function showArchive(){
 const n=level(),start=(n-1)**2*40,finish=n*n*40;
 $('rank').textContent='Рівень '+n+' · '+ranks[rankAt(n)];
 $('xp').textContent=experience+(n<99?' / '+finish:'')+' XP';
 $('rankfill').style.width=(n===99?100:100*(experience-start)/(finish-start))+'%';
 $('count').textContent='Артефакти · '+archive.size+' / 9 999'+(stored?'':' · лише цей політ');
 let list=$('collection');list.replaceChildren();
 if(!archive.size)list.textContent='Подайте сигнал у польоті й торкніться позначки ⬡.';
 for(let i of [...archive].reverse().slice(0,40)){
  let a=relic(i),row=document.createElement('div'),tag=document.createElement('span');
  tag.style.color=tint[a.grade];tag.textContent=rarity[a.grade];row.textContent=a.name;
  row.append(tag);list.append(row)
 }
 if(archive.size>40)list.append('Показано останні 40 знахідок.')
}
const coords=[[.145,.48],[.35,.215],[.565,.47],[.825,.265],[.76,.765]];
function drawChart(){
 let b=$('spiral').getContext('2d'),r=rng(99303+ring);
 b.setTransform(2,0,0,2,0,0);b.fillStyle='#040917';b.fillRect(0,0,480,250);
 function haze(x,y,size,col){
  let g=b.createRadialGradient(x,y,0,x,y,size);g.addColorStop(0,col);g.addColorStop(1,col.slice(0,7)+'00');
  b.fillStyle=g;b.fillRect(x-size,y-size,size*2,size*2)
 }
 haze(235,118,220,'#214b8c96');haze(100,192,133,'#64208353');
 b.save();b.translate(215,143);b.rotate(-.27);b.scale(1,.57);b.globalCompositeOperation='lighter';
 for(let i=0;i<4800;i++){
  let d=273*r()**1.6,a=i%3*T/3+d*.019+(r()-.5)*1.06+r()*.28;
  let x=cos(a)*d,y=sin(a)*d,size=.3+r()**5*1.35;
  b.fillStyle=i%4?'#98c9ff':'#ffdbbd';b.globalAlpha=r()*.67;b.fillRect(x,y,size,size*1.25)
 }
 b.globalAlpha=1;haze(0,0,55,'#ffb76cb5');haze(0,0,21,'#fff5cfef');b.restore();
 let spots=$('stars');spots.replaceChildren();
 b.setLineDash([3,5]);b.strokeStyle='#aedcf463';b.beginPath();
 for(let [i,[u,v]] of coords.entries())if(ring*5+i<9999)b.lineTo(u*480,v*250);
 b.stroke();b.setLineDash([]);
 for(let [i,[u,v]] of coords.entries()){
  let n=ring*5+i+1;if(n>9999)continue;
  let x=u*480,y=v*250,col=colors[i],size=selected===n?17:12;
  const circle=(radius,color,fill)=>{b.beginPath();b.arc(x,y,radius,0,T);if(fill){b.fillStyle=color;b.fill()}else{b.strokeStyle=color;b.stroke()}};
  haze(x,y,42,col+'81');
  let g=b.createRadialGradient(x-size*.46,y-size*.45,1,x,y,size);
  g.addColorStop(0,'#fffbe8');g.addColorStop(.32,col);g.addColorStop(.91,'#09152b');g.addColorStop(1,col);
  circle(size,g,true);circle(size+6,n===stage?ice:col+'85',false);
  b.save();b.translate(x,y);b.rotate(-.4);b.beginPath();b.ellipse(0,0,size*1.8,size*.4,0,-.53,PI+.53);b.strokeStyle=col;b.lineWidth=1.6;b.stroke();b.restore();
  if([...roster.values()].some(p=>p.at===n)){haze(x+18,y-17,12,'#ff6699ee');b.fillStyle=pink;b.fillRect(x+15,y-20,6,6)}
  let button=document.createElement('button');button.textContent=(stage===n?'◆ ':'')+series(n)+(archive.has(n)?' ✓':'');
  button.style.left=u*100+'%';button.style.top=v*100+'%';button.className=n===selected?'chosen':'';
  button.title=names[i];button.setAttribute('aria-label',names[i]+' · '+n);
  button.onclick=()=>{selected=n;refreshAtlas()};spots.append(button)
 }
}
function refreshAtlas(){
 let count=[...roster.values()].filter(p=>p.at===selected).length;
 $('ringname').textContent='КІЛЬЦЕ '+series(ring+1)+' / 2000';$('ring').value=ring;
 $('prev').disabled=ring===0;$('next').disabled=ring===1999;
 $('dest').textContent=series(selected)+' · '+names[(selected-1)%5];
 $('population').textContent=(archive.has(selected)?'Знахідку зібрано':'Артефакт не знайдено')+(count?' · пілотів '+count:'');
 $('jump').disabled=!publicMode&&selected!==stage;
 $('jump').textContent=selected===stage?'У політ':'Стрибок';
 $('mapnote').textContent=publicMode?publicStatus()+' · '+pilotName(airID)+' · '+(archive.has(stage)?'Дослідіть інший сектор.':'Сигнал відкриває артефакт.'):'У приватній кімнаті переходьте крізь браму разом.';
 let k=[ring,stage,selected,archive.size,...new Set([...roster.values()].map(p=>p.at).filter(i=>floor((i-1)/5)===ring))].join(',');
 if(chartKey!==k){chartKey=k;drawChart()}
}
function changeRing(n){
 ring=cl(n,0,1999);selected=min(9999,ring*5+1+(selected-1)%5);refreshAtlas()
}
function listPilots(){
 let dest=visible==='crew'?$('contacts'):$('traffic');
 let all=[...roster.values()].filter(p=>p.at).sort((a,b)=>(b.at===stage)-(a.at===stage)||a.at-b.at||a.id-b.id);
 let key=visible+stage+all.map(p=>'/'+p.id+'-'+p.at+'-'+nearby.has(p.id)).join('');
 if(key===rosterKey)return;
 rosterKey=key;dest.replaceChildren();
 for(let p of all){
  let b=document.createElement('button');
  b.textContent=pilotName(p.id)+' · '+series(p.at)+(p.at===stage?' · летіти поруч':' · стрибок');
  b.onclick=()=>{if(p.at!==stage)jump(p.at);else if(nearby.has(p.id))meetPublic(p.id);else b.textContent='Чекаємо на координати…'};
  dest.append(b)
 }
}
$('prev').onclick=()=>changeRing(ring-1);$('next').onclick=()=>changeRing(ring+1);
$('ring').oninput=()=>changeRing(+$('ring').value);
$('jump').onclick=()=>selected===stage?panel():jump(selected);
$('everyone').onclick=()=>switchPublic(true);
$('alone').onclick=()=>switchPublic(false);
$('node').value=custom;
$('useNode').onclick=()=>{
 let s=$('node').value.trim();
 if(!configureNode(s)){$('nodeNote').textContent='Потрібна адреса wss:// без пароля та параметрів.';return}
 custom=s||'__NODE__';saveLocal('node',custom);$('nodeNote').textContent='Застосовано';switchPublic(true)
};
