// SPDX-License-Identifier: MPL-2.0
// One bounded cache includes the next square so its rocks do not pop into view.
const belts=new Map;
let shards=max(0,min(1e9,parseInt(readLocal('shards'))||0)),harvested=0,recentHit=null,beam=null,nextFire=0;
const drops=[],sparks=[];
function belt(n){
 let list=belts.get(n);
 if(list)return list;
 if(belts.size>=24)belts.delete(belts.keys().next().value);
 let r=rng(Math.imul(n+71,2230291)),portal=waygate(n);
 list=[];
 function add(x,y,radius){
  let cap=3+floor((radius-25)/11);
  list.push({n,x,y,r:radius,i:list.length+1,cap,hp:cap,spin:r()-.5,angle:r()*T,reset:0,flash:0})
 }
 if(zone(n)===0){
  add(157,-64,39);add(-174,99,48);add(71,254,32);add(-110,-252,54)
 }
 for(let i=0;i<144;i++){
  let x=-2100+(i%12+.22+r()*.56)*350,y=-2100+(floor(i/12)+.22+r()*.56)*350;
  if(hypot(x,y)<316||hypot(x-portal.x,y-portal.y)<145)continue;
  add(x,y,25+r()*37)
 }
 belts.set(n,list);return list
}
function chip(p,hp,self){
 if(!p||hp>=p.hp||hp<0)return;
 p.hp=hp;p.flash=age+.115;
 if(self){recentHit={p,until:age+(hp?.38:2)};p.claimed=true;airDue=0}
 if(hp)return;
 p.reset=age+48;
 let r=rng(p.n*991+p.i);
 for(let i=0;i<13;i++){
  let a=i*2.4,s=57+190*r();
  sparks.push({n:p.n,x:p.x,y:p.y,vx:s*cos(a),vy:s*sin(a),start:age,f:i})
 }
 if(p.claimed){
  for(let i=0;i<p.cap+1;i++){
   let a=T*(i+r()*.5)/p.cap,s=56+r()*118;
   drops.push({n:p.n,x:p.x,y:p.y,vx:cos(a)*s,vy:sin(a)*s,start:age})
  }
  bell(246,1);bell(494,.9,.1)
 }
 if(sparks.length>144)sparks.splice(0,sparks.length-144)
}
// Two formerly reserved p3 bytes mirror recent damage. Hits grant no remote loot.
function shareHit(a){
 if(recentHit&&recentHit.p.n===stage&&recentHit.until>age){a[24]=recentHit.p.i;a[25]=recentHit.p.hp}
}
function readHit(i,hp){
 if(i&&zone(stage)===0)chip(belt(stage)[i-1],hp,false)
}
function mining(dt){
 if(!moved&&!reduced&&age<2.1)return;
 if(atGate()&&!gateInside)alertMe('Gate linked · Choose a tile in Atlas',3);
 gateInside=atGate();
 let list=belt(stage),kind=zone(stage);
 if(age>=nextFire){
  let best=kind?147:321,p;
  for(let q of list){
   if(!q.hp&&age>=q.reset){q.hp=q.cap;q.claimed=false}
   if(!q.hp)continue;
   let d=distance(me,q);
   if(d<best){p=q;best=d}
  }
  nextFire=age+.12;
  if(p){
   nextFire=age+(kind?.83:.29);
   beam={n:stage,x:wisp.x,y:wisp.y,p,t:age};
   if(!kind){
    chip(p,p.hp-1,true);
    bell(138+18*p.hp,.22)
   }else{
    p.hp=0;p.reset=age+35;p.flash=age+1.2;
    bell(440+kind*110,1.1);me.energy=min(1,me.energy+.28)
   }
  }
 }
 let picked=0;
 for(let i=drops.length-1;i>=0;i--){
  let q=drops[i],life=age-q.start;
  if(life>38){drops.splice(i,1);continue}
  if(q.n!==stage)continue;
  let d=distance(q,me),take=life>.24&&d<163,k=exp(-dt*(take?8:3.1));
  q.vx*=k;q.vy*=k;
  if(take){
   q.vx+=(me.x-q.x)*dt*108;q.vy+=(me.y-q.y)*dt*108;
   if(d<26){drops.splice(i,1);picked++;continue}
  }
  q.x+=q.vx*dt;q.y+=q.vy*dt
 }
 if(picked){
  shards=min(1e9,shards+picked);harvested=age;saveLocal('shards',String(shards));
  bell([660,784,880,988,1175][shards%5],.34)
 }
}
function rock(q,x,y,z){
 if(!q.hp)return;
 let r=max(mapMix>.5?2:13,q.r*z),k=q.hp/q.cap;
 if(mapMix>.5){arc(x,y,2,'#cfad95');return}
 let angle=q.angle+(reduced?0:age*q.spin*.28);
 local(x,y,angle);
 let w=r*1.29;
 c.drawImage(stones[q.i%stones.length],-w,-w,2*w,2*w);
 // A warm fissure follows the facets as the rock tumbles.
 let s=r*.14;
 c.scale(s,s);
 let col=k<.5?'#ff8058':'#ffce97';
 path([-4,-2,-2,-3,-1,-1,1,-2,1,1,4,2],null,col+'ce',.33);
 path([1,1,0,2,1,3],null,col,.26);
 if(q.flash>age)flare(0,0,14,'#ff9658',.9);
 done();
 let bar=cl(r*1.1,24,52),t=y+r+6;
 box(x-bar/2-1,t-1,bar+2,5,2,'#151923','#343742');
 box(x-bar/2,t,bar*k,3,1.5,k<=.33?'#ff6c51':'#ffb775');
 for(let i=1;i<q.cap;i++){
  let a=x+bar*(i/q.cap-.5);
  path([a,t,a,t+3],null,'#100f11',1)
 }
}
function lifeform(q,x,y,z,k){
 let col=lights[k],r=cl(q.r*z*.53,3,40);
 if(mapMix>.5){arc(x,y,1.8,col);return}
 local(x,y,q.angle+age*q.spin*.22,r/20);
 c.globalAlpha=q.hp?.65:1;
 flare(0,0,q.flash>age?100:34,col,q.hp?.36:.87);
 if(k===1){
  for(let j=-2;j<=2;j++){
   c.beginPath();c.moveTo(j*5,0);c.quadraticCurveTo(j*4+sin(age*2)*8,14,j*7,23+j*j);
   c.strokeStyle=col+'aa';c.lineWidth=1;c.stroke()
  }
  arc(0,0,17,col+'51',col,1.5,PI,T)
 }else if(k===2){
  for(let i=0;i<7;i++){c.rotate(T/7);path([0,0,-5,13,0,24+3*sin(age*2),5,13],col+'40',col,1)}
 }else if(k===3){
  for(let j=-1;j<2;j++){
   local(j*8,j*7,j*.7);
   path([0,18,-7,1,0,-18,6,-5],col+'45',col,1);path([0,18,0,-18],null,col,1);done()
  }
 }else{
  for(let i=0;i<3;i++){c.rotate(PI/3);c.beginPath();c.ellipse(0,0,24,7,.3,0,T);c.strokeStyle=col;c.lineWidth=1.6;c.stroke()}
 }
 if(!q.hp)glitter(c,0,0,13,col);
 done()
}
function drawBelt(){
 let z=viewScale,dx=(W*.5+96)/z,dy=(H*.6+96)/z;
 for(let j=-1;j<=1;j++)for(let i=-1;i<=1;i++){
  let u=i*span,v=j*span;
  if(abs(u-cx)>dx+2100||abs(v-cy)>dy+2100)continue;
  let n=adjacent(i,j),kind=zone(n);
  for(let q of belt(n)){
   if(abs(q.x+u-cx)>dx||abs(q.y+v-cy)>dy)continue;
   let x=sx(q.x+u),y=sy(q.y+v);
   if(kind)lifeform(q,x,y,z,kind);else rock(q,x,y,z)
  }
 }
 if(beam&&beam.n===stage&&age-beam.t<.15){
  let a=sx(beam.x),b=sy(beam.y),x=sx(beam.p.x),y=sy(beam.p.y),t=(age-beam.t)/.15;
  local(0,0);c.globalAlpha=1-t;
  path([a,b,x,y],null,'#ffa34255',6);path([a,b,x,y],null,'#ffe7aa',1.6);
  glitter(c,x,y,24,gold);done()
 }
 for(let i=sparks.length-1;i>=0;i--){
  let q=sparks[i],t=age-q.start;
  if(t>1.2){sparks.splice(i,1);continue}
  if(q.n!==stage)continue;
  let f=(1-exp(-t*2))*.5,r=(1.2-t)*z;
  local(sx(q.x+f*q.vx),sy(q.y+f*q.vy),q.f+t*4,r);
  path([-7,-5,5,-4,8,2,0,7,-6,3],'#554a4a','#fcb179',1);done()
 }
 for(let q of drops){
  if(q.n!==stage)continue;
  let x=sx(q.x),y=sy(q.y);
  if(edge(x,y,-14))continue;
  local(x,y,age*1.8+q.x,.95-.58*mapMix);
  flare(0,0,18,'#53eabd',.86);diamond(0,0,5,'#80ffd5',true);path([-3,0,0,-4,0,4],white);done()
 }
}
