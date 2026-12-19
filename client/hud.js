// SPDX-License-Identifier: MPL-2.0
let hit={},hover='',emblem;
function region(id,x,y,w,h){
 hit[id]={x,y,w,h};
 let b=$(id);
 if(b._pos!==x+' '+y+' '+w+' '+h){b._pos=x+' '+y+' '+w+' '+h;Object.assign(b.style,{left:x+'px',top:y+'px',width:w+'px',height:h+'px'})}
}
function logo(x,y,k){
 local(x,y,0,k);
 local(0,0,-.43);
 arc(0,0,14,null,gold,2.3,-2.99,-.28);arc(0,0,14,null,gold,2.3,.14,2.86);
 c.beginPath();c.ellipse(0,0,24,4.3,0,2.08,7.16);c.strokeStyle=gold;c.lineWidth=1.7;c.stroke();
 arc(18,-6,2.3,white);done();
 // A small custom, font-independent wordmark.
 c.lineWidth=3;c.strokeStyle=white;c.lineJoin='round';c.lineCap='square';
 local(33,-7);
 c.beginPath();c.moveTo(0,0);c.lineTo(0,8);c.bezierCurveTo(0,16,14,16,14,8);c.lineTo(14,0);c.stroke();
 path([23,14,23,0,31,9,39,0,39,14],null,white,3);
 c.beginPath();c.moveTo(48,0);c.lineTo(58,0);c.bezierCurveTo(64,0,64,6.8,58,6.8);c.bezierCurveTo(65,6.8,65,14,58,14);c.lineTo(48,14);c.closePath();c.moveTo(48,7);c.lineTo(58,7);c.stroke();
 c.beginPath();c.moveTo(72,14);c.lineTo(72,0);c.lineTo(81,0);c.bezierCurveTo(88,0,88,8,81,8);c.lineTo(72,8);c.moveTo(80,8);c.lineTo(86,14);c.stroke();
 path([94,14,102,0,110,14],null,white,3);path([100,11,104,11],null,gold,2);
 done();done()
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
 logo(pad+(compact?15:21),cy,compact?W<345?.64:.74:1.05);
 if(!compact){
  path([pad+201,cy-15,pad+201,cy+15],null,'#c7dfef4a');
  spaced('СЕКТОР '+series(stage),pad+222,cy-9,10,1.6,sub);
  label(names[(stage-1)%5],pad+222,cy+10,15,white,'left',600)
 }
 let r=compact?17:20,s=W-pad-r,dd=compact?43:51;
 frame('help',s,cy,r);label('?',s,cy+.7,18,white,'center',600);
 s-=dd;frame('audio',s,cy,r);
 local(s,cy,0,.87);path([-10,-3,-6,-3,-1,-8,-1,8,-6,3,-10,3,-10,-3],null,white,1.8);
 if(muted){path([4,-3,11,4],null,white,1.8);path([4,4,11,-3],null,white,1.8)}
 else{arc(0,0,6,null,white,1.6,-.84,.84);arc(0,0,11,null,white,1.6,-.84,.84)}
 done();
 let friend=teammate(),col=friend||nearby.size?ice:(publicMode?connected():active())?'#7bf3b0':gold;
 let width=compact?(W<360?65:85):friend?161:196;
 s-=dd-r+width;
 region('crew',s,cy-r,width,2*r);
 box(s,cy-r,width,r*2,r,hover==='crew'?'#1d3044e8':'#08101ce0',friend?'#7cd8df99':'#cfe8ff49');
 local(s+20,cy);
 arc(-2,-4,3.7,null,white,1.6);arc(-2,7,6,null,white,1.6,PI,2*PI);
 arc(4,-4,3.1,null,white,1.4,-1.41,1.43);arc(4,7,5.4,null,white,1.4,-1.49,0);done();
 label(publicMode?(compact?String(1+nearby.size):'Пілотів тут · '+(1+nearby.size)):compact?(friend?'2':'1'):friend?'Два пілоти':'Запросити друга',s+38,cy+.5,compact?13:14,white,'left',600);
 if(!compact||W>=360){flare(s+width-18,cy,11,col,.51);arc(s+width-18,cy,3.4,col)}
 let y=cy+(sm?44:compact?52:74),x=pad+3;
 local(x,y);
 if(compact){spaced('СЕКТОР '+series(stage),0,-19,9.5,1.25,sub)}
 let ww=compact?197:230;
 let gy=sm?29:compact?47:58,gw=compact?158:187;
 region('galaxy',x-3,y+gy-18,gw+6,38);
 box(0,gy-15,gw,31,16,hover==='galaxy'?'#173451e0':'#071729d9','#82ddf680');
 arc(17,gy,6,null,ice,1.3);
 local(17,gy,-.5);c.beginPath();c.ellipse(0,0,10,3,0,.08,3.05);c.strokeStyle=ice;c.stroke();done();
 label('Атлас  ·  Рівень '+level(),32,gy+1,compact?12:13,ice,'left',600);
 if(!compact)label('G',gw-16,gy+1,11,sub,'center',600,true);
 if(H>500)label(findable()?'⬡  '+Math.ceil(scanUntil-age)+' с  ·  '+meters(distance(artifact,me)):archive.has(stage)?'Артефакт у колекції':'Сигнал відкриє артефакт',2,gy+34,compact?10.5:12,findable()?tint[artifact.grade]:sub,'left',600)
 c.shadowColor='#020514';c.shadowBlur=6;
 diamond(7,0,7.4,gold,false);diamond(7,0,2.3,gold,true);
 label(gate?'Увійдіть у браму':'Запаліть маяки',24,0,compact?14:17,white,'left',600);
 label(score()+' / 5',ww,1,compact?11:13,gold,'right',600,true);c.shadowBlur=0;
 for(let i=0;i<5;i++){
  let wid=(ww-16)/5,l=i*(wid+4);
  box(l,compact?16:21,wid,3,1.5,i<score()?gold:'#93acc04f')
 }
 done();
 if(notice>0&&!map){
  let tw=min(W-18,flash.length*8.25+28);
  c.save();c.globalAlpha=min(1,notice*3);
  let y=compact?H*.71:H*.795;
  box(W/2-tw/2,y-17,tw,34,17,'#05111fed','#71dff76e');
  label(flash,W/2,y+.5,W<375?12:14,white,'center',600);c.restore()
 }
}
function radar(){
 let r=compact?37:56,x=r+(compact?19:36),y=H-r-(compact?24:34);
 if(H<450){r=30;x=r+17;y=H-r-17}
 region('nav',x-r-4,y-r-4,2*r+8,2*r+8);
 local(x,y);
 arc(0,0,r+2,'#050d19da',hover==='nav'?ice:'#87b9d580');
 arc(0,0,r-4,null,'#85aeca40');arc(0,0,r*.48,null,'#85aeca40');
 for(let j=0;j<48;j++){
  let t=T*j/48,u=r-(j%4===0?6:3);path([cos(t)*r,sin(t)*r,cos(t)*u,sin(t)*u],null,j%4===0?'#b5d4edb0':'#86a4ba66')
 }
 path([-r+5,0,r-5,0],null,'#6d9cb243');path([0,-r+5,0,r-5],null,'#6d9cb243');
 let a=age*.59;
 c.beginPath();c.moveTo(0,0);c.arc(0,0,r-5,a-.48,a);c.closePath();c.fillStyle='#4edcff10';c.fill();
 path([0,0,(r-5)*cos(a),(r-5)*sin(a)],null,'#72e0ff59');
 function pos(p){let d=max(distance(me,p),1700);return [(p.x-me.x)*(r-8)/d,(p.y-me.y)*(r-8)/d]}
 for(let p of mission){
  let [u,v]=pos(p);if(bits&(1<<p.i))arc(u,v,1.7,ice);else diamond(u,v,compact?2:2.45,gold,true)
 }
 if(gate){let [u,v]=pos({x:0,y:0});arc(u,v,4,null,ice,2)}
 if(findable()){let [u,v]=pos(artifact);arc(u,v,4,null,tint[artifact.grade],1.6)}
 for(let p of nearby.values()){let [u,v]=pos(p);arc(u,v,2.6,pink)}
 if(teammate()){let [u,v]=pos(teammate());arc(u,v,3,pink)}
 local(0,0,me.a);path([7,0,-5,-4,-3,0,-5,4],ice);done();done();
 if(!compact){
  let xx=x+r+24;
  label('ШВИДКІСТЬ',xx,y-24,10,sub,'left',700,true);
  label(String(round(hypot(me.vx,me.vy))).padStart(3,'0'),xx,y+1,24,white,'left',600,true);
  label('м/с',xx+49,y+4,12,sub);
  for(let i=0;i<12;i++)box(xx+6.6*i,y+22,4.4,6,1,i<me.energy*12?ice:'#36505c')
 }
}
function dial(id,x,y,r,t,k,title,letter){
 let p=hover===id||id==='boost'&&me.boost;
 region(id,x-r-4,y-r-5,2*r+8,2*r+32);
 local(x,y);arc(0,0,r+2,p?'#1b3444ec':'#070d19db','#afddfc34');
 arc(0,0,r-2,null,k+'30',2);arc(0,0,r-2,null,k,2.3,-PI/2,-PI/2+max(.005,t*T));
 let col=t<.05?'#4d5365':k;
 if(id==='ping'){
  arc(0,0,3,col);
  for(let j of [0,PI]){arc(0,0,8,null,col,1.8,j-.96,j+.96);arc(0,0,13,null,col,1.8,j-.86,j+.86)}
 }else{
  path([-10,2,0,-8,10,2],null,col,2.5);path([-10,10,0,0,10,10],null,col,2.5)
 }
 if(H>460)label(title,0,r+18,compact?10:12,white,'center',600);
 done()
}
function hud(){
 status();radar();
 let r=compact?26:31,xx=W-(compact?24:46)-r,yy=H-r-(H<460?18:compact?42:57);
 dial('boost',xx,yy,r,me.energy,ice,'Форсаж');
 dial('ping',xx-(compact?68:93),yy,r,1-me.cd/2.4,gold,'Сигнал');
 if(desktop&&W>963&&H>500){
   let t=teammate()?'До друга':'Карта',a=[['WASD','Політ'],['Shift','Форсаж'],['Пробіл','Сигнал'],[teammate()?'R':'M',t]];
   let k=W/2-222,y=H-53;
   for(let [key,desc] of a){
    let w=key.length*7+16;
    box(k,y-12,w,24,5,'#081220b5','#aec7e35c');label(key,k+w*.5,y+.6,11.6,white,'center',600,true);
    label(desc,k+w+8,y+1,12.7,'#d1dce9');k+=w+desc.length*7+29
   }
 }else if(!moved&&H>480&&notice<=0&&!map){
   let y=compact?H-130:H-56;
   c.save();c.shadowColor='#020511';c.shadowBlur=6;
   label(coarse?'Торкніться маяка, щоб летіти':'Клацніть, щоб летіти',W*.5,y,13,'#e6f4ff','center',600);c.restore()
 }
 if(showPerf){
  const y=compact?H-151:H-125;
  box(W/2-127,y-14,254,28,7,dark,'#70859a80');
  label(stat,W/2,y,11.5,ice,'center',600,true)
 }
}
