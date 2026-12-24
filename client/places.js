// SPDX-License-Identifier: MPL-2.0
// Locations never change the underlying course or the flight protocol.
const atlas=__ATLAS__;
let visited='';
function places(){
 for(let p of atlas[stage]||[]){
  let x=sx(p.x),y=sy(p.y),d=distance(p,me);
  if(edge(x,y,-70))continue;
  c.save();c.globalAlpha=near(170,330);
  local(x,y,age*.36,.81-.43*mapMix);
  flare(0,0,47,p.tint,.93);
  for(let j=0;j<3;j++){arc(0,0,20,null,p.tint,2,j*T/3,j*T/3+1.55);c.rotate(.36)}
  diamond(0,0,8,p.tint,true);done();
  c.globalAlpha=near(700,1300);
  if(near(700,1300)&&d>66&&!edge(x,y,12)&&y<H-60){
   let margin=min(W/2,10+max(p.title.length,p.author.length)*4.7);
   let tx=cl(x,margin,W-margin);
   label(p.title,tx,y+32,12,white,'center',600);
   label(p.author,tx,y+47,11,p.tint,'center')
  }
  c.restore();
  if(d<66&&visited!==p.id){visited=p.id;bell(882,1);alertMe(p.title+' · '+p.author,3)}
 }
}
