// SPDX-License-Identifier: MPL-2.0
// A square's number is its row-major address on a wrapped grid, 1 at (0,0).
// The playable system is the disc inside it: poor and calm at the rim, rich and risky toward its sun.
const span=4200,cols=19,rows=19,rim=8.6;
const inside=n=>hypot(gx(n),gy(n))<=rim;
const deepAt=(x,y)=>cl(1-hypot(gx(stage)+x/span,gy(stage)+y/span)/rim,0,1),deepOf=n=>cl(1-hypot(gx(n),gy(n))/rim,0,1);
const rings=['Quiet Rim','Middle Ring','Sun Ring'],ringOf=d=>d<.34?0:d<.68?1:2;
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
 for(let n=1;n<=cols*rows;n++){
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
 if(n===1)return'The Sun';
 if(firstNames.has(n))return biomes[zone(n)];
 let i=(n*3571+worldOffset)%10648;
 return roots[i%22]+mid[floor(i/22)%22]+tail[floor(i/484)]
}
const axis=n=>gx(n)+', '+gy(n);
const waygate=n=>{
 if(n===1)return{x:0,y:1e6}; // the sun has no gate
 let a=n*2.39996,r=665+n%8*95;
 return {x:round(cos(a)*r),y:round(sin(a)*r)}
};
const atGate=()=>distance(me,waygate(stage))<94;
let heading=null,lastTap=null,pendingGate=0;
function brakeFlight(){
 pendingGate=0;target=null;heading=null;lastTap=null;me.vx=me.vy=0
}
function steerTo(p){
 homing=pendingGate=0;heading=null;lastTap=null;target={x:p.x,y:p.y}
}
function point(x,y){
 let t=now();
 if(lastTap&&t-lastTap.t<=355&&hypot(x-lastTap.x,y-lastTap.y)<=34){
  heading=lastTap.dir;lastTap=null;target=null;pendingGate=0;
  bell(440,.6);return
 }
 if(hitGate(x,y)){openGate();return}
 let a=cx+(x-centX)/viewScale,b=cy+(y-centY)/viewScale;
 let dx=a-me.x,dy=b-me.y;
 let d=hypot(dx,dy);
 if(d*viewScale<10){brakeFlight();return}
 steerTo({x:me.x+dx,y:me.y+dy});
 lastTap={x,y,t,dir:{x:dx/d,y:dy/d}}
}
function crossTile(){
 let dx=floor((me.x+2100)/span),dy=floor((me.y+2100)/span);
 if(!dx&&!dy)return;
 let n=adjacent(dx,dy),u=dx*span,v=dy*span;
 for(let p of [me,...me.trail,...shots,...track,...rays,...hunters,...hunters.flatMap(h=>h.trail),target,wisp])if(p){p.x-=u;p.y-=v}
 if(depth>0){u=(gx(n)-gx(stage))*span;v=(gy(n)-gy(stage))*span}
 cx-=u;cy-=v;panX-=u;panY-=v;
 let wide=map;
 sector(n);map=wide;pendingGate=0;
 if(ringOf(deepAt(me.x,me.y))===ringNow&&!hunters.length)alertMe(titleOf(n),2);
 bell(293,.95);bell(440,1.2,.19)
}
const courseEnd=n=>({x:(gx(n)-gx(stage))*span,y:(gy(n)-gy(stage))*span});
const gateCode=n=>String(n).padStart(4,'0');
function hitGate(x,y){
 let p=waygate(stage),u=sx(p.x),v=sy(p.y);
 return viewScale*span>=132&&!edge(u,v)&&hypot(u-x,v-y)<max(24,57*gateSize())
}
function openGate(){
 brakeFlight();
 if(cargo){alertMe('Gates stay shut while you carry light',3);bell(165,.4);return}
 panel('gate');
 $('gateTitle').textContent=titleOf(stage);
 $('gateCode').textContent=gateCode(stage);
 $('gateDest').value='';$('gateError').textContent='';
 $('gateNote').textContent='Every square has a gate with its own number. You can pass only while you carry nothing.';
 $('copyGate').textContent='Copy code'
}
function travel(n){
 if(visible!=='gate')return;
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
 if(!/^[0-9]{4}$/.test(value)||!n||n===stage||n>cols*rows||!inside(n)||n===1||burn(hypot(gx(n),gy(n))/rim)){
  $('gateError').textContent=n===stage?'You are already here.':n>1&&n<=cols*rows&&inside(n)?'Too hot there for your armour.':'There is no such gate.';return
 }
 travel(n)
};
function gateSize(){return cl(viewScale,.28,1.65)}
function drawGate(){
 if(span*viewScale>=132)eachWorld(115,gateOf)
}
function gateOf(n,ox,oy){
 if(n!==stage&&viewScale<scale*.5)return;
 let p=waygate(n),x=sx(p.x+ox),y=sy(p.y+oy),z=gateSize();
 if(edge(x,y,-115))return;
 local(x,y,0,z);
 flare(0,0,108,ice,.62);
 arc(0,0,41,'#030e19',ice+'8a',1.5);
 // The rotating, lacy rim is the fingerprint of this particular address.
 let t=reduced?0:age*.15,f=4+n%9,m=7+floor(n/9)%13;
 c.beginPath();
 for(let j=0;j<=232;j++){
  let a=j*T/232,r=50+7*cos(f*a+t)+4*cos(m*a-t+n);
  c.lineTo(r*cos(a+t),r*sin(a+t))
 }
 c.strokeStyle=ice;c.lineWidth=1.55;c.stroke();
 for(let j=0;j<5;j++){
  let a=j*2.4+t*(j%2?1:-1);
  arc(0,0,24+j*3,null,j%2?ice:white,1.7,a,a+1.55)
 }
 for(let j=0;j<32;j++){
  let a=j*61.3+t*2,r=57+21*sin(j*n+t*3);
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
