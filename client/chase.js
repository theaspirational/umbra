// SPDX-License-Identifier: MPL-2.0
// Light is only yours once it is home. On the way it trails behind the spirit
// for all to see, and the closer to the heart, the more raiders look for it.
let cargo=0,track=[],hunters=[],ringNow=-1,homing=0,edgeAt=-9,flown=0;
const homeward=()=>hypot((gx(stage)-gx(home.n))*span+me.x,(gy(stage)-gy(home.n))*span+me.y);
const tone=['#b8c9e0','#ff9aa4','#ffb25e'];
// Raiders keep to the road home. The heat is no place for them.
const peril=x=>x<.3?0:.004+.05*cl((1-x)/.42,0,1)**2.4*cl((x-.3)/.1,0,1);
function deliver(){
 let n=cargo;cargo=0;track=[];hunters=[];rare=0;shards+=n;vital=1;home.trips=(home.trips||0)+1;home.at=0;
 saveLocal('shards',String(shards));saveHome();
 alertMe('Home safe · +'+n+' light',3.2);
 for(let i=0;i<5;i++)bell(262*2**([0,4,7,12,16][i]/12),1.4,i*.09)
}
function raider(){
 let d=deepAt(me.x,me.y),a=me.a+(random()-.5)*4.4,far=1000;
 hunters.push({x:me.x+cos(a)*far,y:me.y+sin(a)*far,vx:0,vy:0,a:a+PI,hp:4+round(10*d+min(14,cargo/24)),speed:285+75*d+min(140,cargo/2.4),trail:[],name:'Raider',col:'#ff5f6d',id:random()*9,t:0,loot:0});
 alertMe('Raider · NPC is after your light',2.6);bell(98,1.1);bell(104,1.1,.05);bell(98,.9,.32)
}
function fightBack(){ // the familiar turns on a raider before it goes on mining
 let q,best=330;for(let h of hunters){let d=distance(h,me);if(d<best){best=d;q=h}}
 if(!q)return false;
 nextFire=age+.3;beam={n:stage,x:wisp.x,y:wisp.y,p:q,t:age};bell(220+q.hp*14,.18);
 if(--q.hp>0)return true;
 hunters.splice(hunters.indexOf(q),1);
 let gain=q.loot+3+round(8*deepAt(me.x,me.y)),k=min(12,gain);
 for(let i=0;i<k;i++)drops.push({n:stage,x:q.x,y:q.y,vx:150*cos(i*2.4),vy:150*sin(i*2.4),start:age,v:floor(gain/k)+(i<gain%k)});
 for(let i=0;i<13;i++)sparks.push({n:stage,x:q.x,y:q.y,vx:220*cos(i*2.4),vy:220*sin(i*2.4),start:age,f:i});
 shots.push({x:q.x,y:q.y,r:150,max:.8,life:.8,col:q.col});
 alertMe(q.loot?'You took your light back':'Raider driven off',2);bell(330,.8);bell(494,1,.1);return true
}
function hunt(dt){
 let x=gx(stage)*span+me.x,y=gy(stage)*span+me.y,r=hypot(x,y),lim=(rim+.1)*span;
 if(r>lim){me.x-=x*(1-lim/r);me.y-=y*(1-lim/r);if(age-edgeAt>6)alertMe('Edge of the galaxy',2);edgeAt=age}
 let d=deepAt(me.x,me.y),k=ringOf(d);
 if(k!==ringNow){
  if(ringNow>=0)alertMe(rings[k]+(k>ringNow?(k===1?' · more light, and raiders':' · rare light, and heat'):(k?' · cooler, but raiders wait':' · calm here')),3.2);
  ringNow=k
 }
 flown=cargo?flown+(min(56,cargo**.8)-flown)*(1-exp(-dt*2.5)):0; // grows in, never jumps
 follow(track,me);
 if(cargo&&stage===home.n&&distance(me,planetAt(stage))<radius()+150)deliver();
 let safe=homeward()<span*.8;
 if(cargo>7&&home.trips&&!safe&&hunters.length<(d<.3?1:min(3,1+floor(cargo/140)))&&random()<dt*peril(1-d)*min(3.2,.4+cargo/95))raider();
 for(let i=hunters.length-1;i>=0;i--){
  let h=hunters[i],u=me.x-h.x,v=me.y-h.y,l=hypot(u,v)||1,s=h.loot?-1:1;h.t+=dt;
  if(h.loot?l>1500:l>1750||h.t>28||!cargo||safe||d>.74){
   hunters.splice(i,1);
   if(!h.loot&&cargo)alertMe(d>.74?'Too hot for the raider':'You got away',1.8);continue
  }
  let e=1-exp(-dt*(h.loot?5:2.6)),w=h.speed*s+(h.loot?-20:0);
  h.vx+=(u/l*w-h.vx)*e;h.vy+=(v/l*w-h.vy)*e;h.x+=h.vx*dt;h.y+=h.vy*dt;h.a=atan2(h.vy,h.vx);
  if(!h.loot&&l<46){
   h.loot=max(1,round(cargo*.35));h.gold=round(rare*h.loot/cargo);rare-=h.gold;cargo-=h.loot;h.hp=max(h.hp,5);homeSave||=age+.5;light=.5;
   shots.push({x:me.x,y:me.y,r:190,max:.9,life:.9,col:h.col});
   alertMe('Raider took '+h.loot+' · chase it!',3.4);bell(147,.8);bell(110,1.2,.12)
  }
 }
}
const tailLook=()=>{let n=min(56,Math.ceil(cargo**.8));return{tail:n,gold:cargo?round(n*rare/cargo):0}};
function follow(path,p){let q=path.at(-1);if(!q||distance(q,p)>13){path.push({x:p.x,y:p.y});if(path.length>130)path.shift()}}
// The longer the tail, the more there is to lose. It hangs on any flown path:
// a head, the points behind it, a number of lights and the share of sunlight.
function drawTail(p=me,path=track,flow=flown,hot=rare/cargo){
 let seen=near(36,130),n=Math.ceil(flow),q=path.length-1;
 if(!seen||q<0||!n)return;
 // Walk back along the flown path by distance, not by recorded point, so
 // every light glides. Bunched up at rest, the tail unrolls in flight.
 let u=p,v=path[q],run=0,long=distance(u,v),all=long;
 for(let i=q;i;i--)all+=distance(path[i],path[i-1]);
 let step=min(28,max(0,all-40)/flow)/2,z=viewScale,line=[];
 for(let i=0;i<=2*n;i++){
  let s=30+i*step;
  while(s>run+long&&q){run+=long;u=v;v=path[--q];long=distance(u,v)}
  let f=long?min(1,(s-run)/long):1;line.push([u.x+(v.x-u.x)*f,u.y+(v.y-u.y)*f])
 }
 let at=(i,k)=>(line[max(0,i-1)][k]+2*line[i][k]+line[min(2*n,i+1)][k])/4;
 c.save();c.globalAlpha*=seen;c.beginPath();
 for(let i=0;i<=2*n;i++)c.lineTo(sx(at(i,0)),sy(at(i,1)));
 c.strokeStyle='#53eabd1c';c.lineWidth=max(1.5,z*9);if(z>.2)c.stroke();c.strokeStyle='#9dffe238';c.lineWidth=max(.7,z*1.6);c.stroke();
 for(let i=0,hop=Math.ceil(4/max(.1,56*z));i<n;i+=hop){
  let a=i*2.4+age*1.4,o=5+3*sin(i*1.7),x=sx(at(2*i,0)+cos(a)*o),y=sy(at(2*i,1)+sin(a)*o),s=max(1,z*(4.6-2.4*i/n))*min(1,flow-i);
  let g=i<flow*hot;flare(x,y,s*4.5,g?'#ffb347':'#53eabd',.75);diamond(x,y,s*(g?1.25:1),g?'#ffe2a0':'#9dffe2',true)
 }
 c.restore()
}
function loot(h){for(let i=0;i<min(9,h.loot);i++){let a=i*.7+age*3,p=h.trail[max(0,h.trail.length-3-i*2)]||h,x=sx(p.x+7*cos(a)),y=sy(p.y+7*sin(a));flare(x,y,11,'#53eabd',.8);diamond(x,y,2.4,'#9dffe2',true)}}
function drawHunters(){
 for(let h of hunters){
  let x=sx(h.x),y=sy(h.y);
  let dot=1-near(300,560);
  if(dot){c.save();c.globalAlpha=dot;arc(x,y,3.2,h.col);arc(x,y,7+2*sin(age*6),null,h.col+'aa');c.restore();if(dot===1)continue}
  record(h);guide(h,h.col,'Raider '+meters(distance(h,me)/10));
  if(!edge(x,y,-60)&&distance(h,me)<330)arc(sx(me.x),sy(me.y),330*viewScale,null,gold+'30',1);
  spirit(h,false);loot(h)
 }
}
function drawRings(x,y,size){ // where the galaxy grows rich, and where it bites
 let u=rim*size,a=cl((u-70)/60,0,1)*cl((90-size)/40,0,1);if(!a)return;
 c.save();c.globalAlpha=a;c.setLineDash([2,7]);
 for(let [i,k] of [1,.66,.32].entries()){
  arc(x,y,u*k,null,tone[i]+'8a',1.2);
  if(u>120)label(rings[i],x,y-u*k+(i?-10:-12),i===2?12:11,tone[i],'center',600)
 }
 c.restore()
}
