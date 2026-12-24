// SPDX-License-Identifier: MPL-2.0
// Your planet is home and wallet. Everything gathered in flight is its light:
// the balance to spend, while the planet keeps the glow of all it ever got.
const home={id:'',n:0,name:'',spent:0,shown:0,grown:[],flew:0,used:0};
const titles={0:'Peak',1:'Waterfall',2:'Mushrooms',3:'Mill',4:'Lighthouse',11:'Pond',12:'Lotus',13:'Forest',14:'Rainbow',22:'Blossom',23:'Cottage',24:'Crystals',33:'Meadow',34:'World tree',44:'Lanterns'};
let port=0,taps=[],bornAt=-9,born=-1,clean=false,homeSave=0,savedAt=0,tick=0,leftAt=0,ground=null,groundKey='',met=0,gone=false;
const wealth=()=>shards+home.spent;
const planetAt=n=>{let p=waygate(n),k=2+n%3*.6;return{x:round(p.x*cos(k)-p.y*sin(k)),y:round(p.x*sin(k)+p.y*cos(k))}};
const radius=()=>min(sizeLaw.most,sizeLaw.start+sizeLaw.more*Math.log2(1+home.shown/sizeLaw.light)),slots=()=>min(sizeLaw.places,floor(radius()/sizeLaw.place));
const mooring=()=>{let p=planetAt(home.n),r=radius()+74;return{x:p.x+r*.74,y:p.y-r*.67}};
const fitHome=()=>min(W,H-(H<460?120:230))/2/(radius()+80);
const slotAngle=i=>i*2.39996-PI/2; // sunflower order: new room never moves what has grown
const full=g=>g?.l>=law.growth[0].most;
const affordable=()=>ripe()>0;
function away(){ // the way home from this square
 let p=planetAt(home.n);
 return{x:(gx(home.n)-gx(stage))*span+p.x,y:(gy(home.n)-gy(stage))*span+p.y}
}
function saveHome(){
 if(gone)return;
 homeSave=0;savedAt=age;
 // Wherever the flight stops is where it goes on. At home there is nothing to note.
 home.at=port?0:[cargo,stage,round(me.x),round(me.y),rare,+vital.toFixed(2)];let s=JSON.stringify({...home,shards});
 if(!saveLocal('home',s))try{window.name='home'+s}catch{}
 note()
}
function settle(){ // a square of one's own, chosen once and kept on this device
 try{
  let s=readLocal('home')||(window.name.startsWith('home')?window.name.slice(4):''),v=s&&JSON.parse(s);
  if(v){v=planetOf(v);shards=max(shards,v.shards);delete v.shards;Object.assign(home,v)}
 }catch{}
 if(!home.n){
  let r=rng(pilotID),n;
  do n=1+floor(r()*cols*rows);while(zone(n)||hypot(gx(n),gy(n))<6.6||hypot(gx(n),gy(n))>8.2);
  port=home.n=n;home.id=token(12);home.name=titleOf(n);saveHome()
 }
 wake()
}
function wake(){ // at home, or where the last flight stopped
 enterHome();
 if(!home.at)return;
 // Raiders are gone, and the heat waits a moment before it bites again.
 let[k,n,x,y,g,v]=home.at;cargo=k;rare=g;vital=v;
 sector(n);resetFlight(x,y);updateSky();me.a=-.58;moved=true;port=0;homeView(true)
}
function enterHome(){
 sector(home.n);let m=mooring(),p=planetAt(stage);resetFlight(m.x,m.y);updateSky();me.a=-.9;port=home.n;homeView();
 viewScale=fitHome();mapMix=0;centY=middle(viewScale);cx=p.x;cy=p.y+(centY-H/2+hubLift())/viewScale
}
const hubLift=()=>H<460?14:34;
function goHome(){
 if(visible)panel();
 if(stage===home.n&&distance(me,planetAt(stage))<1500){homeView();steerTo(mooring());return}
 if(cargo){headHome();alertMe('Carrying light · flying home',2);return}
 enterHome();light=.6;shots=[];
 for(let i=0;i<4;i++)bell(262*2**(i/3),1.2,i*.1)
}
function headHome(){homeView();steerTo(away());homing=1;bell(392,.5)}
function course(){ // the way home bends around the heat instead of through it
 if(!target)homing=0;if(!homing)return;
 if(homing.id&&!pilots.has(homing.id)){homing=0;return}
 let q=away(),m=mooring(),p=planetAt(home.n),X=gx(stage)*span+me.x,Y=gy(stage)*span+me.y,r=hypot(X,Y),safe=(limits[home.arm]+.02)*rim*span;
 q=homing.id?beside(homing):{x:q.x+m.x-p.x,y:q.y+m.y-p.y};
 let to=atan2(q.y-me.y,q.x-me.x),sun=atan2(-Y,-X),k=atan2(sin(to-sun),cos(to-sun)),half=r>safe?Math.asin(safe/r):1.75;
 if(abs(k)<half&&(r<safe||distance(me,q)>sqrt(r*r-safe*safe))){let a=sun+(k<0?-half:half);q={x:me.x+2500*cos(a),y:me.y+2500*sin(a)}}
 target=q
}
function growAt(i){ // growing costs nothing: every load brought home ripens the planet
 let g=home.grown[i];
 let then=decide(planetFact(),['tend',{level:g?.l||0}]).grows?.[0].level;
 if(!then){if(g)alertMe(titles[g.k],1.6);return}
 home.used++;
 if(g)g.l=then;
 else{ // what sprouts is a surprise: all fifteen appear before any repeats
  let r=rng(home.n*7919+floor(home.grown.filter(Boolean).length/15)),deck=Object.keys(titles).map(Number);
  for(let j=14;j;j--){let k=floor(r()*(j+1));[deck[j],deck[k]]=[deck[k],deck[j]]}
  g=home.grown[i]={k:deck[home.grown.filter(Boolean).length%15],l:then}
 }
 born=i;bornAt=age;alertMe(titles[g.k]+(g.l>1?' · '+'✦'.repeat(g.l):''),2.2);
 let p=planetAt(stage),a=slotAngle(i),r=radius();
 shots.push({x:p.x+cos(a)*r,y:p.y+sin(a)*r,r:130,max:1,life:1,col:lights[floor(g.k/10)]});
 for(let j=0;j<4;j++)bell(330*2**([0,4,7,12][j]/12),1.3,j*.09);
 saveHome()
}
function hitHome(x,y){ // what a tap on the planet or the way home would do
 for(let t of taps)if(hypot(x-t.x,y-t.y)<t.r)return t.f;
 if(stage!==home.n)return;
 let p=planetAt(stage),u=x-sx(p.x),v=y-sy(p.y),d=hypot(u,v),r=radius(),z=viewScale;
 if(!port||free()){
  if(z*span<200||d>max(24,(r+26)*z))return;
  return()=>{homeView();steerTo(mooring());bell(392,.5)}
 }
 if(findable()&&hypot(sx(artifact.x)-x,sy(artifact.y)-y)<26||d>(r+66)*z)return;
 if(d<r*.5*z)return()=>{let t=prompt('Name your planet',home.name);if(t?.trim()){home.name=t.trim().slice(0,16);saveHome()}};
 let best=-1,near=1;
 for(let i=0;i<slots();i++){let a=atan2(v,u)-slotAngle(i),e=abs(atan2(sin(a),cos(a)))*r/34;if(e<near){near=e;best=i}}
 return()=>{if(best>=0)growAt(best)}
}
function tend(dt){
 course();
 let p=planetAt(stage),was=port;
 port=stage===home.n&&!target&&distance(me,p)<radius()+108&&hypot(me.vx,me.vy)<60?stage:0;
 if(!port&&!home.flew&&distance(me,p)>radius()+240){home.flew=1;homeSave=age+1}
 if(port&&!was&&wealth()>home.shown+5)bell(392,1.6);
 if(port&&distance(me,p)<radius()+64){let m=mooring(),k=1-exp(-dt*.9);me.x+=(m.x-me.x)*k;me.y+=(m.y-me.y)*k}
 let gap=wealth()-home.shown;
 if(port&&gap>0){ // what was gathered out there streams in and the planet swells
  home.shown=gap<.3?wealth():home.shown+gap*(1-exp(-dt*.9));homeSave||=age+1.5;
  if(age>tick&&gap>1){tick=age+.09;met++;if(met%3===0)bell(392*2**((met/3%5)*2/12),.5)}
 }
 // Android may close a page without a word, so a flight is noted every two seconds.
 if(homeSave&&age>homeSave||!port&&age-savedAt>2||port&&home.at)saveHome()
}
// ---------- drawing ----------
function thing(id,t){ // luminous line drawings, 0,0 is the ground, up is negative
 const [G,A,P,S,V]=lights,sway=sin(t*1.1)*2;
 const hill=(x,w,h)=>path([x-w,2,x-w*.3,-h*.72,x,-h,x+w*.45,-h*.5,x+w,2,x-w,2],'#1c1710',G,1.3);
 const pool=w=>{c.beginPath();c.ellipse(0,1,w,5,0,0,T);c.fillStyle='#0b4a52';c.fill();c.strokeStyle=A;c.lineWidth=1.3;c.stroke();let k=mod(t*.4,1);c.globalAlpha*=1-k;c.beginPath();c.ellipse(0,1,w*k,5*k,0,0,T);c.stroke();c.globalAlpha/=1-k||1};
 const stem=(x,h,g=S)=>{c.beginPath();c.moveTo(x,2);c.quadraticCurveTo(x,-h*.5,x+sway,-h);c.strokeStyle=g;c.lineWidth=1.4;c.stroke()};
 const petal=(x,y,r,n,g)=>{for(let i=0;i<n;i++){local(x,y,i*T/n+t*.12);c.beginPath();c.ellipse(0,-r*.62,r*.3,r*.55,0,0,T);c.fillStyle=g+'44';c.fill();c.strokeStyle=g;c.lineWidth=1;c.stroke();done()}flare(x,y,r*1.5,g,.5);arc(x,y,1.7,white)};
 const tree=(x,h,r,g)=>{path([x,2,x+sway*.4,-h],null,'#c7a27d',2);for(let [u,v,w] of [[-.6,.3,.75],[.62,.25,.72],[0,-.3,1]])arc(x+sway*.5+u*r,-h+v*r,r*w,g+'30',g+'c0',1.1)};
 const grass=(w,h)=>{for(let i=0;i<9;i++){let x=(i/4-1)*w,l=h*(.6+.4*sin(i*2.7)**2);c.beginPath();c.moveTo(x,2);c.quadraticCurveTo(x,-l*.6,x+sway+sin(i)*3,-l);c.strokeStyle=S;c.lineWidth=1.2;c.stroke()}};
 const lamp=(x,y,g=V)=>{flare(x,y,17,g,.8);arc(x,y,3.4,g+'88',g,1.1);arc(x,y,1.3,white)};
 const tower=(w,h)=>path([-w,2,-w*.6,-h,w*.6,-h,w,2],'#17182a',white+'cc',1.2);
 if(id===0){hill(-9,12,22);hill(6,17,38)}
 if(id===1){hill(0,21,42);for(let i=0;i<4;i++){let y=mod(t*22+i*10,40);path([-3+i*2,-40+y,-3+i*2,-34+y],null,A,1.4)}pool(19)}
 if(id===2){for(let [x,h,r] of [[-13,15,7],[2,29,11],[15,12,6]]){path([x,2,x,-h],null,white+'bb',2);c.beginPath();c.ellipse(x,-h,r,r*.75,0,PI,T);c.closePath();c.fillStyle=P+'44';c.fill();c.strokeStyle=P;c.lineWidth=1.3;c.stroke();flare(x,-h,r*2,P,.45)}}
 if(id===3){grass(20,9);tower(8,28);for(let i=0;i<4;i++){local(0,-29,t*.7+i*PI/2);path([2,0,21,-4,21,3,2,0],S+'33',S,1);done()}arc(0,-29,1.8,white)}
 if(id===4){hill(0,17,10);tower(6,42);local(0,-45);c.globalCompositeOperation='lighter';for(let s of [0,PI]){let a=sin(t*.6)*.7+s;let g=c.createLinearGradient(0,0,70*cos(a),70*sin(a));g.addColorStop(0,V+'99');g.addColorStop(1,V+'00');path([0,0,70*cos(a-.13),70*sin(a-.13),70*cos(a+.13),70*sin(a+.13)],g)}done();lamp(0,-45)}
 if(id===11)pool(23);
 if(id===12){pool(23);petal(-2,-8,12,7,P);petal(14,-3,6,5,P)}
 if(id===13){tree(-13,24,8,S);tree(13,21,8,A);tree(0,36,11,S)}
 if(id===14){pool(22);for(let i=0;i<5;i++)arc(0,1,31-i*2.7,null,[P,'#ffb27d',G,S,V][i]+'b0',1.8,PI,T);flare(0,-18,34,A,.25)}
 if(id===22){stem(-14,17);stem(1,31);stem(14,21);petal(-14+sway,-17,7,5,P);petal(1+sway,-31,10,7,P);petal(14+sway,-21,7,6,G)}
 if(id===23){grass(22,8);path([-14,2,-14,-16,14,-16,14,2],'#1b1626',white+'cc',1.2);path([-19,-15,0,-32,19,-15,-19,-15],P+'33',P,1.4);path([-5,2,-5,-9,5,-9,5,2],G+'aa',G,1);flare(0,-5,16,G,.7);petal(21,-9,5,5,P)}
 if(id===24)for(let [x,h,a] of [[-13,22,-.3],[0,42,0],[12,28,.28]]){local(x,3,a);flare(0,-h*.5,h*.7,V,.4+.15*sin(t+x));path([-5,0,-5,-h*.75,0,-h,5,-h*.75,5,0],P+'33',x?V:P,1.3);path([0,0,0,-h],null,white+'99',.8);done()}
 if(id===33)grass(23,20);
 if(id===34){flare(0,-46,58,S,.35);path([-13,3,-4,-10,-3,-40,3,-40,4,-10,13,3],'#2a1c16','#d6b08a',1.2);for(let [x,y,r] of [[-15,-42,13],[15,-41,13],[0,-58,17]])arc(x+sway*.5,y,r,S+'2c',S,1.2);for(let i=0;i<6;i++)lamp(-22+i*9+sway,-40-13*sin(i*2.2+t*.4)**2-(i%2)*12,[V,G,P][i%3])}
 if(id===44)for(let [x,h] of [[-15,17],[1,33],[15,23]]){stem(x,h,V+'88');lamp(x+sway,-h-2+sin(t*1.4+x)*2)}
}
function drawHome(){
 if(stage!==home.n&&viewScale*span<170)return;
 let q=away(),x=sx(q.x),y=sy(q.y),z=viewScale,r=radius(),n=slots(),t=reduced?0:age,life=min(1,shards/900);
 if(edge(x,y,-(r*3+60)*z)||z*span<150)return;
 let here=atHome();
 let seen=stage===home.n?1:near(170,300);c.save();c.globalAlpha=seen*=near(150,230);
 local(x,y,0,z);
 flare(0,0,r*(2+life*1.6),ice,.25+life*.45);
 arc(0,0,r,'#04070f');
 let key=slots()+JSON.stringify(home.grown);
 if(key!==groundKey){
  groundKey=key;ground=el(256,256);let b=ground.getContext('2d');b.beginPath();b.arc(128,128,127,0,T);b.clip();
  home.grown.forEach((g,i)=>{if(!g)return;let a=slotAngle(i);for(let k of new Set([floor(g.k/10),g.k%10]))flare(128+cos(a+k*.07)*104,128+sin(a+k*.07)*104,64+g.l*9,lights[k],.4+g.l*.06,64+g.l*9,b)})
 }
 c.drawImage(ground,-r,-r,2*r,2*r);
 flare(0,0,r*.95,'#80ffd5',.2+life*.5+.05*sin(t*1.3)); // the savings glow from inside
 let q2=rng(home.n*77+5);for(let i=0;i<9;i++){let a=q2()*T,d=sqrt(q2())*r*.9,w=3+q2()*r*.16;arc(cos(a)*min(d,r-w),sin(a)*min(d,r-w),w,'#00000040',ice+'26',1)}
 arc(0,0,r,null,ice+'b0',1.3);
 let life2=cl(z*12-.6,0,1);if(life2)home.grown.forEach((g,i)=>{
  if(!g)return;let a=here&&i===born?cl((age-bornAt)*1.6,0,1):1,e=(a<1?1-(1-a)**3*cos(a*9):1)*(.72+g.l*.16);
  local(0,0,slotAngle(i)+PI/2);c.globalAlpha*=life2;c.translate(0,-r);c.scale(e,e);thing(g.k,t+i*1.9);done()
 });
 if(here&&!clean){
  for(let i=0;i<n;i++){
   let g=home.grown[i],a=slotAngle(i),h=r+(g?16+38*(.72+g.l*.16):15);if(full(g)||!ripe())continue;
   local(cos(a)*h,sin(a)*h);flare(0,0,15+3*sin(age*3.5+i),'#80ffd5',.75);
   label('+',0,.5,12,white,'center',700);done()
  }
  let gap=wealth()-home.shown;
  if(gap>1)for(let i=0;i<min(26,gap);i++){let k=mod(age*.7+i*.37,1),a=i*2.4+k,d=r+(1-k)*120;flare(cos(a)*d,sin(a)*d,8,'#53eabd',k);diamond(cos(a)*d,sin(a)*d,2.4,'#80ffd5',true)}
 }
 [...archive].slice(-8).forEach((m,i)=>{let a=t*.16+i*T/8,g=tint[relic(m).grade];flare(cos(a)*(r+64),sin(a)*(r+64),11,g,.7);arc(cos(a)*(r+64),sin(a)*(r+64),2.6,g)});
 done();c.restore();
 if(!here&&z*span>=260)label(home.name,x,y+(r+62)*z+10,12,ice,'center',600)
}
const shine=()=>13+9*Math.log2(1+shards/25); // light kept, not light spent
function mapHome(){ // on the far map the planet is a star, as bright as it is rich
 let q=away(),x=sx(q.x),y=sy(q.y),w=shine()*cl(.4+viewScale*span/30,0,1);if(edge(x,y,-w))return;
 flare(x,y,w*1.6,'#80ffd5',.55);flare(x,y,w,ice,1);glitter(c,x,y,w*.4,'#e8fffb');
 if(distance(me,q)*viewScale<14)arc(x,y,13,null,ice+'88',1);
 label(home.name,x,y+w*.35+17,12,'#d8fff6','center',600)
}
function wayHome(){ // home is always somewhere on the rim when it is out of sight
 if(atHome())return;
 let q=away(),x=sx(q.x),y=sy(q.y),m=30,l=m,t=compact?92:110,b=H-(compact?132:140);
 if(x>8&&x<W-8&&y>70&&y<H-90)return;
 let u=W/2,v=(t+b)/2,dx=x-u,dy=y-v,k=min((u-m)/abs(dx||1),(b-t)/2/abs(dy||1)),px=u+dx*k,py=v+dy*k,d=distance(me,q);
 local(px,py,atan2(dy,dx));flare(0,0,22,ice,.55);path([15,-5,21,0,15,5],null,ice,1.8);done();house(px,py,.8,ice);
 label(adrift()?home.name:d>=1000?(d/1000).toFixed(1)+' km':round(d/10)*10+' m',cl(px,38,W-38),py+(dy>abs(dx)?-20:19),10.5,ice,'center',600,true);
 taps.push({x:px,y:py,r:27,f:headHome})
}
function house(x,y,s,g){local(x,y,0,s);path([-10,0,0,-10,10,0],null,g,2.2);path([-7,-1,-7,9,7,9,7,-1],null,g,2);path([-2,9,-2,3,2,3,2,9],null,g,1.5);done()}
function pill(s,y){
 c.font='600 14px sans-serif';let w=c.measureText(s).width+34;box(W/2-w/2,y-18,w,36,18,'#060c18e2','#71dff76e');label(s,W/2,y+.5,14,white,'center',600)
}
function homeHud(){
 let here=atHome();
 $('nest').hidden=!!here;$('friend').hidden=!here||clean||home.grown.filter(Boolean).length<3;
 if(visible||clean)return;
 let r=compact?24:27,y=H-r-(H<460?18:compact?43:47);
 if(!here){
  let x=(compact?23:41)+r,p=hover==='nest';region('nest',x-r-4,y-r-5,2*r+8,2*r+10);
  if(affordable())flare(x,y,r*(1.7+.15*sin(age*3)),'#80ffd5',.6);
  arc(x,y,r+2,p?'#1b3444ec':'#070d19db','#afddfc34');arc(x,y,r-2,null,ice,2.3);house(x,y+1,1,ice)
 }else if(!$('friend').hidden){
  let w=132,x=W/2-w/2,p=hover==='friend';region('friend',x,y-21,w,42);
  box(x,y-21,w,42,21,p?'#143038ee':'#05171de8',ice+'88');label('Show a friend',W/2,y+.5,14,white,'center',600)
 }
 if(notice>0)return;
 let n=home.grown.filter(Boolean).length,verb=coarse?'Tap':'Click';
 if(here&&ripe()&&n<3)pill(verb+' a +',y);
 else if(here&&!home.trips)pill(verb+' space to fly and gather light',y);
 else if(here&&!home.arm&&shards>=armour[0])pill('Armour lets you nearer the sun',compact?y-70:y);
 else if(!here&&!adrift()&&!home.trips&&cargo>8)pill('Now take it home',compact?y-64:y)
}
async function shareHome(){
 clean=true;world();clean=false;
 c.save();c.shadowColor='#000';c.shadowBlur=9;label(home.name,W/2,H-100,30,white,'center',700);label('✦ '+wealth()+' light gathered  ·  UMBRA',W/2,H-68,14,sub,'center',500);c.restore();
 hand(new File([await new Promise(r=>canvas.toBlob(r))],'my-planet.png',{type:'image/png'}),'Picture saved')
}
async function hand(file,done){ // the share sheet on a phone, a download elsewhere
 if(coarse)try{if(navigator.canShare?.({files:[file]})){await navigator.share({files:[file]});return}}catch(e){if(e.name==='AbortError')return}
 let a=document.createElement('a'),u=URL.createObjectURL(file);a.href=u;a.download=file.name;a.click();setTimeout(()=>URL.revokeObjectURL(u),30000);alertMe(done,3)
}
