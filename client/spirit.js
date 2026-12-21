// SPDX-License-Identifier: MPL-2.0
// Version 1 cell layout. Cell indices are persistent IDs in a 64 by 64 sky.
const cell=4200/64,lights=['#ffda86','#77ffe1','#ff9bc1','#acff8a','#bfafff'];
const wisp={x:0,y:0,sector:0,next:0,star:null};
let field=[],spark=null,sparkTime=0;
function prepareField(){
 let random=rng(0x56ca124^Math.imul(stage,7607));
 field=Array.from({length:4096},(_,i)=>({
  i,x:((i%64)+.16+random()*.68)*cell-2100,y:((i>>6)+.16+random()*.68)*cell-2100
 }));
 Object.assign(wisp,{sector:stage,x:me.x+32,y:me.y-22,star:null,next:age});
 spark=null
}
function cellsAround(x,y,rx,ry,visit){
 const index=x=>cl(floor((x+2100)/cell),0,63);
 let a=index(x-rx),b=index(x+rx),end=index(y+ry);
 for(let row=index(y-ry);row<=end;row++)
  for(let col=a;col<=b;col++)visit(field[(row<<6)+col])
}
function wander(dt){
 if(!publicMode)return;
 if(wisp.sector!==stage)prepareField();
 let a=skies.get(stage),p=wisp.star;
 if(p&&(lit(a,p.i)||distance(p,me)>205))p=wisp.star=null;
 if(moved&&!visible&&!p&&age>=wisp.next){
  let near=118;
  cellsAround(me.x,me.y,near,near,s=>{
   let d=distance(me,s);
   if(!lit(a,s.i)&&d<near){near=d;p=wisp.star=s}
  });
  wisp.next=age+.24
 }
 let x=(p?p.x:me.x+47*cos(age*1.33))-wisp.x,y=(p?p.y:me.y+39*sin(age*1.33))-wisp.y;
 let t=1-exp(-dt*(p?8:11));
 wisp.x+=x*t;wisp.y+=y*t;
 if(!p||hypot(x,y)>7||visible)return;
 let bit=new Uint8Array(512);bit[p.i>>3]=1<<(p.i&7);
 if(absorb(stage,bit)){
  spark=p;sparkTime=age;
  bell([330,392,440,494,659,784,880][p.i%7],1.3);
  const k=litCount.get(stage);
  if(k===1||k%64===0)alertMe(k===1?'First light · ✦ 1':'✦ '+k+' stars awake')
 }
 wisp.star=null;wisp.next=age+.38
}
function constellations(){
 if(!publicMode)return;
 if(wisp.sector!==stage)prepareField();
 let a=skies.get(stage),col=lights[zone(stage)],z=viewScale;
 c.save();
 cellsAround(cx,cy,(W*.5+16)/z,(H*.62+16)/z,p=>{
  let x=sx(p.x),y=sy(p.y);
  if(x< -24||x>W+24||y< -24||y>H+24)return;
  if(!lit(a,p.i)){
   if(mapMix<.5&&distance(me,p)<184)arc(x,y,2.3,null,'#fff1c889',1);
   return
  }
  if(mapMix>.5||z<.32){c.fillStyle=col;c.fillRect(x-1,y-1,2,2);return}
  for(let j of [p.i-1,p.i-64]){
   if(j>=0&&lit(a,j)&&distance(field[j],p)<93)
    path([x,y,sx(field[j].x),sy(field[j].y)],null,col+'61',.85)
  }
  const t=p===spark?max(0,1-(age-sparkTime)*1.4):0;
  if(t&&!reduced)arc(x,y,4+42*(1-t),null,col+'81',1.3);
  if(low||litCount.get(stage)>650&&p.i%3){arc(x,y,1.65,col);return}
  glitter(c,x,y,5.2+1.25*sin(p.i+age*2)+t*23,col)
 });
 c.restore()
}
function spirit(p,self){
 let x=sx(p.x),y=sy(p.y),sz=cl(scale,.77,1.34)*(1-.56*mapMix);
 if(x< -150||y< -150||x>W+150||y>H+150)return;
 let col=self?ice:pink,accent=self?['#7f8bff','#4ce8cb','#ba8bff','#87ffbf','#f0c3ff'][zone(stage)]:pink;
 c.save();c.globalCompositeOperation='lighter';
 if(!reduced&&mapMix<.5){
  let trail=p.trail;
  for(let i=1;i<trail.length;i++){
   let u=trail[i-1],v=trail[i],f=i/trail.length;
   c.globalAlpha=f*f*.68;
   path([sx(u.x),sy(u.y),sx(v.x),sy(v.y)],null,accent,sz*f*12)
  }
  c.globalAlpha=1
 }
 local(x,y,p.a,sz);
 flare(0,0,72,accent,.7);
 let n=4+zone(stage);
 for(let i=0;i<n;i++){
  let phase=i*T/n+age*1.8,wing=sin(phase),h=15+4*cos(age*3+i);
  c.beginPath();c.moveTo(9,0);
  c.bezierCurveTo(3,wing*h*2,-16,wing*h,-36-10*cos(phase),wing*h*1.5);
  c.quadraticCurveTo(-17,wing*h*.3,3,0);
  c.fillStyle=col+'6e';c.fill()
 }
 arc(0,0,14+sin(age*3)*1.5,null,col+'80',1.3,-2.4,2.4);
 arc(0,0,9+sin(age*3),col+'88',col,1);
 arc(2,0,5.4,white);done();done();
 let u=self?sx(wisp.x):x+32*cos(age+p.id),v=self?sy(wisp.y):y+27*sin(age+p.id);
 if(mapMix>.45)return;
 if(self&&wisp.star)path([x,y,u,v],null,'#ffda8670',1);
 local(u,v,.3*sin(age*4),sz);
 flare(0,0,35,gold,.95);
 for(let k of [-1,1]){
  let h=9+3*sin(age*9);
  path([k*2,-3,k*13,-h,k*9,0,k*2,4],'#ffe5a2',gold)
 }
 arc(0,0,5.6,'#fff1a7',gold);arc(-2,0,1,'#5c321b');arc(2,0,1,'#5c321b');done()
}
function dawn(){
 if(!publicMode||reduced||age>=2.1||moved||visible)return;
 c.save();c.globalAlpha=cl((2.1-age)/1.3,0,1);c.fillStyle='#000';c.fillRect(0,0,W,H);spirit(me,true);c.restore()
}
