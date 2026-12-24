// SPDX-License-Identifier: MPL-2.0
let hover='';
function region(id,x,y,w,h){
 let b=$(id);
 if(b._pos!==x+' '+y+' '+w+' '+h){b._pos=x+' '+y+' '+w+' '+h;Object.assign(b.style,{left:x+'px',top:y+'px',width:w+'px',height:h+'px'})}
}
function diamond(x,y,r,col,full){
 path([x-r,y,x,y-r,x+r,y,x,y+r,x-r,y],full?col:null,col,1.4)
}
function frame(id,x,y,r=20){
 let h=hover===id;arc(x,y,r,h?'#233546e8':'#08101cc9',h?'#cffaffae':'#c4e5ff42');
 region(id,x-r-2,y-r-2,2*r+4,2*r+4)
}
function status(){
 let pad=compact?17:34,cy=compact?34:46,sm=H<500;
 if(sm)cy=27;
 let padX=compact?17:30;
 let far=viewScale*span<100;
 let worldName=far?'__TITLE__':atHome()?home.name:titleOf(lookWorld());
 let ring=ringOf(free()?deepAt(cx,cy):deepAt(me.x,me.y)),regionText=far?'✦ '+wealth()+' light gathered':rings[ring];
 local(padX,cy);
 let widthLeft=W-(compact?210:326);
 let sz=compact?14:17;
 c.font='600 '+sz+'px DejaVu Sans, sans-serif';
 let fit=min(1,max(.65,widthLeft/max(1,c.measureText(worldName).width)));
 c.shadowColor='#000';c.shadowBlur=5;
 label(worldName,0,-8,sz*fit,white,'left',600);
 label(regionText,0,12,W<360?9:compact?10:11,far?sub:tone[ring],'left',500,true);
 house(5,32,.5,ice);label(shards,17,32,13,ice,'left',600,true);
 if(cargo){let x=30+c.measureText(shards).width;diamond(x,32,4,'#80ffd5',true);label(cargo,x+10,32,13,'#80ffd5','left',600,true)}
 status2(53);done();
 let r=compact?17:20,s=W-pad-r,dd=compact?43:51;
 frame('help',s,cy,r);label('?',s,cy+.7,18,white,'center',600);
 s-=dd;frame('audio',s,cy,r);
 local(s,cy,0,.87);path([-10,-3,-6,-3,-1,-8,-1,8,-6,3,-10,3,-10,-3],null,white,1.8);
 if(muted){path([4,-3,11,4],null,white,1.8);path([4,4,11,-3],null,white,1.8)}
 else{arc(0,0,6,null,white,1.6,-.84,.84);arc(0,0,11,null,white,1.6,-.84,.84)}
 done();
 chatHud(W-pad-r,cy+dd,r);
 if(notice>0&&!map){
  let tw=min(W-18,flash.length*8.8+30);
  c.save();c.globalAlpha=min(1,notice*3);
  let y=compact?min(H*.71,H-154):H*.795;
  box(W/2-tw/2,y-17,tw,34,17,'#05111fed','#71dff76e');
  label(flash,W/2,y+.5,W<375?12:14,white,'center',600);c.restore()
 }
}
function dial(x,y,r,t,k){
 let p=hover==='boost'||me.boost;
 region('boost',x-r-4,y-r-5,2*r+8,2*r+32);
 local(x,y);arc(0,0,r+2,p?'#1b3444ec':'#070d19db','#afddfc34');
 arc(0,0,r-2,null,k+'30',2);arc(0,0,r-2,null,k,2.3,-PI/2,-PI/2+max(.005,t*T));
 let col=t<.05?'#4d5365':k;
 path([-10,2,0,-8,10,2],null,col,2.5);path([-10,10,0,0,10,10],null,col,2.5);done()
}
function hud(){
 bubbles();status();
 let off=adrift();
 $('home').hidden=!off;$('boost').hidden=off||!!port;
 if(off){
  let x=W/2-62,y=H-(H<455?38:66);
  region('home',x,y-23,124,46);
  local(x,y);box(0,-21,124,42,21,'#05171de8',ice+'99');
  arc(24,0,7,null,ice,1.4);arc(24,0,2,ice);
  path([24,-10,24,-6],null,ice,1.3);path([24,6,24,10],null,ice,1.3);
  label('Find me',43,0,14,white,'left',600);done();
  if(H>425){
   let d=10**floor(Math.log10(105/viewScale)),w=d*viewScale;
   if(w<21){d*=5;w*=5}else if(w<50){d*=2;w*=2}
   let yy=y-41;
   path([W/2-w/2,yy-3,W/2-w/2,yy,W/2+w/2,yy,W/2+w/2,yy-3],null,sub+'aa');
   label(d>=1000?d/1000+' km':d+' m',W/2,yy-11,10,sub,'center',500,true)
  }
 }else if(!port){
  let r=compact?24:27,xx=W-(compact?23:41)-r,yy=H-r-(H<460?18:compact?43:47);
  dial(xx,yy,r,me.energy,ice);
  if(H>450&&home.flew<2&&notice<=0&&cargo<9){
   leftAt||=age;if(age-leftAt>9)home.flew=2;
   let y=compact?H-125:H-69;
   c.save();c.shadowColor='#000';c.shadowBlur=6;c.globalAlpha=cl((leftAt+9-age)/2,0,1);
   label(coarse?'Tap to fly  ·  Drag to look around':'Click to fly  ·  Drag to look around',W*.5,y,13,'#dbe6f4','center',500);
   label(coarse?'Zoom: pinch, or double tap and slide':'Scroll to zoom',W*.5,y+21,12,sub,'center',500);c.restore()
  }
 }
 homeHud();armourHud();
 if(showPerf){
  const y=compact?H-151:H-125;
  box(W/2-127,y-14,254,28,7,dark,'#70859a80');
  label(stat,W/2,y,11.5,ice,'center',600,true)
 }
}
