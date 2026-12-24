// SPDX-License-Identifier: MPL-2.0
// Every square made so far is kept: the whole system is 233 short lists, and
// neighbours stay the same rocks and creatures however far the view backs away.
const belts=new Map;
// A palette, a spatial rhythm and a set of body proportions per habitat.
// No stored textures or per-world asset files.
function habitat(n){
 let r=rng(Math.imul(0x34721f9,n+worldOffset+53));
 let h=[27,173,338,111,265][zone(n)]+(r()-.5)*91;
 function hue(a){
  let rgb=[0,4,2].map(k=>{let t=mod(k+a/60,6);return round(196-58*cl(min(t,4-t),-1,1)).toString(16)});
  return '#'+rgb.join('')
 }
 return {col:firstNames.has(n)?lights[zone(n)]:hue(h),ink:hue(h+31+r()*86),
  variant:floor(r()*5),lobes:3+floor(r()*9),a:r()*T,shift:r()*T,
  stretch:.65+r()*.9,density:62+floor(r()*112),wind:r()*.85+.18}
}
let shards=max(0,min(1e9,parseInt(readLocal('shards'))||0)),harvested=0,beam=null,nextFire=0;
const drops=[],sparks=[];
function belt(n){
 let list=belts.get(n);
 if(list)return list;
 let r=rng(Math.imul(n+71,2230291)),portal=waygate(n),land=n===home.n?planetAt(n):{x:1e9,y:0};
 list=[];let h=list.h=habitat(n);
 function add(x,y,radius){
  let cap=max(1,asteroidLaw.hits+floor((radius-asteroidLaw.from)/asteroidLaw.step));
  list.push({n,x,y,r:radius,i:list.length+1,cap,hp:cap,spin:r()-.5,angle:r()*T,reset:0,flash:0});
  if(hypot(x-land.x,y-land.y)<230||hypot(gx(n)*span+x,gy(n)*span+y)<sunR+500)Object.assign(list.at(-1),{hp:0,reset:1/0})
 }
 if(zone(n)===0){
  add(157,-64,39);add(-174,99,48);add(71,254,32);add(-110,-252,54)
 for(let i=0;i<144;i++){
  let x=-2100+(i%12+.22+r()*.56)*350,y=-2100+(floor(i/12)+.22+r()*.56)*350;
  if(hypot(x,y)<316||hypot(x-portal.x,y-portal.y)<145)continue;
  add(x,y,25+r()*37)
 }
 }else{
  for(let i=0;i<h.density;i++){
   let a=T*r(),t=r()*2-1,d=180+1760*r(),x,y;
   if(h.variant===0){
    d=290+1420*abs(t);a=(i%3)*T/3+d*.003*h.stretch+r()*.53;
    x=d*cos(a);y=d*sin(a)
   }else if(h.variant===1){
    x=t*2020;y=460*sin(t*h.lobes+h.shift)+(i%4-1.5)*799+r()*260
   }else if(h.variant===2){
    a=i%h.lobes*T/h.lobes;let u=1110+480*sin(a*3+h.shift);
    x=cos(a)*u+730*(r()-.5);y=sin(a)*u+730*(r()-.5)
   }else if(h.variant===3){
    d=(i%3+1)*535+260*sin(h.lobes*a)+r()*205;
    x=cos(a)*d;y=sin(a)*d*h.stretch
   }else{x=1850*t;y=3800*(r()-.5)+240*cos(x*.003)}
   let u=x*cos(h.a)-y*sin(h.a),v=x*sin(h.a)+y*cos(h.a);
   if(abs(u)>2010||abs(v)>2010||hypot(u-portal.x,v-portal.y)<130)continue;
   add(u,v,23+r()**2*67)
  }
  // A few pioneers also live in the quiet pockets of each formation.
  for(let i=0;i<23;i++){
   let x=r()*3900-1950,y=r()*3900-1950;
   if(hypot(x-portal.x,y-portal.y)>140)add(x,y,27+36*r())
  }
 }
 if(n===home.n)for(let i=0;i<4;i++){let a=n+i*1.7,d=430+i*85;add(land.x+d*cos(a),land.y+d*sin(a),36);list.at(-1).own=1} // the first light is always close by
 // The rim is thin and slow to refill, the heart is crowded.
 let keep=squareRule(n).share;
 list=list.filter(q=>(r()<keep||q.own)&&inside(n));list.h=h;
 belts.set(n,list);return list
}
const leftBy=(kind,hits)=>decide(['finished',{kind,hits}]).leaves?.[0]||{pieces:0,energy:0};
function chip(p){
 p.hp--;p.flash=age+.115;
 if(p.hp)return;
 p.reset=age+squareRule(p.n).back;
 let{pieces,energy}=leftBy('asteroid',p.cap);me.energy=min(1,me.energy+energy);
 let r=rng(p.n*991+p.i);
 for(let i=0;i<13;i++){
  let a=i*2.4,s=57+190*r();
  sparks.push({n:p.n,x:p.x,y:p.y,vx:s*cos(a),vy:s*sin(a),start:age,f:i})
 }
 for(let i=0;i<pieces;i++){
  let a=T*(i+r()*.5)/p.cap,s=56+r()*118;
  drops.push({n:p.n,x:p.x,y:p.y,vx:cos(a)*s,vy:sin(a)*s,start:age})
 }
 bell(246,1);bell(494,.9,.1);
 if(sparks.length>144)sparks.splice(0,sparks.length-144)
}
function mining(dt){
 if(!moved&&!reduced&&age<2.1)return;
 let list=belt(stage),kind=zone(stage);
 if(age>=nextFire&&!fightBack()){
  let does=kind?familiarLaw.tend:familiarLaw.mine,best=does.reach,p;
  for(let q of list){
   if(!q.hp&&age>=q.reset)q.hp=q.cap;
   if(!q.hp)continue;
   let d=distance(me,q);
   if(d<best){p=q;best=d}
  }
  nextFire=age+.12;
  if(p){
   nextFire=age+does.pause;
   beam={n:stage,x:wisp.x,y:wisp.y,p,t:age};
   if(!kind){
    chip(p);
    bell(138+18*p.hp,.22)
   }else{
    let{pieces,energy}=leftBy('creature',1);p.hp=0;p.reset=age+squareRule(p.n).back;p.flash=age+1.2;
    bell(440+kind*110,1.1);me.energy=min(1,me.energy+energy);
    for(let i=0;i<pieces;i++)drops.push({n:p.n,x:p.x,y:p.y,vx:70*cos(i*2.1),vy:70*sin(i*2.1),start:age})
   }
  }
 }
 let picked=0;
 for(let i=drops.length-1;i>=0;i--){
  let q=drops[i],life=age-q.start;
  if(life>38){drops.splice(i,1);continue}
  if(q.n!==stage)continue;
  let d=distance(q,me),take=life>.24&&d<(q.v?pullLaw.stolen:pullLaw.light).reach,k=exp(-dt*(take?8:3.1));
  q.vx*=k;q.vy*=k;
  if(take){
   q.vx+=(me.x-q.x)*dt*108;q.vy+=(me.y-q.y)*dt*108;
   if(d<26){drops.splice(i,1);picked+=q.v||1;continue}
  }
  q.x+=q.vx*dt;q.y+=q.vy*dt
 }
 if(picked){
  loadUp('light',picked);
  bell([660,784,880,988,1175][cargo%5],.34)
 }
}
function rock(q,x,y,z,h){
 if(!q.hp)return;
 let r=max(4,q.r*z),k=q.hp/q.cap;
 let angle=q.angle+(reduced?0:age*q.spin*.28);
 local(x,y,angle);
 let w=r*1.29;
 c.drawImage(stones[q.i%stones.length],-w,-w,2*w,2*w);
 // A warm fissure follows the facets as the rock tumbles.
 let s=r*.14;
 c.scale(s,s);
 let col=k<.5?'#ff8058':q.n===1?'#ffce97':h.col;
 let l=sin(q.i+h.shift)*1.7;
 path([-4,-2+l,-2,-3,-1,-1+l,1,-2,1,1,4,2-l],null,col+'ce',.33);
 if(q.n!==1&&r>11){
  for(let i=0;i<h.lobes;i++){
   let a=i*T/h.lobes+h.a;
   arc(cos(a)*5,sin(a)*5,.28,h.ink+'ad')
  }
 }
 path([1,1,0,2,1,3],null,col,.26);
 if(q.flash>age)flare(0,0,14,'#ff9658',.9);
 done();
 if(q.hp===q.cap)return;
 let bar=cl(r*1.1,24,52),t=y+r+6;
 box(x-bar/2-1,t-1,bar+2,5,2,'#151923','#343742');
 box(x-bar/2,t,bar*k,3,1.5,k<=.33?'#ff6c51':q.n===1?'#ffb775':h.col);
 for(let i=1;i<q.cap;i++){
  let a=x+bar*(i/q.cap-.5);
  path([a,t,a,t+3],null,'#100f11',1)
 }
}
function lifeform(q,x,y,z,k,h){
 let col=q.i%4?h.col:h.ink,r=cl(q.r*z*.59,3,56),t=reduced?0:age*h.wind;
 let fine=r>8,f=fine?h.lobes:min(5,h.lobes),phase=q.angle+t; // small bodies drop their beads
 x+=z*12*cos(phase);y+=z*15*sin(phase);
 local(x,y,q.angle+t*q.spin*.25,r/20);
 c.globalAlpha*=q.hp?.76:1;
 flare(0,0,q.flash>age?100:41,col,q.hp?.39:.9);
 if(k===1){
  for(let j=0;j<f;j++){
   let u=(j/(f-1)-.5)*26,l=(23+6*cos(j+h.shift))*h.stretch;
   c.beginPath();c.moveTo(u,0);
   c.bezierCurveTo(u+7*sin(phase),8,u-6*cos(phase),l*.67,u+6*sin(phase+u*.1),l);
   c.strokeStyle=col+'99';c.lineWidth=1;c.stroke();
   if(fine&&j%2===0)arc(u+6*sin(phase+u*.1),l,1.1,h.ink)
  }
  arc(0,0,17,col+'48',col,1.35,PI,T);
  if(fine)arc(0,0,12,null,col+'8e',.9,PI,T);
  arc(0,-4,4,h.ink+'b5')
 }else if(k===2){
  for(let i=0;i<f;i++){
   c.rotate(T/f);
   let l=20+4*cos(phase+i*.8),w=9*h.stretch;
   c.beginPath();c.moveTo(0,0);c.bezierCurveTo(-w,9,-w,l,0,l+2);c.bezierCurveTo(w,l,w,9,0,0);
   c.fillStyle=col+'38';c.fill();c.strokeStyle=col;c.lineWidth=.9;c.stroke();
   if(fine)arc(0,l*.7,1,h.ink)
  }
  if(fine)glitter(c,0,0,6,h.ink)
 }else if(k===3){
  for(let j=0;j<f;j++){
   local(0,0,j*2.4+sin(phase+j)*.12,1-j/(f+1)*.6);
   let w=6*h.stretch;
   path([0,0,-w,-10,0,-26,w,-13],col+'34',col,.9);
   if(fine){path([0,0,0,-23],null,h.ink,.85);arc(0,-26,1.35,h.ink)}done()
  }
 }else{
  for(let i=0;i<2+f%5;i++){
   c.rotate(PI/(2+f%5));c.beginPath();c.ellipse(0,0,24,7*h.stretch,0,0,T);
   c.strokeStyle=col+'cb';c.lineWidth=1.3;c.stroke();
   if(fine)arc(24*cos(phase+i),7*h.stretch*sin(phase+i),2,h.ink)
  }
  flare(0,0,13,h.ink,1)
 }
 if(!q.hp)glitter(c,0,0,13,col);
 done()
}
function drawBelt(){
 let z=viewScale,dx=(W*.5+96)/z,dy=(H*.6+96)/z,veins=near(520,1300),thin=near(230,520),least=5.5*cl(sqrt(W*H/3e5),1,1.7);
 c.save();c.globalAlpha=near(150,270);let all=c.globalAlpha;
 eachWorld(55,(n,u,v)=>{
  let kind=zone(n);
  let list=belt(n),h=list.h;
  if(!kind&&n!==1&&veins){
   // Sparse, curved veins of mineral dust wind between rock formations.
   c.save();c.globalAlpha*=veins;c.fillStyle=h.ink+'52';
   for(let j=0;j<4;j++){
    for(let l=0;l<62;l++){
     let t=(l+sin(n+l)*.72)/62,angle=h.a+t*h.stretch*3.6+j*1.57;
     let r=275+1540*t+55*sin(l*.78+n)+23*cos(j+l*3);
     c.fillRect(sx(u+r*cos(angle)),sy(v+r*sin(angle)),1.45,1.45)
    }
   }
   c.restore()
  }
  for(let q of list){
   if(q.reset===1/0||abs(q.x+u-cx)>dx||abs(q.y+v-cy)>dy)continue;
   let x=sx(q.x+u),y=sy(q.y+v);
   // A body keeps its shape until it is a few pixels wide, then turns into a
   // light. A wide screen shows more bodies, so it
   // lets go of the shapes sooner. Two in three of those lights fade before squares become sprites.
   let far=cl((least+3-q.r*z)/3,0,1),k=q.i%3?thin:1;
   if(far&&k&&(kind||q.hp)){
    let col=kind?q.i%4?h.col:h.ink:gold,w=max(4,q.r*z*(kind?1.5:.9)),s=max(1.6,w*.24);
    if(q.i%3===0)flare(x,y,w,col,far*k*(kind?.95:.8));c.globalAlpha=all*far*k;c.fillStyle=col;c.fillRect(x-s/2,y-s/2,s,s);c.globalAlpha=all
   }
   if(far<1){
    c.save();c.globalAlpha*=1-far;
    if(kind)lifeform(q,x,y,z,kind,h);else rock(q,x,y,z,h);c.restore()
   }
  }
 });
 let ray=near(420,900);
 if(ray&&beam&&beam.n===stage&&age-beam.t<.15){
  let a=sx(wisp.x),b=sy(wisp.y),x=sx(beam.p.x),y=sy(beam.p.y),t=(age-beam.t)/.15;
  local(0,0);c.globalAlpha=ray*(1-t);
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
 c.restore()
}
