// SPDX-License-Identifier: MPL-2.0
'use strict';
const $=s=>document.getElementById(s),canvas=$('view'),c=canvas.getContext('2d',{alpha:true});
const {PI,random,abs,cos,sin,max,min,sqrt,exp,atan2,hypot,round,floor}=Math,T=2*PI,cl=(a,l,h)=>min(h,max(l,a)),digits=n=>('0'+n).slice(-2);
const gold='#ffbe71',ice='#72f3ff',white='#f3f8ff',sub='#a4b4cb',dark='rgba(6,13,25,.81)';
function rng(seed){return()=>{seed^=seed<<13;seed^=seed>>>17;seed^=seed<<5;return (seed>>>0)/4294967296}}
function el(w,h){let d=document.createElement('canvas');d.width=w;d.height=h;return d}
function path(a,fill,stroke,lw=1){
 c.beginPath();c.moveTo(a[0],a[1]);for(let i=2;i<a.length;i+=2)c.lineTo(a[i],a[i+1]);
 if(fill){c.closePath();c.fillStyle=fill;c.fill()}if(stroke){c.strokeStyle=stroke;c.lineWidth=lw;c.stroke()}
}
function arc(x,y,r,fill,stroke,lw=1,a=0,b=T){
 c.beginPath();c.arc(x,y,r,a,b);
 if(fill){c.fillStyle=fill;c.fill()}if(stroke){c.lineWidth=lw;c.strokeStyle=stroke;c.stroke()}
}
function box(x,y,w,h,r,fill,stroke){
 c.beginPath();if(c.roundRect)c.roundRect(x,y,w,h,r);else c.rect(x,y,w,h);
 if(fill){c.fillStyle=fill;c.fill()}if(stroke){c.lineWidth=1;c.strokeStyle=stroke;c.stroke()}
}
function label(s,x,y,size,color=white,align='left',weight=500,mono=false){
 c.font=weight+' '+size+'px '+(mono?'ui-monospace,Menlo,Consolas,"DejaVu Sans Mono",monospace':'-apple-system,BlinkMacSystemFont,"Segoe UI",Arial,"DejaVu Sans",sans-serif');
 c.textAlign=align;c.textBaseline='middle';c.fillStyle=color;c.fillText(s,x,y)
}
function local(x,y,a=0,s=1){c.save();c.translate(x,y);if(a)c.rotate(a);if(s!=1)c.scale(s,s)}
function done(){c.restore()}
const digits16=v=>(256+floor(v)).toString(16).slice(1);
function series(v){return v<10?'0'+v:String(v)}
function meters(v){return Math.abs(round(v))+' m'}
const sprites=new Map;
function flare(x,y,w,color,alpha=1,h=w,g=c){
 let img=sprites.get(color);
 if(!img){img=el(128,128);let b=img.getContext('2d'),m=b.createRadialGradient(64,64,0,64,64,64);
  for(const [s,k] of [[0,'ff'],[.05,'db'],[.19,'72'],[.4,'30'],[.72,'0e'],[1,'00']])m.addColorStop(s,color+k);
  b.fillStyle=m;b.fillRect(0,0,128,128);sprites.set(color,img);if(window.createImageBitmap)createImageBitmap(img).then(bitmap=>sprites.set(color,bitmap)).catch(()=>{})}
 let prev=g.globalAlpha;g.globalAlpha=prev*cl(alpha,0,1);g.drawImage(img,x-w,y-h,2*w,2*h);g.globalAlpha=prev
}
function glitter(g,x,y,size,col){
 flare(x,y,size*1.5,col,.7,size*1.5,g);flare(x,y,size*2,col,.54,.85,g);flare(x,y,.84,col,.6,size*1.4,g);
 g.fillStyle='#fff';g.beginPath();g.arc(x,y,cl(size*.145,.5,1.7),0,T);g.fill()
}
let W=0,H=0,dpr=1,portrait=false,compact=false,desktop=true,scale=1;
let stage=1;
const worldOffset=__OFFSET__;
const me={x:0,y:0,vx:0,vy:0,a:-.58,boost:false,energy:1,trail:[]};
let stamp=0,age=0,clock=0,cx=0,cy=0,viewScale=1,centX,centY,shots=[],target=null,moved=false;
let keys=new Set,boostFinger=null,map=false,mapMix=0,low=false,muted=false,flash='',notice=0,light=0;
let frameCount=0,fps=0,stat='';
const reduced=matchMedia('(prefers-reduced-motion: reduce)').matches;
const coarse=matchMedia('(pointer: coarse)').matches;
const distance=(a,b)=>hypot(a.x-b.x,a.y-b.y);
function sector(id){stage=id;map=false}
function resize(){
 W=innerWidth;H=innerHeight;portrait=W<H*.93;compact=W<750||H<510;desktop=!coarse&&!compact;
 dpr=min(low?1.05:2,devicePixelRatio||1,sqrt((low?1350000:3100000)/(W*H)));
 canvas.width=round(W*dpr);canvas.height=round(H*dpr);
 c.setTransform(dpr,0,0,dpr,0,0);c.lineJoin='round';c.lineCap='round';
 scale=cl(min(H/765,W/(portrait?664:1150)),.49,1.48);
 centX=W*.5;centY=H*(portrait?.56:.565);
}
const stones=[];
function stone(j){
 let img=el(190,190),d=img.getContext('2d'),r=rng(651*(597+j));
 function vertex(a,k){let s=k*(.72+.29*r());return [95+cos(a)*s,95+sin(a)*s*(.63+.29*r())]}
 function tri(p,q,t,depth){
   let rad=hypot(p[0]-95,p[1]-95),u=r(),v=cl((95-p[1])/75+max(0,(p[0]-91)/145),0,1);
   if(depth){let g=[(p[0]+q[0]+t[0])/3,(p[1]+q[1]+t[1])/3];tri(p,q,g,depth-1);tri(q,t,g,depth-1);tri(t,p,g,depth-1);return}
   let z=cl((v-.17)*u*u*.8+.12*r(),.01,1);
   let b=rad>52&&v>.46?z:0;
   d.fillStyle='rgb('+floor(4+z*62+b*161)+','+floor(9+z*74+b*102)+','+floor(19+z*96+b*48)+')';
   d.beginPath();d.moveTo(...p);d.lineTo(...q);d.lineTo(...t);d.closePath();d.fill();d.strokeStyle=d.fillStyle;d.lineWidth=1;d.stroke();
 }
 const outer=[],inner=[],m=12;
 for(let k=0;k<m;k++){let a=T*k/m;outer.push(vertex(a,89));inner.push(vertex(a+.22,48))}
 for(let k=0;k<m;k++){
   let l=(k+1)%m;tri(outer[k],outer[l],inner[k],2);tri(outer[l],inner[l],inner[k],2);tri(inner[k],inner[l],[91,94],2)
 }
 return img
}
function space(){for(let i=0;i<12;i++)stones.push(stone(i))}
function mod(x,y){return (x%y+y)%y}
function bg(){c.fillStyle='#000';c.fillRect(0,0,W,H)}
function sx(x){return centX+(x-cx)*viewScale}
function sy(y){return centY+(y-cy)*viewScale}
function edge(x,y,r=0){return x<r||y<r||x>W-r||y>H-r}
function guide(p,color,labelText){
 let x=sx(p.x),y=sy(p.y),u=sx(me.x),v=sy(me.y);
 let seen=near(300,700);
 if(!edge(x,y,24)||!seen)return;
 let dx=x-u,dy=y-v,a=atan2(dy,dx);
 let tx=cl(u,55,W-55),ty=cl(v,84,H-85);
 let t=min((dx>0?W-45-tx:45-tx)/(dx||.01),(dy>0?H-115-ty:85-ty)/(dy||.01));
 if(!dx||!dy)t=dx?(dx>0?W-45-tx:45-tx)/dx:(dy>0?H-115-ty:85-ty)/dy;
 let px=tx+dx*t,py=ty+dy*t;
 if(py<210&&px<255)py=min(compact?201:229,H*.5);
 c.save();c.globalAlpha=seen;local(px,py,a);
 flare(0,0,18,color,.5);path([10,-5,16,0,10,5],null,color,1.7);done();
 arc(px,py,5,null,color,1.8);
 label(labelText,px,py+17,10,color,'center',600,true);c.restore()
}
function ray(a,b,g,width=1,alpha=.55){
 let dx=sx(b.x)-sx(a.x),dy=sy(b.y)-sy(a.y);
 if(hypot(dx,dy)<42)return;
 local(sx(a.x),sy(a.y),atan2(dy,dx));c.globalAlpha=alpha;
 c.setLineDash([3,8]);c.lineDashOffset=-age*19;path([32,0,min(hypot(dx,dy)-32,2*(W+H)),0],null,g,width);done()
}
function world(){
 bg();
 let size=viewScale*span;
 drawSpace();if(size>=60)drawSun(size);
 if(size<260)universeMap(size);
 if(size>150)drawBelt();
 if(size>200)constellations();
 taps.length=0;drawGate();if(size>=150)drawHome();if(size<260)mapHome();drawTail();drawRays();drawHunters();wayHome();drawOthers();
 if(size>170)places();
 markers(1-near(190,480));
 if(size<150)return;
 drawRelic();spirit(me,true);
 for(let v of shots){
  let f=1-v.life/v.max,rad=v.r*f*viewScale;
  if(f<0||f>1)continue;
  local(sx(v.x),sy(v.y));c.globalAlpha=1-f;
  arc(0,0,rad,null,v.col,1.4);
  arc(0,0,rad*.92,null,v.col+'88',1);arc(0,0,rad*.82,null,v.col+'55',1);
  if(v.burst)for(let j=0;j<52;j++){let a=j*8.27,l=rad*(sin(j*1.8)*.3+.68);
    path([cos(a)*l,sin(a)*l,cos(a)*(l+9),sin(a)*(l+9)],null,v.col,1.55)}
  done()
 }
 glare();
 if(light>.01){c.fillStyle='rgba(136,235,255,'+light*.31+')';c.fillRect(0,0,W,H)}
}
function ping(p,g){shots.push({x:p.x,y:p.y,r:250,max:1.24,life:1.24,col:g,burst:true})}
function alertMe(msg,t=2.6){flash=msg;notice=t}
function updateSky(){wisp.sector=0;pendingGate=0}
function resetFlight(x,y){
 ringNow=-1;track=[];hunters=[];rays=[];pendingGate=0;wisp.sector=0;me.x=cx=x;me.y=cy=y;me.vx=me.vy=0;me.trail.length=0;target=null
}
function record(p,dt){
 if(hypot(p.vx,p.vy)<15){p.trail.length=0;return}
 p.trail.push({x:p.x-cos(p.a)*22*cl(scale,.77,1.4)/viewScale,y:p.y-sin(p.a)*22*cl(scale,.77,1.4)/viewScale,a:p.a,t:age});
 while(p.trail.length>2&&(p.trail[0].t<age-.43||p.trail.length>37))p.trail.shift()
}
// What a tap would open, grow or start. Empty space is a point to fly to.
const touched=(x,y)=>hitHome(x,y)||(hitGate(x,y)?openGate:null);
function aim(x,y){let act=touched(x,y);if(act)act();else flyTo(spot(x,y))}
function flight(dt){
 age+=dt;notice-=dt;light=max(0,light-2.3*dt);
 if(visible||resting()){me.vx=me.vy=0;me.boost=false;return}
 lateTap();
 let x=+(keys.has('KeyD')||keys.has('ArrowRight'))-+(keys.has('KeyA')||keys.has('ArrowLeft'));
 let y=+(keys.has('KeyS')||keys.has('ArrowDown'))-+(keys.has('KeyW')||keys.has('ArrowUp'));
 let{cruise,boost,drain,recover}=flightLaw,speed=cruise;
 if(x||y){pendingGate=0;target=null;rejoin=true}
 if(target){
  let d=distance(me,target);
  if(d<2){me.x=target.x;me.y=target.y;me.vx=me.vy=0;target=null}
  else{x=target.x-me.x;y=target.y-me.y;speed=min(speed,d*5)}
 }
 let L=hypot(x,y);
 if(L>.05){x/=L;y/=L;moved=true}
 let push=boostFinger!=null||keys.has('ShiftLeft')||keys.has('ShiftRight');
 me.boost=push&&me.energy>.01;
 if(me.boost){me.energy=max(0,me.energy-dt*drain);if(speed===cruise)speed=target?min(boost,distance(me,target)*5):boost}
 else if(me.energy>.01||!push)me.energy=min(1,me.energy+dt*recover);
 let brake=target?(distance(me,target)<125?17:7.8):!L?7:6.1;
 if(x||y){
  let a=atan2(y,x)-me.a;me.a+=atan2(sin(a),cos(a))*(1-exp(-dt*13))
 }
 let blend=1-exp(-dt*brake);me.vx+=(x*speed-me.vx)*blend;me.vy+=(y*speed-me.vy)*blend;
 me.x+=dt*me.vx;me.y+=dt*me.vy;
 crossTile();hunt(dt);sunshine(dt);
 if(pendingGate&&atGate()){jump(pendingGate);return}
 if(hypot(me.vx,me.vy)<.35)me.vx=me.vy=0;
 salvage();wander(dt);mining(dt);tend(dt);camera(dt);
 if(stamp!==clock){stamp=clock;if(near(300,301))record(me,dt);else me.trail.length=0}
 for(let i=shots.length-1;i>=0;i--){shots[i].life-=dt;if(shots[i].life<=0)shots.splice(i,1)}
}
