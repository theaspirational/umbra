// SPDX-License-Identifier: MPL-2.0
'use strict';
const $=s=>document.getElementById(s),canvas=$('view'),c=canvas.getContext('2d',{alpha:true});
const {PI,abs,cos,sin,max,min,sqrt,exp,atan2,hypot,round,floor}=Math,T=2*PI,cl=(a,l,h)=>min(h,max(l,a)),digits=n=>('0'+n).slice(-2);
const gold='#ffbe71',ice='#72f3ff',white='#f3f8ff',sub='#a4b4cb',pink='#ff92b1',dark='rgba(6,13,25,.81)';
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
function spaced(s,x,y,size,gap,col){
 c.font='600 '+size+'px Arial,"DejaVu Sans",sans-serif';c.textBaseline='middle';c.textAlign='left';c.fillStyle=col;
 for(let i=0;i<s.length;i++){c.fillText(s[i],x,y);x+=c.measureText(s[i]).width+gap}
}
function local(x,y,a=0,s=1){c.save();c.translate(x,y);if(a)c.rotate(a);if(s!=1)c.scale(s,s)}
function done(){c.restore()}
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
let W=0,H=0,dpr=1,portrait=false,compact=false,desktop=true,scale=1,sky,artist,skyTicket=0,skyTimer,skyReady=false,skyArgs;
let stage=1,bits=0,mission=[],seedLevel=0;
const names=['__TITLE__','Glass Ocean','Rose Mist','Verdant Arc','Twilight Rim'];
const me={x:0,y:0,vx:0,vy:0,a:-.58,boost:false,energy:1,cd:0,trail:[],signal:0};
const team=new Map;
let stamp=0,age=0,clock=0,cx=0,cy=0,viewScale=1,centX,centY,gate=false,warp=0,shots=[],target=null,follow=false,moved=false;
let keys=new Set,press=null,boostFinger=null,map=false,mapMix=0,low=false,quiet=false,muted=true,flash='',notice=0,light=0,elapsed=0;
let skyShift='',frameCount=0,fps=0,stat='',guides=[];
const reduced=matchMedia('(prefers-reduced-motion: reduce)').matches;
const coarse=matchMedia('(pointer: coarse)').matches;
const distance=(a,b)=>hypot(a.x-b.x,a.y-b.y);
function beacons(id){
 let angle=id===1?0:id*1.825,ra=rng(71651+id*37171);
 let coords=__POINTS__;
 return coords.map(([x,y],i)=>{let a=id===1?0:angle+ra()*.36,k=id===1?1:.95+ra()*.6;return {x:round((x*cos(a)-y*sin(a))*k),y:round((y*cos(a)+x*sin(a))*k),i}});
}
function sector(id){
 mission=beacons(id);stage=id;bits=0;gate=false;map=false;seedLevel=id;
}
sector(1);
function makeSky(){
 const big=cl(1.28*dpr,.9,1.9),pad=1.115,sw=round(W*pad),sh=round(H*pad);
 const f=min(big,sqrt((low?910000:2080000)/(sw*sh)));
 const unit=min(H,W*1.55),px=sw/2-W*(portrait?.49:.423),py=sh/2+H*(portrait?.397:.55);
 const x=sw/2+W*(portrait?.11:.15),y=sh/2-H*(portrait?.175:.16);
 const radius=min(W*(portrait?.186:.13),H*.148),rad=min(.396*H,W*.375);
 skyArgs=[x,y,radius,px,py,rad,sw,sh];
 function params(k,quick){return [round(sw*k),round(sh*k),x*k,y*k,radius*k,px*k,py*k,rad*k,stage+__OFFSET__,quick]}
 const ticket=++skyTicket;
 function compose(A,[w,h],detail){
  if(ticket!==skyTicket)return;
  const bg=el(w,h),b=bg.getContext('2d',{alpha:false}),q=w/sw;
  let im=b.createImageData(w,h);im.data.set(A);b.putImageData(im,0,0);
  b.scale(q,q);const rr=rng(276381+1367*stage);
  let count=min(28500,floor(sw*sh*.012));
  for(let i=0;i<count;i++){
   let u=rr()*sw,v=rr()*sh,mag=rr(),p=rr();
   if((u-x)**2+(v-y)**2<radius**2*1.08||(u-px)**2+(v-py)**2<rad**2)continue;
   let a=powStar(mag);
   b.fillStyle=p>.92?'#ffe6cb':p>.36?'#e1eeff':'#a1d6ff';
   b.globalAlpha=.14+.82*a;
   let l=.35+a*1.1;
   b.fillRect(u,v,l,l);
   if(mag>.995)glitter(b,u,v,rr()*7+2,p>.55?'#b6deff':'#ffcca3');
   else if(mag>.968)flare(u,v,rr()*3+1,'#a0dfff',.5,3,b);
  }
  b.globalAlpha=1;
  let vignette=b.createLinearGradient(0,0,0,sh);
  vignette.addColorStop(0,'#01061191');vignette.addColorStop(.26,'#01061100');vignette.addColorStop(.69,'#01061100');vignette.addColorStop(1,'#020711de');
  b.fillStyle=vignette;b.fillRect(0,0,sw,sh);
  bg.className='deep';bg.setAttribute('aria-hidden','true');
  if(sky)sky.remove();
  canvas.before(bg);
  sky=bg;skyReady=detail;skyShift='';
 }
 const pw=min(f,.58,390/sw,360/sh);
 if(!sky||seedLevel!==sky.sector){let small=params(pw,true);compose(universe(...small),small,false);sky.sector=stage}
 let args=params(f,false);
 if(artist)artist.terminate();
 try{
  let url=URL.createObjectURL(new Blob(['const paint='+universe.toString()+';onmessage=e=>{let a=paint(...e.data);postMessage(a,[a.buffer])}'],{type:'text/javascript'}));
  artist=new Worker(url);URL.revokeObjectURL(url);
  const job=artist;
  job.onmessage=e=>{if(ticket!==skyTicket||job!==artist)return;compose(e.data,args,true);job.terminate();artist=null;sky.sector=stage};
  artist.onerror=()=>{if(ticket===skyTicket)fallback()};artist.postMessage(args)
 }catch(e){fallback()}
 function fallback(){setTimeout(()=>{if(ticket!==skyTicket)return;let a=params(min(f,sqrt(840000/(sw*sh))),false);compose(universe(...a),a,true);sky.sector=stage},30)}
}
function powStar(m){return m*m*m*m*m}
function resize(reset=true){
 W=innerWidth;H=innerHeight;portrait=W<H*.93;compact=W<750||H<510;desktop=!coarse&&!compact;
 dpr=min(low?1.05:2,devicePixelRatio||1,sqrt((low?1350000:3100000)/(W*H)));
 canvas.width=round(W*dpr);canvas.height=round(H*dpr);
 c.setTransform(dpr,0,0,dpr,0,0);c.lineJoin='round';c.lineCap='round';
 scale=cl(min(H/765,W/(portrait?664:1150)),.49,1.48);
 centX=W*.5;centY=H*(portrait?.56:.565);
 clearTimeout(skyTimer);
 if(reset&&sky)skyTimer=setTimeout(makeSky,200);else makeSky();
}
const rocks=[],dust=[],stones=[];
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
function space(){
 let r=rng(10285);
 for(let i=0;i<11;i++){
  let image=stone(i);stones.push(image);
  if(window.createImageBitmap)createImageBitmap(image).then(bitmap=>stones[i]=bitmap).catch(()=>{})
 }
 for(let i=0;i<710;i++){
   let x=r()*1.4-.2,y=r()*1.4-.2;
   if(i%3!==0)y=.96-.335*x+(r()-.5)*.26*r()+(x-.55)**2*.52;
   let k=r()**7;rocks.push([x,y,1.8+r()*3+k*12,.048+r()*.24,r()*.95-.55])
 }
 for(const q of [[.917,.672,65,.21,-.4],[.773,.741,32,.26,.25],[.03,.38,48,.17,-.16],[.227,.316,23,.21,.22],[.365,.872,39,.095,-.26],[.994,.59,31,.13,.13],[.656,.816,21,.13,-.49]])rocks.push(q);
 for(let i=0;i<615;i++)dust.push([r(),r(),r(),r()])
}
function mod(x,y){return (x%y+y)%y}
function bg(){
 let dx=W*.051*Math.tanh(cx/1750),dy=H*.051*Math.tanh(cy/1680);
 let shift='translate3d('+(-dx).toFixed(2)+'px,'+(-dy).toFixed(2)+'px,0)';
 if(shift!==skyShift)sky.style.transform=skyShift=shift;
 c.clearRect(0,0,W,H);
 const kx=W*1.4,ky=H*1.4,depth=cl(scale,.68,1.41);
 for(let j=low?260:0;j<rocks.length;j++){
   let [u,v,s,k,a]=rocks[j],w=mod(u*kx/1.4-cx*k*depth+.2*W,kx)-.2*W,h=mod(v*H-cy*k*depth+.2*H,ky)-.2*H;
   if(w< -72||h< -72||w>W+72||h>H+72)continue;
   let t=s*depth;
   if(j<710){
    if(t<4){c.fillStyle=j%3?'#090d17b0':'#e9cab460';c.fillRect(w,h,t*.59,t*.49)}
    else{
     t*=.56;
     path([w-t,h,w-.43*t,h-.53*t,w+.4*t,h-.76*t,w+t,h+.26*t,w+.05*t,h+.78*t,w-.63*t,h+.57*t],'#060b15cf');
     path([w-.43*t,h-.53*t,w+.4*t,h-.76*t,w+.7*t,h-.26*t,w+.28*t,h-.52*t],j%3?'#ad735e91':'#74859d80')
    }
    continue
   }
   local(w,h,a+.15*sin(age*.085+j));c.globalAlpha=s>15?.96:.69;c.drawImage(stones[j%11],-t,-t,t*2,t*2);done()
 }
 let len=warp*1.9+min(1,hypot(me.vx,me.vy)/700)*.64;
 c.strokeStyle='#c2f6ff87';c.lineWidth=1;c.beginPath();
 for(let j=0;j<dust.length;j+=low?2:1){
  let [u,v,z,t]=dust[j],k=.09+z*z*.8;
  let x=mod(u*W-cx*k*scale+age*.48,W),y=mod(v*H-cy*k*scale,H);
  if(len>.18&&!reduced&&j%2){
   let a=warp>0?atan2(y-centY,x-centX):atan2(me.vy,me.vx);
   let nl=(len*z*z*33+1)*(warp>0?min(1,hypot(y-centY,x-centX)/300):1);
   c.moveTo(x,y);c.lineTo(x+cos(a)*nl,y+sin(a)*nl)
  }else{
   if(z>.938&&t>.62){c.globalAlpha=.73+.26*sin(age*1.7+u*19);glitter(c,x,y,t*7,'#83dfff');c.globalAlpha=1}
   else{c.fillStyle=j%3?'#d2e7ff9c':'#ffd6a68c';c.fillRect(x,y,k*1.8+.2,k*1.8+.2)}
  }
 }
 c.stroke();
 if(mapMix>.01){c.fillStyle='rgba(0,7,16,'+mapMix*.64+')';c.fillRect(0,0,W,H)}
}
const palettes=[['#72f3ff','#01cfff','#1579ff'],['#ffa5cb','#ff438c','#ef2963']];
function ship(p,isSelf){
 if(publicMode)return spirit(p,isSelf);
 let k=isSelf?0:1;
 let [color,jet,hot]=palettes[k],x=sx(p.x),y=sy(p.y),a=p.a,L=hypot(p.vx,p.vy);
 let sz=cl(scale,.77,1.4)*(1-.6*mapMix);
 if(x< -80||y< -80||x>W+80||y>H+80)return;
 let list=p.trail;
 if(!reduced&&mapMix<.8&&L>12&&list.length>1){
  c.save();c.globalCompositeOperation='lighter';c.lineCap='round';
  for(let j=1;j<list.length;j++){
   let v=list[j],u=list[j-1],f=j/list.length;
   for(let s=-1;s<=1;s+=2){
    let i=sz*9*s;
    let ox=sx(u.x)-sin(u.a)*i,oy=sy(u.y)+cos(u.a)*i;
    let nx=sx(v.x)-sin(v.a)*i,ny=sy(v.y)+cos(v.a)*i;
    c.globalAlpha=f*.32;c.strokeStyle=hot;c.lineWidth=sz*7*f;c.beginPath();c.moveTo(ox,oy);c.lineTo(nx,ny);c.stroke();
    c.globalAlpha=f*.94;c.strokeStyle=color;c.lineWidth=sz*2.3*f;c.stroke()
   }
  }c.restore()
 }
 local(x,y,a,sz);
 flare(-10,1,65,hot,.31);
 let fuel=(p.boost?105:37)+min(L/10,20)+sin(age*22)*2;
 c.globalCompositeOperation='lighter';
 for(let s=-1;s<2;s+=2){
  let t=s*9;
  let g=c.createLinearGradient(-fuel-18,0,-16,0);
  g.addColorStop(0,hot+'00');g.addColorStop(.56,hot+'8a');g.addColorStop(.9,jet);g.addColorStop(1,'white');
  flare(-20-fuel*.3,t,fuel*.89,jet,.46,9);path([-14,t+2.6,-22-fuel,t,-14,t-2.6],g);
  path([-18,t+1.5,-23-fuel*.72,t,-18,t-1.5],'#ffffffef');
  flare(-19,t,17,jet,1,7)
 }
 c.globalCompositeOperation='source-over';
 // Titanium wings, dark intakes, glass canopy and two vectoring nozzles.
 let trim=rankAt(isSelf?level():p.level||1);
 if(trim)for(let s of [-1,1]){
  path([-4,s*10,-28,s*(23+3*trim),-20,s*13],tint[trim]);
  flare(-27,s*(23+3*trim),13,tint[trim],.86)
 }
 path([36,0,-26,26,-18,6,-23,0,-18,-6,-26,-26],'#071225');
 for(let s of [-1,1]){
  c.save();c.scale(1,s);
  path([22,2,-27,26,-21,11,-8,4],'#727e99');
  path([22,2,-26,24,-11,10],'#f1f5fa');
  path([-10,6,-26,25,-17,8],'#344664');
  path([-24,22,-21,16,-14,14],color);
  path([-19,5,-7,3,-4,10,-17,13,-22,11,-22,7],'#16273d');
  path([-17,6,2,5,-8,10,-18,10],'#d3e6f0');
  path([-17,10,2,6,-16,13],'#516382');
  path([-21,6,-18,6,-18,12,-21,12],jet);path([-20,6,-19,6,-19,12,-20,12],'#f2ffff');
  path([37,0,-15,1,-19,6,-1,7],s==1?'#8595ab':'#fdf7f0');
  path([35,0,-3,3,-15,1],s==1?'#e1e8eb':'white');
  path([-4,3,-8,6,-17,5],jet);
  path([21,0,5,3.5,-3,2,-5,0],'#0c2141');
  path([16,0,5,2,-1,1],s==1?jet:color);
  c.restore()
 }
 path([0,0,-18,3,-14,0,-18,-3],'#455673');
 path([-7,0,-18,1,-19,0,-18,-1],color);
 flare(-23,9,10,jet,.95);flare(-23,-9,10,jet,.95);flare(32,0,5,'#ffffff',.8);
 done();
 if(mapMix<.45){
  let txt=isSelf?'YOU':p.public?pilotName(p.id):call(p.id);
  let tw=isSelf?36:p.public?107:85,ly=y+44*sz;
  if(!isSelf&&abs(x-sx(me.x))<75&&abs(y-sy(me.y))<78)ly=y-45*sz;
  box(x-tw/2,ly-10,tw,20,5,'#030b19c7',color+'5a');
  label(txt,x,ly+.5,10,color,'center',700,true);
 }else arc(x,y,13,null,color+'99')
}
function sx(x){return centX+(x-cx)*viewScale}
function sy(y){return centY+(y-cy)*viewScale}
function edge(x,y,r=0){return x<r||y<r||x>W-r||y>H-r}
function guide(p,color,labelText){
 let x=sx(p.x),y=sy(p.y),u=sx(me.x),v=sy(me.y);
 if(!edge(x,y,p===artifact?46:p.i!=null?0:24)||mapMix>.5)return;
 let dx=x-u,dy=y-v,a=atan2(dy,dx);
 let tx=cl(u,55,W-55),ty=cl(v,84,H-85);
 let t=min((dx>0?W-45-tx:45-tx)/(dx||.01),(dy>0?H-115-ty:85-ty)/(dy||.01));
 if(!dx||!dy)t=dx?(dx>0?W-45-tx:45-tx)/dx:(dy>0?H-115-ty:85-ty)/dy;
 let px=tx+dx*t,py=ty+dy*t;
 if(py<210&&px<255)py=min(compact?201:229,H*.5);
 guides.push({x:px,y:py,p});
 local(px,py,a);
 flare(0,0,18,color,.5);path([10,-5,16,0,10,5],null,color,1.7);done();
 if(p===artifact)hexagon(px,py,6,color);
 else if(p.i!=null)diamond(px,py,5,color,true);
 else arc(px,py,5,null,color,1.8)
 label(labelText,px,py+17,10,color,'center',600,true)
}
function beacon(p){
 let x=sx(p.x),y=sy(p.y),lit=!!(bits&1<<p.i),t=age*.89+p.i,z=cl(scale,.77,1.3)*(1-mapMix*.34),g=lit?ice:gold;
 if(edge(x,y,-76)||!lit&&mapMix<.1&&edge(x,y))return;
 local(x,y,0,z);
 let r=26+sin(t*3)*2;
 flare(0,0,78,g,lit?.39:.73);
 arc(0,0,r+6,null,g+'3b');
 for(let i=0;i<3;i++){
  let a=i*T/3+t*.45;
  arc(0,0,r,null,g+'c0',1.8,a,a+.85);
  arc(cos(a)*r,sin(a)*r,1.5,white);
 }
 if(!lit){
  local(0,0,t*.32);
  path([0,-18,15,0,0,18,-15,0,0,-18],'#4b2002a1',gold,1.5);done();
  path([0,-13,7.5,0,0,13,-7.5,0],gold);
  path([0,-13,0,13,-7.5,0],white);glitter(c,0,0,16,'#ffe6a0');
 }else path([-9,0,-2,7,10,-8],null,white,3);
 done();
 if(mapMix>.35)return;
 if(!lit&&x>39&&x<W-39&&y>16&&y<H-70){
  c.save();c.shadowColor='#000';c.shadowBlur=3;
  label('Beacon '+(p.i+1),x,y+z*43,12,white,'center',600);
  label(meters(distance(me,p)),x,y+z*43+16,11,g,'center',600,true);c.restore()
 }
}
function portal(){
 const x=sx(0),y=sy(0);
 if(edge(x,y,-125))return;
 local(x,y,0,cl(scale,.72,1.5)*(1-.46*mapMix));
 flare(0,0,137,ice,.72);arc(0,0,52,'#061232d2');
 for(let j=0;j<16;j++){
  let a=age*(j%2?1:-1)+j;
  arc(0,0,19+j*2.9,null,j%3?ice+'99':'#ccdcffb6',2,a,a+1.52)
 }
 for(let j=0;j<83;j++){
  let a=j*61.3+age*1.5,r=mod(j*43-age*32,81);
  arc(r*cos(a),r*sin(a),1.1,white)
 }
 glitter(c,0,0,32,ice);label('GATE',0,86,12,ice,'center',700,true);done()
}
function ray(a,b,g,width=1,alpha=.55){
 let dx=sx(b.x)-sx(a.x),dy=sy(b.y)-sy(a.y);
 if(hypot(dx,dy)<42)return;
 local(sx(a.x),sy(a.y),atan2(dy,dx));c.globalAlpha=alpha;
 c.setLineDash([3,8]);c.lineDashOffset=-age*19;path([32,0,hypot(dx,dy)-32,0],null,g,width);done()
}
function nearest(){
 if(gate)return {x:0,y:0};
 let q=null,d=Infinity;
 for(let p of mission)if(!(bits&1<<p.i)&&distance(p,me)<d){d=distance(p,me);q=p}
 return q
}
// Tap the same symbol on the instrument panel even when the object is off screen.
function goal(){return findable()?artifact:nearest()}
function flyToGoal(){
 const p=goal();
 if(!p)return;
 map=false;follow=false;press=null;target=p
}
function world(){
 guides.length=0;bg();constellations();streaks();manta();places();
 let ally=teammate(),q=goal();
 if(mapMix>.02){
  c.save();c.globalAlpha=mapMix;
  for(let i=1;i<=5;i++)arc(sx(0),sy(0),300*i*viewScale,null,'#8abdd638');
  path([0,sy(0),W,sy(0)],null,'#98eff534');path([sx(0),0,sx(0),H],null,'#98eff534');c.restore()
 }
 if(q){
  const col=findable()?tint[q.grade]:gate?ice:gold;
  if(mapMix<.1&&!target){
   ray(me,q,col,1.15,.68);
   const x=sx(me.x),y=sy(me.y),dx=sx(q.x)-x,dy=sy(q.y)-y,d=hypot(dx,dy);
   if(d>83){
    local(x,y,atan2(dy,dx));
    const r=38+(min(150,d-40)-38)*(reduced?.5:mod(age*.73,1));
    path([r-5,-4,r,0,r-5,4],null,col,2);done()
   }
  }
  if(!findable())guide(q,col,meters(distance(q,me)))
 }
 if(target&&mapMix<.1){
  ray(me,target,ice,1.15,.77);
  arc(sx(target.x),sy(target.y),10+sin(age*4)*2,null,ice,1)
 }
 let last;
 for(let p of mission){
  if(bits&1<<p.i){if(last)ray(p,last,ice,1.25,.44);last=p}
  beacon(p)
 }
 if(gate)portal();
 drawRelic();
 for(let p of nearby.values()){
  if(airAlly===p&&resonance>0&&mapMix<.1)bridge(me,p);
  if(target===p)guide(p,pink,pilotName(p.id));
  ship(p,false)
 }
 if(ally){
   if(resonance>0&&mapMix<.1)bridge(me,ally);
   else if(distance(ally,me)<290&&mapMix<.1)ray(me,ally,pink,1,.52);
   guide(ally,pink,'Ally');ship(ally,false)
 }
 ship(me,true);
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
 if(light>.01){c.fillStyle='rgba(136,235,255,'+light*.31+')';c.fillRect(0,0,W,H)}
 if(mapMix>.6){box(W/2-103,H*.19-16,206,32,16,dark,'#8ed6f340');label('Choose a destination',W/2,H*.19,13,white,'center',600)}
}
/*MANTA*/
function ping(p,g,isBurst=false){
 if(!isBurst){if(age-wake>7||wakeSector!==stage)wake=age;wakeSector=stage}
 shots.push({x:p.x,y:p.y,r:isBurst?250:550,max:1.24,life:1.24,col:g,burst:isBurst});
 if(shots.length>12)shots.shift()
}
function alertMe(msg,t=2.6){flash=msg;notice=t}
function newBits(b){
 let add=b&~bits;
 if(!add)return;
 bits|=b;
 for(let p of mission)if(add&(1<<p.i)){ping(p,ice,true);bell([392,494,587,740,880][p.i],.64)}
 if(bits===31){gate=true;alertMe('Gate open · Fly to the center',4);bell(1175,1.8,.15)}
 else alertMe('Beacon lit · '+score()+' / 5',1.8);
}
function score(){let s=0;for(let i=0;i<5;i++)s+=(bits>>i)&1;return s}
function advance(id){
 if(id<=stage||id>9999)return;
 sector(id);mine=theirs=-1e5;resonance=0;warp=1;light=1;
 resetFlight(0,0);me.energy=1;me.cd=0;shots=[];me.trail=[];updateSky();alertMe('Sector '+series(stage)+'  ·  '+names[(stage-1)%5],3);
 for(let i=0;i<5;i++)bell(220*2**(i/4),1.2,i*.12);
}
function updateSky(){clearTimeout(skyTimer);skyTimer=setTimeout(makeSky,12)}
function resetFlight(x,y){
 me.x=cx=x;me.y=cy=y;me.vx=me.vy=0;me.trail.length=0;target=null;follow=false
}
function teammate(){return team.values().next().value}
function toFriend(){
 if(publicMode){
  let p=[...nearby.values()].sort((a,b)=>distance(me,a)-distance(me,b))[0];
  if(p)meetPublic(p.id);else panel('atlas');
  return
 }
 let f=teammate();if(!f){alertMe('Waiting for a pilot');return}
 map=false;follow=true;target=f;press=null;alertMe('Flying to your wingmate')
}
function pulse(){
 if(me.cd>.01)return;
 mine=performance.now();me.cd=2.4;me.signal=(me.signal+1)&255;ping(me,ice);bell(740,.55);bell(1109,.5,.16);scan();resonate();
 if(publicMode){airPulse=(airPulse+1)&255;airTick(true)}else broadcast(true)
}
function record(p,dt){
 if(hypot(p.vx,p.vy)<15){p.trail.length=0;return}
 p.trail.push({x:p.x-cos(p.a)*22*cl(scale,.77,1.4)/viewScale,y:p.y-sin(p.a)*22*cl(scale,.77,1.4)/viewScale,a:p.a,t:age});
 while(p.trail.length>2&&(p.trail[0].t<age-.43||p.trail.length>37))p.trail.shift()
}
function aim(x,y){
 let a=cx+(x-centX)/viewScale,b=cy+(y-centY)/viewScale;
 let snap=gate?[{x:0,y:0}]:mission.filter(p=>!(bits&1<<p.i));
 if(findable())snap.push(artifact);
 let nearest=max(map?21:36,scale*(map?18:41));
 for(let p of snap){let d=hypot(sx(p.x)-x,sy(p.y)-y);if(d<nearest){a=p.x;b=p.y;nearest=d}}
 let other=teammate();
 for(let p of nearby.values())if(hypot(sx(p.x)-x,sy(p.y)-y)<min(25,nearest)){meetPublic(p.id);return}
 if(other&&hypot(sx(other.x)-x,sy(other.y)-y)<min(23,nearest)){toFriend();return}
 for(let g of guides)if(hypot(g.x-x,g.y-y)<32){if(g.p.public){meetPublic(g.p.id);return}if(g.p===other){toFriend();return}a=g.p.x;b=g.p.y}
 target={x:cl(a,-2100,2100),y:cl(b,-2100,2100)};follow=false
}
function flight(dt){
 age+=dt;resonance=max(0,resonance-dt);notice-=dt;me.cd=max(0,me.cd-dt);warp=max(0,warp-dt*.68);light=max(0,light-2.3*dt);
 let x=+(keys.has('KeyD')||keys.has('ArrowRight'))-+(keys.has('KeyA')||keys.has('ArrowLeft'));
 let y=+(keys.has('KeyS')||keys.has('ArrowDown'))-+(keys.has('KeyW')||keys.has('ArrowUp'));
 let speed=248;
 if(x||y){target=null;map=false;follow=false}
 if(target){
  let d=distance(me,target),gap=follow?88:0;
  if(d<gap+7){target=null;follow=false}
  else{x=target.x-me.x;y=target.y-me.y;speed=min(speed,(d-gap)*5)}
 }
 let L=hypot(x,y);
 if(L>.05){x/=L;y/=L;moved=true}
 me.boost=!!((boostFinger!=null||keys.has('ShiftLeft')||keys.has('ShiftRight'))&&me.energy>.01);
 if(me.boost){me.energy=max(0,me.energy-dt*.287);if(speed===248)speed=660;if(!L){x=cos(me.a);y=sin(me.a)}}
 else if(me.energy>.01||(!keys.has('ShiftLeft')&&!keys.has('ShiftRight')&&boostFinger==null))me.energy=min(1,me.energy+dt*.18);
 let brake=target?(distance(me,target)-(follow?88:0)<125?17:7.8):!L?7:6.1;
 if(x||y){
  let a=atan2(y,x)-me.a;me.a+=atan2(sin(a),cos(a))*(1-exp(-dt*13))
 }
 let blend=1-exp(-dt*brake);me.vx+=(x*speed-me.vx)*blend;me.vy+=(y*speed-me.vy)*blend;
 me.x=cl(me.x+dt*me.vx,-2100,2100);me.y=cl(me.y+dt*me.vy,-2100,2100);
 if(abs(me.x)>=2100)me.vx=0;if(abs(me.y)>=2100)me.vy=0;
 if(hypot(me.vx,me.vy)<.35)me.vx=me.vy=0;
 for(let p of mission)if(!(bits&(1<<p.i))&&distance(p,me)<51){newBits(1<<p.i);broadcast(true)}
 salvage();crowd(dt);wander(dt);
 if(gate&&hypot(me.x,me.y)<68&&stage<9999){
  if(publicMode)jump(stage+1);else{advance(stage+1);broadcast(true)}
 }
 let other=teammate();
 if(other){
  let t=cl((performance.now()-other.heard)*.001,0,.21);
  let b=1-exp(-dt*14);
  other.x+=(other.tx+other.vx*t-other.x)*b;other.y+=(other.ty+other.vy*t-other.y)*b;
  other.a+=atan2(sin(other.ta-other.a),cos(other.ta-other.a))*b
 }
 mapMix+=((map?1:0)-mapMix)*(1-exp(-dt*10));
 let zoom=scale*(me.boost?.79:1),wide=min((W-96)/4400,(H-162)/4400);
 viewScale+=(zoom*(1-mapMix)+wide*mapMix-viewScale)*(1-exp(-dt*10));
 centY=H*((portrait?.56:.565)*(1-mapMix)+.5*mapMix);
 let stick=1-exp(-dt*7);
 cx+=((me.x+me.vx*.225)*(1-mapMix)-cx)*stick;
 cy+=((me.y+me.vy*.225)*(1-mapMix)-cy)*stick;
 if(stamp!==clock){stamp=clock;
  if(mapMix<.04){record(me,dt);if(other)record(other,dt)}
  else{me.trail.length=0;if(other)other.trail.length=0}
 }
 for(let i=shots.length-1;i>=0;i--){shots[i].life-=dt;if(shots[i].life<=0)shots.splice(i,1)}
}
