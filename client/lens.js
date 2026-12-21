// SPDX-License-Identifier: MPL-2.0
// Depth is a natural log, so equal finger ratios cover equal distances.
let tracking=0,depth=0,panX=0,panY=0,chart,dragged=false,pinch=null,multi=false;
const touches=new Map;
const whole=()=>max(.0001,min((W-30)/(cols*span),(H-160)/(rows*span)));
const deepest=()=>max(0,Math.log(scale/whole()));
const lensScale=()=>scale*exp(-depth);
function homeView(snap=false){
 tracking=depth=0;map=false;lastTap=null;panX=panY=0;
 if(snap){cx=me.x;cy=me.y;viewScale=scale;mapMix=0}
}
function setDepth(v,x=W/2,y=H/2,fromX=x,fromY=y){
 if(!publicMode)return;
 tracking=0;
 let before=depth>0?lensScale():viewScale;
 let a=(depth>0?panX:cx)+(fromX-centX)/before,b=(depth>0?panY:cy)+(fromY-centY)/before;
 depth=cl(v,-.86,deepest());lastTap=null;
 map=abs(depth)>.025;
 if(!map){homeView();return}
 if(depth<0){panX=me.x;panY=me.y;return}
 panX=a-(x-W/2)/lensScale();panY=b-(y-H/2)/lensScale();
 boundCamera()
}
function boundCamera(){
 let z=lensScale();
 let u=max(0,(cols*span-(W-30)/z)/2),v=max(0,(rows*span-(H-160)/z)/2);
 let x=gx(stage)*span,y=gy(stage)*span;
 panX=cl(panX+x,-u,u)-x;panY=cl(panY+y,-v,v)-y
}
function locateWorld(n){
 if(!publicMode)return;
 let p=courseEnd(n);
 setDepth(Math.log(scale*span/85));panX=p.x;panY=p.y;tracking=n;boundCamera()
}
function camera(dt){
 if(depth>0){depth=min(depth,deepest());boundCamera()}
 let k=1-exp(-dt*(pinch?26:9)),old=viewScale;
 let z=depth?lensScale():scale*(me.boost?.83:1);
 viewScale=exp(Math.log(max(old,.0001))*(1-k)+Math.log(z)*k);
 if(abs(viewScale-z)<z*.001)viewScale=z;
 mapMix=cl((1-viewScale/scale)*1.45,0,1);
 centY=H*((portrait?.56:.565)*(1-mapMix)+.5*mapMix);
 let a=depth>0?panX:me.x+me.vx*.17,b=depth>0?panY:me.y+me.vy*.17;
 // Re-centre early on the way back in so a distant pan cannot whip past.
 let stick=depth?k:1-exp(-dt*(viewScale<scale*.8?27:7));
 cx+=(a-cx)*stick;cy+=(b-cy)*stick
}
function two(){
 let [a,b]=touches.values();
 return {x:(a.x+b.x)/2,y:(a.y+b.y)/2,d:max(9,hypot(a.x-b.x,a.y-b.y))}
}
function startTouch(e){
 if(e.button!==0||visible)return;
 let id=e.pointerId,x=e.clientX,y=e.clientY;
 canvas.setPointerCapture(id);
 if(!publicMode){press=id;aim(x,y);return}
 if(!touches.size)dragged=multi=false;
 touches.set(id,{x,y,sx:x,sy:y});
 if(touches.size>=2){dragged=multi=true;lastTap=null;pinch=two()}
}
function moveTouch(e){
 let id=e.pointerId,x=e.clientX,y=e.clientY,p=touches.get(id);
 if(!publicMode&&id===press&&e.buttons){aim(x,y);return}
 if(!p)return;
 let a=p.x,b=p.y;p.x=x;p.y=y;
 if(touches.size>=2){
  let q=two();
  setDepth(depth+2.18*Math.log(pinch.d/q.d),q.x,q.y,pinch.x,pinch.y);pinch=q
 }else{
  if(hypot(x-p.sx,y-p.sy)>9)dragged=true;
  if(!multi&&dragged&&depth>0)setDepth(depth,x,y,a,b)
 }
}
function endTouch(e){
 let id=e.pointerId,p=touches.get(id);
 if(!p)return;
 touches.delete(id);
 pinch=touches.size>=2?two():null;
 if(!visible&&e.type==='pointerup'&&!touches.size&&!dragged&&hypot(e.clientX-p.sx,e.clientY-p.sy)<12)aim(e.clientX,e.clientY)
}
canvas.onpointerdown=startTouch;canvas.onpointermove=moveTouch;
canvas.onpointerup=canvas.onpointercancel=canvas.onlostpointercapture=endTouch;
canvas.onwheel=e=>{
 if(visible||!publicMode)return;
 e.preventDefault();
 setDepth(depth+cl(e.deltaY*(e.deltaMode?.14:e.ctrlKey?.024:.005),-1.25,1.25),e.clientX,e.clientY)
};
// Below 30 pixels per tile composite a cached star field. Every point is
// the actual gate of a tile. Only the active pilots and route stay dynamic.
function buildChart(){
 chart=el(cols*12,rows*12);
 let b=chart.getContext('2d');
 for(let j=-49;j<=49;j++)for(let i=-50;i<=50;i++){
  let n=tile(i,j),p=waygate(n),r=rng(Math.imul(n+99,0x56a8715));
  let x=12*(50.5+i+p.x/span),y=12*(49.5+j+p.y/span);
  let u=i+p.x/span,v=j+p.y/span,d=hypot(u,v),a=atan2(v,u);
  // Gate locations are real. Diffuse light and companion stars break
  // the visual cadence of the addresses, especially at low resolution.
  let t=4*a-d*.4+sin(v*.27)+.7*sin(u*.21)+1.25*r();
  let arm=(.5+.5*cos(t))**3,edge=cl((49-d)/20,.014,1);
  let w=(.14+.84*arm+.39*r())*edge,hot=exp(-d*.095);
  let col=hot>.37?'#ffcf94':sin(a*3+.12*d)>.09?'#89b5ff':'#92ffdf';
  b.globalAlpha=.07+.69*w;
  b.fillStyle=lights[zone(n)];
  b.beginPath();b.arc(x,y,.75+r()*.9+w*.65,0,T);b.fill();
  if(w>.41)flare(x,y,15+12*r(),col,.24*w,19,b);
  for(let l=0;l<floor(7*w);l++){
   let xx=x+(r()-.5)*38,yy=y+(r()-.5)*38;
   b.fillStyle=l%2?col:'#dadbff';b.globalAlpha=r()*.67*w;
   b.fillRect(xx,yy,1.3+r(),1.2+r())
  }
  if(w>.92&&r()<.31){b.globalAlpha=.84;glitter(b,x,y,6+r()*8,col)}
 }
}
function universeMap(size){
 if(size<100){
  if(!chart)buildChart();
  c.save();c.globalAlpha=cl((100-size)/76,0,1);
  c.drawImage(chart,sx((-50.5-gx(stage))*span),sy((-49.5-gy(stage))*span),101*size,99*size);c.restore()
 }
 if(size>19){
  let a=cl((size-19)/23,0,1),f=cl((260-size)/94,0,1);
  eachWorld(40,(n,u,v)=>{
   let p=waygate(n),x=sx(u+p.x),y=sy(v+p.y),k=zone(n),col=lights[k];
   if(edge(x,y,-55))return;
   local(x,y);c.globalAlpha=a*f;
   if(n!==stage||size<132){
    let r=rng(n*9751371);
    flare(0,0,min(27,size*.31),col,.82);
    arc(0,0,min(3,size*.06),col);
    for(let j=0;j<17;j++){
     let t=j*2.4+n,d=(r()*.25+.05)*size;
     arc(d*cos(t),d*sin(t)*.75,.43+r()*.7,col+'99')
    }
    if(size>104)label(titleOf(n),0,19,11,col,'center',600)
   }
   done()
  })
 }
 if(tracking){
  let p=courseEnd(tracking),x=sx(p.x),y=sy(p.y);
  arc(x,y,16,null,pink,1.4);
  label(titleOf(tracking),x,y-28,13,pink,'center',600)
 }
 for(let p of roster.values()){
  if(!p.at||p.at===stage)continue;
  let q=courseEnd(p.at),w=waygate(p.at),x=sx(q.x+w.x),y=sy(q.y+w.y);
  if(!edge(x,y,-8)){arc(x,y,3,pink);arc(x,y,6,null,pink+'ac')}
 }
}
// Iterate visible square addresses, including neighbours before crossing.
function eachWorld(pad,visit){
 let dx=(W/2+pad)/viewScale,dy=(max(centY,H-centY)+pad)/viewScale;
 let u=depth>0?gx(stage):0,v=depth>0?gy(stage):0;
 let l=max(-50-u,round((cx-dx)/span)),r=min(50-u,round((cx+dx)/span));
 for(let j=max(-49-v,round((cy-dy)/span));j<=min(49-v,round((cy+dy)/span));j++)
  for(let i=l;i<=r;i++)visit(adjacent(i,j),i*span,j*span)
}
function markers(){
 let x=sx(me.x),y=sy(me.y);
 if(target){
  ray(me,target,ice,1,.67);
  let u=sx(target.x),v=sy(target.y);
  arc(u,v,7,null,white,1.4);arc(u,v,2,white)
 }
 for(let p of nearby.values())arc(sx(p.x),sy(p.y),3,pink);
 if(edge(x,y,-12))return;
 flare(x,y,26,ice,.8);arc(x,y,8,'#021017',ice,1.4);
 local(x,y,me.a);path([5,0,-3,-3,-2,0,-3,3],white);done()
}
