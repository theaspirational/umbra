// SPDX-License-Identifier: MPL-2.0
// Depth is a natural log, so equal finger ratios cover equal distances.
let depth=0,panX=0,panY=0,chart,dragged=false,pinch=null,multi=false;
// want is depth before it snaps to flight, so slow gestures still add up.
// loose means the view was dragged off the spirit and stays where it was put.
let want=0,loose=false,rejoin=false,tapped=null,slide=null;
const touches=new Map;
const free=()=>loose||depth>0,adrift=()=>loose||abs(depth)>.025,atHome=()=>port&&!adrift();
// Past the edge of the galaxy the view keeps opening, onto others like it.
const whole=()=>max(.0001,min((W-30)/(cols*span),(H-160)/(rows*span)))/4.5;
const deepest=()=>max(0,Math.log(scale/whole()));
const lensScale=()=>scale*exp(-depth);
const mixAt=z=>cl((1-z/scale)*1.45,0,1),middle=z=>{let m=mixAt(z);return H*((portrait?.56:.565)*(1-m)+.5*m)};
// How much of a detail is left while a square shrinks from b pixels to a.
const near=(a,b)=>cl((viewScale*span-a)/(b-a),0,1);
const lookWorld=()=>free()?adjacent(floor(cx/span+.5),floor(cy/span+.5)):stage;
function homeView(snap=false){
 depth=want=panX=panY=0;map=loose=rejoin=false;
 if(snap){cx=me.x;cy=me.y;viewScale=scale;mapMix=0}
}
function setDepth(v,x=W/2,y=H/2,fromX=x,fromY=y,drag=false){
 let held=free(),before=held?lensScale():viewScale;
 if(port&&!depth&&!loose)v+=Math.log(scale/viewScale);
 let a=(held?panX:cx)+(fromX-centX)/before,b=(held?panY:cy)+(fromY-(held?middle(before):centY))/before;
 let far=hypot(a-(x-W/2)/scale-me.x,b-(y-middle(scale))/scale-me.y)*scale>min(W,H)*.42;
 v=cl(v,port||loose?-1.3:-.86,deepest());
 // Out on the map a drag is only looking around. Near the spirit it lets go of it.
 if(v>1)loose=false;
 else if(drag||depth>0&&v<=.025&&far)loose=true;
 rejoin=false;depth=v;
 if(!loose&&abs(v)<=.025){if(port)depth=.03;else homeView()}
 want=v;if(!depth&&!loose)return;
 map=abs(depth)>.025;
 if(!free()){panX=me.x;panY=me.y;return}
 panX=a-(x-W/2)/lensScale();panY=b-(y-middle(lensScale()))/lensScale();
 boundCamera()
}
function boundCamera(){
 let z=lensScale();
 let q=max(0,1-whole()/z)*span/2,u=cols*q,v=rows*q;
 let x=gx(stage)*span,y=gy(stage)*span;
 panX=cl(panX+x,-u,u)-x;panY=cl(panY+y,-v,v)-y
}
function camera(dt){
 // A tap in a dragged view lets the spirit fly in, then the view goes along.
 if(loose&&rejoin&&depth<=.025&&(!target||hypot(me.x-panX,me.y-panY)*viewScale<min(W,H)*.25)){
  loose=rejoin=false;if(!map)homeView()
 }
 if(free()){depth=min(depth,deepest());boundCamera()}
 let k=1-exp(-dt*(dragged&&touches.size?26:9)),old=viewScale;
 let hub=port&&!free()?planetAt(port):0,z=depth||loose?lensScale():hub?fitHome():scale*(me.boost?.83:1);
 viewScale=exp(Math.log(max(old,.0001))*(1-k)+Math.log(z)*k);
 if(abs(viewScale-z)<z*.001)viewScale=z;
 mapMix=mixAt(viewScale);centY=middle(viewScale);
 let a=free()?panX:hub?hub.x:me.x+me.vx*.17,b=free()?panY:hub?hub.y+(centY-H/2+hubLift())/z:me.y+me.vy*.17;
 // Re-centre early on the way back in so a distant pan cannot whip past.
 let gap=1/z-1/old,stick=free()&&abs(gap)>1e-9*abs(1/z)?1-(1/z-1/viewScale)/gap:free()||depth?k:1-exp(-dt*(viewScale<scale*.8?27:7));
 cx+=(a-cx)*stick;cy+=(b-cy)*stick
}
function two(){
 let [a,b]=touches.values();
 return {x:(a.x+b.x)/2,y:(a.y+b.y)/2,d:max(9,hypot(a.x-b.x,a.y-b.y))}
}
// Flying to a point starts at once: a second touch in the same place takes it
// back and turns into a zoom slide. Taps that open or grow something wait for it.
function tap(x,y){
 let act=touched(x,y),t=now();
 if(!act&&port){let p=spot(x,y);act=()=>flyTo(p)}
 tapped={x,y,t,act,back:[target,homing,pendingGate]};
 if(!act)flyTo(spot(x,y))
}
function lateTap(){
 let act=tapped?.act;
 if(act&&!touches.size&&now()-tapped.t>300){tapped=null;act()}
}
function startTouch(e){
 if(e.button!==0||visible||resting())return;
 let id=e.pointerId,x=e.clientX,y=e.clientY,last=tapped;
 canvas.setPointerCapture(id);
 if(!touches.size)dragged=multi=false;
 touches.set(id,{x,y,sx:x,sy:y});
 tapped=null;
 if(touches.size>=2){dragged=multi=true;slide=null;pinch=two()}
 else if(last&&now()-last.t<=300&&hypot(x-last.x,y-last.y)<=40){
  slide=last;if(!last.act)[target,homing,pendingGate]=last.back
 }else last?.act?.()
}
function moveTouch(e){
 let id=e.pointerId,x=e.clientX,y=e.clientY,p=touches.get(id);
 if(!p)return;
 let a=p.x,b=p.y;p.x=x;p.y=y;
 if(touches.size>=2){
  let q=two();
  setDepth(want+2.18*Math.log(pinch.d/q.d),q.x,q.y,pinch.x,pinch.y);pinch=q
 }else if(slide){ // up comes closer, down backs away, around the touched point
  if(dragged)setDepth(want+(y-b)*10/max(H,600),p.sx,p.sy);
  else if(abs(y-p.sy)>14)dragged=true
 }else{
  if(hypot(x-p.sx,y-p.sy)>9)dragged=true;
  if(!multi&&dragged)setDepth(want,x,y,a,b,true)
 }
}
function endTouch(e){
 let id=e.pointerId,p=touches.get(id),s=slide;
 if(!p)return;
 touches.delete(id);slide=null;
 pinch=touches.size>=2?two():null;
 if(visible||e.type!=='pointerup'||touches.size||dragged)return;
 s?.act?.();
 if(!visible&&(s||hypot(e.clientX-p.sx,e.clientY-p.sy)<12))tap(p.sx,p.sy)
}
canvas.onpointerdown=startTouch;canvas.onpointermove=moveTouch;
canvas.onpointerup=canvas.onpointercancel=canvas.onlostpointercapture=endTouch;
canvas.onwheel=e=>{
 if(visible)return;
 e.preventDefault();
 setDepth(want+cl(e.deltaY*(e.deltaMode?.14:e.ctrlKey?.024:.005),-1.25,1.25),e.clientX,e.clientY)
};
// Below 30 pixels per tile composite a cached star field. Every point is
// the actual gate of a tile. Only the active pilots and route stay dynamic.
let chartRow=-49;
function buildChart(end=49){
 chart||=el(1212,1212);
 let b=chart.getContext('2d');
 for(let j=chartRow;j<=end;j++)for(let i=-50;i<=50;i++){
  let r=rng(Math.imul((j+60)*101+i+99,0x56a8715)),u=i+r()-.5,v=j+r()-.5,x=12*(50.5+u),y=12*(49.5+v);
  let d=hypot(u,v),a=atan2(v,u);
  // Gate locations are real. Diffuse light and companion stars break
  // the visual cadence of the addresses, especially at low resolution.
  let t=d*.42+.35*sin(a*3+d*.1)+.8*r();
  let arm=(.5+.5*cos(t))**3,edge=cl((47-d)/20,.0,1);if(d>47)continue;
  let w=(.1+.84*arm+.39*r())*edge,hot=exp(-d*.07);w=min(1,w+hot*.75);
  let col=hot>.37?'#ffcf94':sin(a*3+.12*d)>.09?'#89b5ff':'#92ffdf';
  b.globalAlpha=.07+.69*w;
  b.fillStyle=lights[floor(r()*5)];
  b.beginPath();b.arc(x,y,.75+r()*.9+w*.65,0,T);b.fill();
  if(w>.41)flare(x,y,15+12*r(),col,.24*w,19,b);
  for(let l=0;l<floor(7*w);l++){
   let xx=x+(r()-.5)*38,yy=y+(r()-.5)*38;
   b.fillStyle=l%2?col:'#dadbff';b.globalAlpha=r()*.67*w;
   b.fillRect(xx,yy,1.3+r(),1.2+r())
  }
  if(w>.92&&r()<.31){b.globalAlpha=.84;glitter(b,x,y,6+r()*8,col)}
 }
 chartRow=max(chartRow,end+1)
}
const clusters=[];
function cluster(k,v){
 let id=k*4+v,img=clusters[id];
 if(img)return img;
 img=clusters[id]=el(144,144);
 let b=img.getContext('2d'),r=rng(id*9751+77);
 flare(72,72,56,lights[k],.82,56,b);b.fillStyle=lights[k];
 for(let j=0;j<18;j++){
  let t=j*2.4+id,d=j?(r()*.25+.05)*205:0;
  b.globalAlpha=j?.6:1;b.beginPath();b.arc(72+d*cos(t),72+d*sin(t)*.75,j?1+r()*1.6:6,0,T);b.fill()
 }
 return img
}
function awakened(size){
 c.save();c.globalCompositeOperation='lighter';
 for(let [n,k] of litCount){
  if(!k)continue;
  let p=courseEnd(n),w=waygate(n),x=sx(p.x+w.x),y=sy(p.y+w.y),f=min(1,.3+k/900);
  if(edge(x,y,-90))continue;
  flare(x,y,(11+size*.5)*(.6+f),lights[zone(n)],.55+.45*f);
  glitter(c,x,y,(5+size*.05)*(.6+f),'#fff2d0')
 }
 c.restore()
}
function universeMap(size){
 if(size<100){
  if(chartRow<50)buildChart();
  c.save();c.globalAlpha=cl((100-size)/76,0,1);
  let u=cols*size,x=sx(-gx(stage)*span),y=sy(-gy(stage)*span);
  c.drawImage(chart,x-u/2,y-u/2,u,u);
  if(size<16)for(let i=1;i<13;i++){ // other suns, each with worlds of its own
   let a=i*2.4,d=u*(.72+i*.17),z=u*(.34+.3*abs(sin(i*7))),X=x+cos(a)*d,Y=y+sin(a)*d,g=['#ffb25e','#9fc4ff','#ff7f6a','#ffe9b8'][i%4];
   c.save();c.globalAlpha*=cl((16-size)/9,0,1);c.translate(X,Y);c.rotate(i*1.7);c.scale(1,.5+.45*abs(cos(i*3)));c.globalAlpha*=.55;c.drawImage(chart,-z/2,-z/2,z,z);c.globalAlpha/=.55;flare(0,0,z*.16,g,.9);glitter(c,0,0,3+z*.035,g);c.restore()
  }
  c.restore();
  if(size<60)drawSun(size);
  if(size<90)drawRings(x,y,size);heatLine(x,y,size)
 }
 if(size>19){
  let a=cl((size-19)/23,0,1),f=cl((260-size)/94,0,1);
  eachWorld(40,(n,u,v)=>{
   let p=waygate(n),x=sx(u+p.x),y=sy(v+p.y),k=zone(n),col=lights[k];
   if(edge(x,y,-55))return;
   local(x,y);c.globalAlpha=a*f*(.3+.7*deepOf(n));
   if(n!==stage||size<132){
    c.drawImage(cluster(k,n&3),-size*.35,-size*.35,size*.7,size*.7);
    if(size>104)label(titleOf(n),0,19,11,col,'center',600)
   }
   done()
  })
 }
 awakened(size);
}
// Iterate visible square addresses, including neighbours before crossing.
function eachWorld(pad,visit){
 let dx=(W/2+pad)/viewScale,dy=(max(centY,H-centY)+pad)/viewScale;
 let u=gx(stage),v=gy(stage);
 let l=max(-9-u,round((cx-dx)/span)),r=min(9-u,round((cx+dx)/span));
 for(let j=max(-9-v,round((cy-dy)/span));j<=min(9-v,round((cy+dy)/span));j++)
  for(let i=l;i<=r;i++){let n=adjacent(i,j);if(inside(n))visit(n,i*span,j*span)}
}
function markers(m){
 let x=sx(me.x),y=sy(me.y);
 if(target){
  let u=sx(target.x),v=sy(target.y);
  ray(me,target,ice,1.1,.7);
  if(m<1&&edge(u,v,22))guide(target,ice,meters(distance(me,target)));
  arc(u,v,10-3*m+(1-m)*sin(age*4)*2,null,m>.5?white:ice,1+.4*m);
  c.globalAlpha=m;arc(u,v,2,white);c.globalAlpha=1
 }
 if(!m||edge(x,y,-12))return;
 c.save();c.globalAlpha=m;flare(x,y,26,ice,.8);arc(x,y,8,'#021017',ice,1.4);
 local(x,y,me.a);path([5,0,-3,-3,-2,0,-3,3],white);done();c.restore()
}
