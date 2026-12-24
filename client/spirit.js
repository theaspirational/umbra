// SPDX-License-Identifier: MPL-2.0
// Version 1 cell layout. Cell indices are persistent IDs in a 64 by 64 sky.
const cell=4200/64,lights=['#ffda86','#77ffe1','#ff9bc1','#acff8a','#bfafff'];
const wisp={x:0,y:0,sector:0,next:0,star:null,dx:36,dy:-24,vx:0,vy:0};
let field=[],spark=null,sparkTime=0;
function prepareField(){
 let random=rng(0x56ca124^Math.imul(stage,7607));
 field=Array.from({length:4096},(_,i)=>({
  i,x:((i%64)+.16+random()*.68)*cell-2100,y:((i>>6)+.16+random()*.68)*cell-2100
 }));
 if(!wisp.sector)Object.assign(wisp,{dx:36,dy:-24,vx:0,vy:0});
 Object.assign(wisp,{sector:stage,x:me.x+wisp.dx,y:me.y+wisp.dy,star:null,next:age});
 spark=null
}
function cellsAround(x,y,rx,ry,visit){
 const index=x=>cl(floor((x+2100)/cell),0,63);
 let a=index(x-rx),b=index(x+rx),end=index(y+ry);
 for(let row=index(y-ry);row<=end;row++)
  for(let col=a;col<=b;col++)visit(field[(row<<6)+col])
}
function wander(dt){
 if(wisp.sector!==stage)prepareField();
 let a=skies.get(stage),p=wisp.star;
 if(p&&(lit(a,p.i)||distance(p,me)>205))p=wisp.star=null;
 if(moved&&!visible&&!p&&age>=wisp.next){
  let near=familiarLaw.wake.reach;
  cellsAround(me.x,me.y,near,near,s=>{
   let d=hypot(me.x+me.vx*.21-s.x,me.y+me.vy*.21-s.y);
   if(!lit(a,s.i)&&d<near){near=d;p=wisp.star=s}
  });
  wisp.next=age+.24
 }
 // Integrate a damped spring relative to the spirit. A new star only
 // nudges the orbit. A soft thread reaches the rest of the way.
 let q=age*.61,k=p?.25:0;
 let dx=49*cos(q)-me.vx*.076+(p?p.x-me.x:0)*k,dy=39*sin(q)-me.vy*.076+(p?p.y-me.y:0)*k;
 wisp.vx+=((dx-wisp.dx)*19-8.4*wisp.vx)*dt;
 wisp.vy+=((dy-wisp.dy)*19-8.4*wisp.vy)*dt;
 wisp.dx+=wisp.vx*dt;wisp.dy+=wisp.vy*dt;
 wisp.x=me.x+wisp.dx;wisp.y=me.y+wisp.dy;
 if(!p||age<wisp.next+.09||visible)return;
 let bit=new Uint8Array(512);bit[p.i>>3]=1<<(p.i&7);
 if(absorb(stage,bit)){
  stir(stage);
  spark=p;sparkTime=age;
  bell([330,392,440,494,659,784,880][p.i%7],1.3);
  const k=litCount.get(stage);
  if(k===1||k%64===0)alertMe(k===1?'First light · ✦ 1':'✦ '+k+' stars awake')
 }
 wisp.star=null;wisp.next=age+familiarLaw.wake.pause
}
function constellations(){
 if(wisp.sector!==stage)prepareField();
 let a=skies.get(stage),col=lights[zone(stage)],z=viewScale;
 c.save();c.globalAlpha=near(200,340);
 let t0=near(560,1300),crowd=low||t0<1||litCount.get(stage)>650,web=[],thread=cl(t0*2-1,0,1);
 cellsAround(cx,cy,(W*.5+16)/z,(H*.62+16)/z,p=>{
  let x=sx(p.x),y=sy(p.y);
  if(x< -24||x>W+24||y< -24||y>H+24)return;
  if(!lit(a,p.i)){
   if(t0&&distance(p,me)<234)arc(x,y,.9,'#ffe5b51b');
   return
  }
  if(!t0){c.fillStyle=col;c.fillRect(x-1,y-1,2,2);return}
  if(thread)for(let j of [p.i-1,p.i-64]){
   if(j>=0&&lit(a,j)&&distance(field[j],p)<93)
    web.push(x,y,sx(field[j].x),sy(field[j].y))
  }
  const t=p===spark?max(0,1-(age-sparkTime)*1.4):0;
  if(t&&!reduced)arc(x,y,4+42*(1-t),null,col+'81',1.3);
  if(crowd&&(p.i%3||t0<1)){let s=2+1.2*t0;c.fillStyle=col;c.fillRect(x-s/2,y-s/2,s,s);if(p.i%3===0)flare(x,y,10,col,t0);return}
  glitter(c,x,y,(5.2+1.25*sin(p.i+age*2)+t*23),col)
 });
 // One stroke for the whole web costs far less than one per thread.
 c.beginPath();for(let i=0;i<web.length;i+=4){c.moveTo(web[i],web[i+1]);c.lineTo(web[i+2],web[i+3])}
 c.strokeStyle=col+digits16(97*thread);c.lineWidth=.85;c.stroke();c.restore()
}
function spirit(p,self){
 let x=sx(p.x),y=sy(p.y),sz=cl(scale,.77,1.34)*max(1,atHome()?1.15:viewScale/scale)*(1-.56*mapMix);
 if(x< -150||y< -150||x>W+150||y>H+150)return;
 let col=self?ice:p.col,accent=self?(stage===1?'#7f8bff':belt(stage).h.ink):col;
 c.save();c.globalCompositeOperation='lighter';let al=c.globalAlpha;
 let wake=near(420,1000),here=near(150,330);
 if(!reduced&&wake){
  let trail=p.trail;
  for(let i=1;i<trail.length;i++){
   let u=trail[i-1],v=trail[i],f=i/trail.length;
   c.globalAlpha=f*f*.68*wake*al;
   path([sx(u.x),sy(u.y),sx(v.x),sy(v.y)],null,accent,sz*f*12)
  }
 }
 c.globalAlpha=here*al;
 local(x,y,p.a,sz);
 flare(0,0,72*(self?.55+.45*vital:1),self&&vital<.5?gold:accent,self?.25+.45*vital:.7);
 let n=3+(self||p.name?belt(stage).h.lobes:p.id)%6;
 for(let i=0;i<n;i++){
  let phase=i*T/n+age*1.8,wing=sin(phase),h=15+4*cos(age*3+i);
  c.beginPath();c.moveTo(9,0);
  c.bezierCurveTo(3,wing*h*2,-16,wing*h,-36-10*cos(phase),wing*h*1.5);
  c.quadraticCurveTo(-17,wing*h*.3,3,0);
  c.fillStyle=col+'6e';c.fill()
 }
 arc(0,0,14+sin(age*3)*1.5,null,col+'80',1.3,-2.4,2.4);
 arc(0,0,9+sin(age*3),col+'88',col,1);
 arc(2,0,5.4,white);plates(self?home.arm:p.arm);done();done();
 if(self)vitals(x,y,sz);
 if(p.name){if(wake)label(p.name+' · NPC',x,y+34*sz,11,col,'center',600);return}
 let close=near(380,900);if(!close)return;
 c.save();c.globalAlpha*=close;
 let w=self?wisp:p.wisp,u=sx(w.x),v=sy(w.y);
 if(self&&wisp.star){
  let a=sx(wisp.star.x),b=sy(wisp.star.y);
  c.save();c.globalAlpha*=.36*cl((age-wisp.next+.24)*5,0,1);
  c.beginPath();c.moveTo(u,v);c.quadraticCurveTo((a+u)/2,(b+v)/2-14,a,b);
  c.strokeStyle=gold;c.lineWidth=.75;c.stroke();flare(a,b,7,gold,.58);c.restore()
 }
 local(u,v,.3*sin(age*1.6),sz);
 flare(0,0,35,gold,.95);
 for(let k of [-1,1]){
  let h=8+2.4*sin(age*3.3);
  path([k*2,-3,k*13,-h,k*9,0,k*2,4],'#ffe5a2',gold)
 }
 arc(0,0,5.6,'#fff1a7',gold);arc(-2,0,1,'#5c321b');arc(2,0,1,'#5c321b');done();c.restore()
}
function dawn(){
 if(reduced||age>=2.1||moved||visible||adrift()||mapMix>.1)return;
 c.save();c.globalAlpha=cl((2.1-age)/1.3,0,1);c.fillStyle='#000';c.fillRect(0,0,W,H);spirit(me,true);c.restore()
}
