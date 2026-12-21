// SPDX-License-Identifier: MPL-2.0
// The p3 sector number is the row-major address of a square on a torus.
// Centre tile 1 at (0,0) so the four first flights all lead somewhere.
const span=4200,cols=101,rows=99;
const wrap=(v,n)=>mod(v+floor(n/2),n)-floor(n/2);
const tile=(x,y)=>1+mod(x,cols)+cols*mod(y,rows);
const gx=n=>wrap((n-1)%cols,cols),gy=n=>wrap(floor((n-1)/cols),rows);
const adjacent=(x,y)=>tile(gx(stage)+x,gy(stage)+y);
// Seed the five starting worlds, then colour the grid once. Even across
// the two wrap seams, two squares sharing an edge always have distinct life.
const zones=new Int8Array(cols*rows+1).fill(-1);
for(let [i,n] of [1,tile(1,0),tile(0,1),tile(0,-1),tile(-1,0)].entries())zones[n]=i;
const zone=n=>zones[n];
function colourWorlds(){
 let rand=rng(873690+worldOffset);
 for(let n=1;n<=9999;n++){
  if(zone(n)>=0)continue;
  let x=gx(n),y=gy(n),k=floor(rand()*5);
  while(k===zone(tile(x-1,y))||k===zone(tile(x+1,y))||
        k===zone(tile(x,y-1))||k===zone(tile(x,y+1)))k=(k+1)%5;
  zones[n]=k
 }
}
colourWorlds();
const biomes=['Cinder Belt','Glass Reef','Rose Veil','Seed Vault','Violet Drift'];
// A permutation of 22 × 22 × 22 syllables keeps names short and unambiguous.
const firstNames=new Set([1,2,tile(-1,0),tile(0,1),tile(0,-1)]);
const roots='Ae Al Be Cai Ce Da El Fi Ga Ha Io Ji Ka La Mi Ne Or Pa Ri Sa Tu Va'.split(' ');
const mid='ba ce da el fi ga hi is jo ko lu mi na or pi qu ra si ta um vi ya'.split(' ');
const tail='lia ren ras nei ora ona mir ith eth lon ala oni ari eno ena elo ion rin era ais ana eri'.split(' ');
function titleOf(n){
 if(firstNames.has(n))return biomes[zone(n)];
 let i=(n*3571+worldOffset)%10648;
 return roots[i%22]+mid[floor(i/22)%22]+tail[floor(i/484)]
}
const axis=n=>gx(n)+', '+gy(n);
const waygate=n=>{
 let a=n===1?-.34:n*2.39996,r=n===1?790:665+n%8*95;
 return {x:round(cos(a)*r),y:round(sin(a)*r)}
};
const atGate=()=>publicMode&&distance(me,waygate(stage))<94;
const globalPos=()=>[wrap(round(gx(stage)*span+me.x),cols*span),wrap(round(gy(stage)*span+me.y),rows*span)];
let heading=null,lastTap=null,pendingGate=0;
function brakeFlight(){
 pendingGate=0;target=null;heading=null;follow=false;lastTap=null;me.vx=me.vy=0;press=null
}
function steerTo(p){
 pendingGate=0;heading=null;follow=false;press=null;lastTap=null;target={x:p.x,y:p.y}
}
function point(x,y){
 let t=now();
 if(lastTap&&t-lastTap.t<=355&&hypot(x-lastTap.x,y-lastTap.y)<=34){
  heading=lastTap.dir;lastTap=null;target=null;follow=false;pendingGate=0;
  bell(440,.6);return
 }
 if(hitGate(x,y)){openGate();return}
 tracking=0;
 let a=cx+(x-centX)/viewScale,b=cy+(y-centY)/viewScale;
 if(depth>0&&(abs(a/span+gx(stage))>50.5||abs(b/span+gy(stage))>49.5))return;
 let dx=wrap(a-me.x,cols*span),dy=wrap(b-me.y,rows*span);
 let d=hypot(dx,dy);
 if(d*viewScale<10){brakeFlight();return}
 steerTo({x:me.x+dx,y:me.y+dy});
 lastTap={x,y,t,dir:{x:dx/d,y:dy/d}}
}
function crossTile(){
 let dx=floor((me.x+2100)/span),dy=floor((me.y+2100)/span);
 if(!dx&&!dy)return;
 let n=adjacent(dx,dy),u=dx*span,v=dy*span;
 if(airStage){if(dirtySky)sendSky();stopPublic()}
 if(follow){follow=false;target=null}
 for(let p of [me,...me.trail,...shots,target,wisp])if(p){p.x-=u;p.y-=v}
 if(depth>0){u=(gx(n)-gx(stage))*span;v=(gy(n)-gy(stage))*span}
 cx-=u;cy-=v;panX-=u;panY-=v;
 let wide=map;
 sector(n);map=wide;mine=theirs=-1e5;resonance=pendingGate=0;
 if(isPublic())startPublic();
 alertMe(titleOf(n)+'  ·  '+axis(n),2);
 bell(293,.95);bell(440,1.2,.19)
}
const courseEnd=n=>({x:(gx(n)-gx(stage))*span,y:(gy(n)-gy(stage))*span});
const gateCode=n=>String(n).padStart(4,'0');
function hitGate(x,y){
 let p=waygate(stage),u=sx(p.x),v=sy(p.y);
 return publicMode&&viewScale*span>=132&&!edge(u,v)&&hypot(u-x,v-y)<max(24,57*gateSize())
}
function openGate(){
 if(!publicMode)return;
 brakeFlight();panel('gate');
 $('gateTitle').textContent=titleOf(stage);
 $('gateCode').textContent=gateCode(stage);
 $('gateDest').value='';$('gateError').textContent='';
 $('gateNote').textContent='Share this code. Choose Wait here to fly to this gate.';
 $('copyGate').textContent='Copy code'
}
function travel(n){
 if(!publicMode||visible!=='gate')return;
 panel();homeView();
 if(n&&atGate()){jump(n);return}
 steerTo(waygate(stage));pendingGate=n;
 if(n)alertMe('Approaching gate · Tap to cancel',2)
}
$('moor').onclick=()=>travel(0);
$('copyGate').onclick=async()=>{
 try{await navigator.clipboard.writeText(gateCode(stage));$('copyGate').textContent='Copied'}
 catch{$('gateNote').textContent='Tell your friend the four digits above.'}
};
$('gateForm').onsubmit=e=>{
 e.preventDefault();
 let value=$('gateDest').value.trim(),n=Number(value);
 if(!/^[0-9]{4}$/.test(value)||!n||n===stage){
  $('gateError').textContent=n===stage?'You are already here.':'Enter a gate code from 0001 to 9999.';return
 }
 travel(n)
};
function gateSize(){return cl(viewScale,.28,1.65)}
function drawGate(){
 let p=waygate(stage),x=sx(p.x),y=sy(p.y),z=gateSize();
 if(edge(x,y,-115)||span*viewScale<132)return;
 local(x,y,0,z);
 flare(0,0,108,ice,.62);
 arc(0,0,41,'#030e19',ice+'8a',1.5);
 // The rotating, lacy rim is the fingerprint of this particular address.
 let t=reduced?0:age*.15,f=4+stage%9,m=7+floor(stage/9)%13;
 c.beginPath();
 for(let j=0;j<=232;j++){
  let a=j*T/232,r=50+7*cos(f*a+t)+4*cos(m*a-t+stage);
  c.lineTo(r*cos(a+t),r*sin(a+t))
 }
 c.strokeStyle=ice;c.lineWidth=1.55;c.stroke();
 for(let j=0;j<5;j++){
  let a=j*2.4+t*(j%2?1:-1);
  arc(0,0,24+j*3,null,j%2?ice:white,1.7,a,a+1.55)
 }
 for(let j=0;j<32;j++){
  let a=j*61.3+t*2,r=57+21*sin(j*stage+t*3);
  arc(r*cos(a),r*sin(a),1.5,ice)
 }
 glitter(c,0,0,18,ice);done();
 if(z<.46)arc(x,y,15,null,ice+'96',1.3);
 label('GATE',x,y+max(25,z*81),11,ice,'center',600,true)
}
function drawSpace(){
 if(mapMix<.8){
  c.save();c.fillStyle='#738398';c.globalAlpha=.36*(1-mapMix);
  for(let i=0;i<66;i++){
   let x=mod(i*987.73-(gx(stage)*span+cx)*viewScale,W),y=mod(i*i*13.73-(gy(stage)*span+cy)*viewScale,H);
   c.fillRect(x,y,1,1)
  }
  c.restore()
 }
 if(heading&&mapMix<.5){
  local(sx(me.x),sy(me.y),atan2(heading.y,heading.x));
  let d=37+(reduced?0:mod(age*9,9));
  path([d,-4,d+5,0,d,4],null,ice+'ac',1.6);done()
 }
}
