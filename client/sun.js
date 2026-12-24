// SPDX-License-Identifier: MPL-2.0
// The sun sits at the centre of the map. It throws off the rarest light there
// is, and its heat wears a spirit down. Armour, made at home, moves the line.
const sunR=2500;
let vital=1,warm=0,rays=[],rare=0,beat=0,hotAt=0,wokeAt=0,sunTime=0,sunSays={};
home.arm=0;
function sunshine(dt){
 let X=gx(stage)*span+me.x,Y=gy(stage)*span+me.y,r=hypot(X,Y)||1,low=sunR+70,fresh=(sunTime+=dt)>=pace;
 if(fresh){
  sunSays=decide(['sunshine',{seconds:sunTime,chance:roll(),awake:age-wokeAt,docked:port?1:0}],pilotFact(),placeFact());sunTime=0
 }
 let q=sunSays.burns?.[0].rate||0;
 if(r<low){me.x+=X/r*(low-r);me.y+=Y/r*(low-r)}
 warm+=(cl(q*9,0,1)-warm)*(1-exp(-dt*3));
 vital=cl(vital+((sunSays.heals?.[0].rate||0)-q)*dt,0,1);
 if(q){
  if(!hotAt){hotAt=1;alertMe('Too hot · your glow is fading',3);bell(784,.5);bell(740,.8,.12)}
  if(sunSays.weak&&age>beat){beat=age+.35+vital;bell(92,.3);bell(82,.35,.15);if(hotAt<2){hotAt=2;alertMe('Turn back to the dark',2.4)}}
  if(!vital)return burnout()
 }else if(sunSays.relief)hotAt=0;
 if(fresh)for(let k=round(sunSays['sunlight-falls']?.[0].pieces||0);k--;){ // born between the spirit and the sun, blown outward
  let a=atan2(Y,X)+(random()-.5)*.5,w=(random()-.5)*900,d=min(760,r-sunR),s=130+random()*150,b=atan2(Y,X);
  rays.push({x:me.x-d*cos(b)-w*sin(b),y:me.y-d*sin(b)+w*cos(b),vx:s*cos(a),vy:s*sin(a),t:0,i:random()*9})
 }
 for(let i=rays.length-1;i>=0;i--){
  let p=rays[i],d=distance(p,me);p.t+=dt;
  if(p.t>15||d>1900){rays.splice(i,1);continue}
  if(d<pullLaw.sunlight.reach){let k=1-exp(-dt*9);p.vx+=((me.x-p.x)*5-p.vx)*k;p.vy+=((me.y-p.y)*5-p.vy)*k}
  p.x+=p.vx*dt;p.y+=p.vy*dt;
  if(d<30){
   rays.splice(i,1);loadUp('sunlight',1);
   if(!home.met){home.met=1;alertMe('Sunlight · the rarest light',3)}
   for(let j=0;j<3;j++)bell(784*2**(j/3),1.1,j*.06)
  }
 }
}
function burnout(){ // the load is gone, the planet and the armour are not
 let n=cargo,then=decide(['burned-out'],pilotFact())['wakes-at-home']?.[0]||{load:0,health:1};
 cargo=min(n,round(then.load));rare=min(rare,cargo);n-=cargo;track=[];hunters=[];rays=[];vital=cl(then.health,.01,1);warm=0;hotAt=0;home.at=0;
 enterHome();light=1;shots=[];saveHome();
 alertMe(n?'Burned out · '+n+' light lost to the sun':'Burned out · you wake at home',4);
 for(let i=0;i<5;i++)bell(392/2**(i/3),1.2,i*.12)
}
function forge(){
 if(!port)return;
 let said=decide(['purse',{light:shards}],pilotFact()),made=said['armour-made']?.[0],p=made?.price??said['armour-short']?.[0].price;
 if(p===undefined)return;
 if(!made){bell(165,.3);alertMe('Armour needs '+p+' light · you have '+shards,2.4);return}
 shards-=p;home.spent+=p;home.arm=made.level;saveLocal('shards',String(shards));saveHome();light=.5;
 shots.push({x:me.x,y:me.y,r:150,max:1.1,life:1.1,col:gold});
 alertMe('Armour '+home.arm+' · you can go closer to the sun',3.4);
 for(let i=0;i<5;i++)bell(196*2**([0,7,12,16,19][i]/12),1.5,i*.1)
}
function shield(x,y,s,g,fill){local(x,y,0,s);path([0,-11,9,-7,8,3,0,11,-8,3,-9,-7,0,-11],fill,g,2);done()}
function plates(n){ // worn armour: one more pair of golden plates per level
 for(let i=0;i<n;i++)for(let s of [-1,1]){
  let a=s*(.62+i*.62),r=25+i%2*3;
  arc(0,0,r,null,'#3b2410',5,a-.24,a+.24);arc(0,0,r,null,gold,2.6,a-.24,a+.24)
 }
}
function vitals(x,y,sz){
 if(vital>.995)return;
 let g=vital>.6?ice:vital>.33?gold:'#ff5f4a',r=37*sz;
 arc(x,y,r,null,g+'2c',3);arc(x,y,r,null,g,vital<.33?3+sin(age*12):3,-PI/2,-PI/2+vital*T)
}
function drawSun(size){
 let X=sx(-gx(stage)*span),Y=sy(-gy(stage)*span),r=sunR*viewScale,k=max(r,3.5+size*.12);
 if(edge(X,Y,-k*4.2))return;
 c.save();c.globalCompositeOperation='lighter';
 let near=cl((r-20)/200,0,1);flare(X,Y,k*(4-1.6*near),'#ff7a2e',.5-.2*near);flare(X,Y,k*(2.1-.75*near),'#ffb25e',.75-.1*near);
 if(r>40){
  let t=reduced?0:age*.05;c.strokeStyle='#ff9a4a';
  for(let i=0;i<9;i++){ // loops of fire along the limb
   let a=i*.698+sin(i*5)*.2+t*.3,w=.06+.03*sin(i*3),h=r*(1.05+.03*sin(age*.3+i*2));
   let u=X+r*cos(a-w),v=Y+r*sin(a-w);if(edge(X+r*cos(a),Y+r*sin(a),-r*.3))continue;
   c.globalAlpha=.5;c.lineWidth=cl(r*.003,1,3);c.beginPath();c.moveTo(u,v);
   c.bezierCurveTo(X+h*cos(a-w),Y+h*sin(a-w),X+h*cos(a+w),Y+h*sin(a+w),X+r*cos(a+w),Y+r*sin(a+w));c.stroke()
  }
 }
 c.restore();
 if(r<2)return;
 let g=c.createRadialGradient(X,Y,r*.2,X,Y,r);
 g.addColorStop(0,'#fff3cf');g.addColorStop(.62,'#ffd58a');g.addColorStop(.9,'#ff9a3d');g.addColorStop(1,'#e8571c');
 c.beginPath();c.arc(X,Y,r,0,T);c.fillStyle=g;c.fill();
 if(r>90){c.save();c.clip();let q=rng(77);for(let i=0;i<46;i++){let a=q()*T+age*.004,d=sqrt(q())*r,w=r*(.05+.08*q()),u=X+d*cos(a),v=Y+d*sin(a);if(!edge(u,v,-w))flare(u,v,w,i%3?'#fff6d8':'#d9480f',.32)}c.restore()}
}
function drawRays(){
 let seen=near(180,480);if(!seen)return;
 for(let p of rays){
  let x=sx(p.x),y=sy(p.y),a=cl(min(p.t*2,(15-p.t)*.7),0,1),z=max(.7,min(1.3,viewScale*1.6));if(edge(x,y,-40))continue;
  c.save();c.globalAlpha=a*seen;path([x,y,x-p.vx*.16*z,y-p.vy*.16*z],null,'#ffcf7a88',2.4);
  flare(x,y,30*z,'#ffb347',.95);glitter(c,x,y,(13+3*sin(age*6+p.i))*z,'#ffe9b0');c.restore()
 }
}
function glare(){ // heat creeps in from the edges of the screen
 if(warm<.02||mapMix>=1)return;
 let a=warm*(.55+.45*(1-vital))+(vital<.4?.12*sin(age*9):0),g=c.createRadialGradient(W/2,H/2,min(W,H)*.45,W/2,H/2,hypot(W,H)*.56);
 g.addColorStop(0,'#ff5a1400');g.addColorStop(1,'#ff5a14');c.save();c.globalAlpha=cl(a*.55,0,.75)*(1-mapMix);c.fillStyle=g;c.fillRect(0,0,W,H);c.restore()
}
function armourHud(){ // sits where the boost button is while you are at home
 let r=compact?24:27,x=W-(compact?23:41)-r,y=H-r-(H<460?18:compact?43:47),p=armour[home.arm],ok=p<=shards;
 $('forge').hidden=!atHome()||clean||!home.trips;
 if($('forge').hidden)return;
 region('forge',x-r-4,y-r-5,2*r+8,2*r+30);
 if(ok)flare(x,y,r*(1.75+.15*sin(age*3)),gold,.7);
 arc(x,y,r+2,hover==='forge'?'#3a2a16ec':'#0f0d10e6',gold+(ok?'':'44'));
 if(p)arc(x,y,r-2,null,gold,2.4,-PI/2,-PI/2+min(1,max(.004,shards/p))*T);
 shield(x,y,1,ok||!p?gold:gold+'90',p?null:gold+'33');if(p)label('+',x,y+.5,14,ok?white:sub,'center',700);
 for(let i=0;i<4;i++)diamond(x-15+i*10,y+r+12,3.2,i<home.arm?gold:gold+'55',i<home.arm);
 if(p)label(p,x,y-r-11,12,ok?white:sub,'center',600,true)
}
function heatLine(x,y,size){ // on the map: how close this armour lets you go
 let u=rim*size,a=cl((u-70)/60,0,1);if(!a)return;let r=u*limits[home.arm];
 c.save();c.globalAlpha=a;arc(x,y,r,null,'#ff7a3c'+(age%2<1?'e0':'c0'),1.7);
 let k=c.createRadialGradient(x,y,0,x,y,r);k.addColorStop(0,'#ff6a2600');k.addColorStop(.8,'#ff6a2614');k.addColorStop(1,'#ff6a263c');c.beginPath();c.arc(x,y,r,0,T);c.fillStyle=k;c.fill();c.restore()
}
