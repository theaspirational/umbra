// SPDX-License-Identifier: MPL-2.0
// The p3 sector number is the row-major address of a square on a torus.
// Centre tile 1 at (0,0) so the four first flights all lead somewhere.
const span=4200,cols=101,rows=99;
const wrap=(v,n)=>mod(v+floor(n/2),n)-floor(n/2);
const tile=(x,y)=>1+mod(x,cols)+cols*mod(y,rows);
const gx=n=>wrap((n-1)%cols,cols),gy=n=>wrap(floor((n-1)/cols),rows);
const adjacent=(x,y)=>tile(gx(stage)+x,gy(stage)+y);
// Seed the five starting worlds, then colour the grid once. Even across
// the two wrap seams, two squares sharing an edge always have distinct life.
const zones=new Int8Array(cols*rows+1).fill(-1);
for(let [i,n] of [1,tile(1,0),tile(0,1),tile(0,-1),tile(-1,0)].entries())zones[n]=i;
const zone=n=>zones[n];
function colourWorlds(){
 let rand=rng(873690+worldOffset);
 for(let n=1;n<=9999;n++){
  if(zone(n)>=0)continue;
  let x=gx(n),y=gy(n),k=floor(rand()*5);
  while(k===zone(tile(x-1,y))||k===zone(tile(x+1,y))||
        k===zone(tile(x,y-1))||k===zone(tile(x,y+1)))k=(k+1)%5;
  zones[n]=k
 }
}
colourWorlds();
const biomes=['Cinder Belt','Glass Reef','Rose Veil','Seed Vault','Violet Drift'];
const titleOf=n=>biomes[zone(n)];
const axis=n=>gx(n)+', '+gy(n);
const waygate=n=>{
 let a=n===1?-.34:n*2.39996,r=n===1?790:665+n%8*95;
 return {x:round(cos(a)*r),y:round(sin(a)*r)}
};
const atGate=()=>publicMode&&distance(me,waygate(stage))<94;
const globalPos=()=>[wrap(round(gx(stage)*span+me.x),cols*span),wrap(round(gy(stage)*span+me.y),rows*span)];
let heading=null,lastTap=null,gateInside=false;
function brakeFlight(){
 target=null;heading=null;follow=false;lastTap=null;me.vx=me.vy=0;press=null
}
function steerTo(p){
 heading=null;follow=false;press=null;map=false;lastTap=null;target={x:p.x,y:p.y}
}
function point(x,y){
 let t=now(),px=cx+(x-centX)/viewScale,py=cy+(y-centY)/viewScale;
 if(lastTap&&t-lastTap.t<=340&&hypot(x-lastTap.x,y-lastTap.y)<=33){
  steerTo(lastTap.p);bell(660,.3);return
 }
 let dx=px-me.x,dy=py-me.y,d=hypot(dx,dy);
 if(d*viewScale<11){brakeFlight();return}
 lastTap={x,y,t,p:{x:px,y:py}};
 heading={x:dx/d,y:dy/d};target=null;follow=false;press=null
}
function crossTile(){
 let dx=floor((me.x+2100)/span),dy=floor((me.y+2100)/span);
 if(!dx&&!dy)return;
 let n=adjacent(dx,dy),u=dx*span,v=dy*span;
 if(airStage){if(dirtySky)sendSky();stopPublic()}
 if(follow){follow=false;target=null}
 for(let p of [me,...me.trail,...shots,target,lastTap?.p,wisp]){
  if(p){p.x-=u;p.y-=v}
 }
 cx-=u;cy-=v;
 let wide=map;
 sector(n);map=wide;mine=theirs=-1e5;resonance=scanUntil=0;
 wisp.sector=0;gateInside=false;
 if(isPublic())startPublic();
 alertMe(titleOf(n)+'  ·  '+axis(n),2);
 bell(392,.75);bell(587,1,.13)
}
const courseEnd=n=>({x:wrap(gx(n)-gx(stage),cols)*span,y:wrap(gy(n)-gy(stage),rows)*span});
function routeTo(n){
 if(!publicMode)return;
 if(stage===n){panel();return}
 if(atGate()){jump(n);return}
 panel();
 steerTo(courseEnd(n));
 alertMe('Course set · '+titleOf(n),1.65)
}
function drawSpace(){
 // Viewport culling also draws adjacent squares before crossing a seam.
 let z=viewScale;
 if(mapMix<.8){
  c.save();c.fillStyle='#738398';c.globalAlpha=.52*(1-mapMix);
  for(let i=0;i<88;i++){
   let x=mod(i*987.73-(gx(stage)*span+cx)*z,W),y=mod(i*i*13.73-(gy(stage)*span+cy)*z,H);
   c.fillRect(x,y,i%7?1:1.5,i%7?1:1.5)
  }
  c.restore()
 }
 for(let k of [-1,1]){
  let x=sx(k*2100),y=sy(k*2100);
  c.save();c.setLineDash([3,11]);
  if(x>=0&&x<=W)path([x,0,x,H],null,'#a1eaee66');
  if(y>=0&&y<=H)path([0,y,W,y],null,'#a1eaee66');
  c.restore();
  if(x>60&&x<W-60)label(titleOf(adjacent(k,0)),x+9*k,cl(H*.32,63,H-46),11,lights[zone(adjacent(k,0))],k>0?'left':'right',600);
  if(y>32&&y<H-40)label(titleOf(adjacent(0,k)),W*.56,y+15*k,11,lights[zone(adjacent(0,k))],'center',600)
 }
 if(heading&&mapMix<.5){
  local(sx(me.x),sy(me.y),atan2(heading.y,heading.x));
  let d=37+(reduced?0:mod(age*12,9));
  path([d,-4,d+5,0,d,4],null,ice+'ac',1.6);done()
 }
}
function localMap(){
 let r=compact?39:58,small=H<475,x=r+(compact?17:35),y=H-r-(compact?23:34);
 if(small){r=28;x=46;y=H-46}
 region('nav',x-r-3,y-r-4,r*2+6,r*2+8);
 local(x,y);box(-r,-r,r*2,r*2,10,'#030809f0','#5c8192af');
 let z=(r-5)/2100;
 for(let k of [-1,0,1]){
  let t=k*r*.5;
  path([-r+4,t,r-4,t],null,'#73acc22b');path([t,-r+4,t,r-4],null,'#73acc22b')
 }
 const p=waygate(stage);
 arc(p.x*z,p.y*z,3,null,ice,1.4);
 if(zone(stage)===0)for(let q of belt(stage))if(q.hp)c.fillStyle='#e8a06877',c.fillRect(q.x*z,q.y*z,1.1,1.1);
 for(let a of nearby.values())arc(a.x*z,a.y*z,2.4,pink);
 if(findable())hexagon(artifact.x*z,artifact.y*z,4,tint[artifact.grade]);
 local(me.x*z,me.y*z,me.a);path([6,0,-4,-4,-2,0,-4,4],ice);done();done();
 let [u,v]=globalPos(),xx=compact?17:x+r+18,yy=compact?y-r-32:y-7;
 label('X '+u,xx,yy,compact?10:12,sub,'left',600,true);
 label('Y '+v,xx,yy+15,compact?10:12,sub,'left',600,true);
 if(!compact)label(round(hypot(me.vx,me.vy))+' m/s',xx,yy+36,11,ice,'left',600,true)
}
