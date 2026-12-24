// SPDX-License-Identifier: MPL-2.0
// Other pilots. A packet holds where a spirit is, how it moves and how it looks.
// Light, health, the planet and its name never leave the device.
const pilots=new Map,words='Ash Birch Comet Dune Ember Fern Glow Heron Iris Juniper Kite Lark Moss Nova Onyx Pearl Quill Raven Sable Tide'.split(' ');
const callsign=id=>words[id%20]+' '+(10+floor(id/20)%90),hueOf=id=>lights[floor(id/1800)%5];
const HEAR=2600,LIMIT=160; // how far a voice carries, how many pilots a device follows
const parted=new Map; // last number of those who said goodbye: the slower server may still bring older ones
let serial=0,last=null,lastSent=-1e5,crowdAt=0,left=false;
const gX=()=>gx(stage)*span+me.x,gY=()=>gy(stage)*span+me.y;
const apart=p=>hypot(p.x-gX(),p.y-gY());
const crowdFactor=()=>max(1,pilots.size/12); // more pilots, fewer packets from each
function self(){
 let still=visible||document.hidden;
 return{X:gX(),Y:gY(),vx:still?0:me.vx,vy:still?0:me.vy,a:atan2(sin(me.a),cos(me.a)),arm:home.arm,...tailLook(),flags:(me.boost?1:0)|(document.hidden?4:0)}
}
function encode(p,quit){
 let b=new Uint8Array(28),d=new DataView(b.buffer);
 b[0]=6;b[1]=quit?2:p.flags;d.setUint32(2,pilotID);d.setUint32(6,++serial);
 d.setInt32(10,round(p.X*10));d.setInt32(14,round(p.Y*10));d.setInt16(18,round(p.vx*10));d.setInt16(20,round(p.vy*10));
 d.setInt16(22,round(p.a*1e4));b[24]=p.arm;b[25]=p.tail;b[26]=p.gold;return b
}
function announce(quit){
 if(!online||resting()&&!quit)return;
 last=self();lastSent=now();broadcast(encode(last,quit))
}
function greet(){lastSent=-1e5;hail();if(online&&!readLocal('met')&&saveLocal('met','1'))alertMe('Online · other pilots can see you',4)}
// Say something only when the others' guess of our flight has gone wrong.
function transmit(){
 if(!online||left||resting()||!connected())return;
 let t=now()-lastSent,p=self(),f=crowdFactor(),s=min(t/1000,2.6);
 if(!last)return announce();
 let near=[...pilots.values()].some(p=>apart(p)<HEAR),miss=hypot(last.X+last.vx*s-p.X,last.Y+last.vy*s-p.Y);
 let changed=p.flags!==last.flags||p.arm!==last.arm||abs(p.tail-last.tail)>2||!p.tail!==!last.tail;
 if(t>f*(near?240:900)&&(miss>(near?9:90)||near&&abs(sin(p.a-last.a))>.25)||t>f*900&&changed||t>f*(p.vx||p.vy?2000:4000))announce()
}
// Anyone can send anything here. Whatever does not fit the format is dropped.
function hear(a){
 if(!online||a.length<11)return;
 let d=new DataView(a.buffer,a.byteOffset,a.length),id=d.getUint32(2),n=d.getUint32(6),p=pilots.get(id),t=now();
 if(!id||id===pilotID||!n)return;
 if(a[0]===7){if(p&&n>p.said){p.said=n;listenTo(p,a.subarray(10))}return}
 if(a[0]!==6||a.length!==28||a[1]>7||p&&n<=p.n)return;
 if(n<=(parted.get(id)||0))return;
 if(a[1]&2){pilots.delete(id);parted.set(id,n);if(parted.size>500)parted.delete(parted.keys().next().value);return}
 let X=d.getInt32(10)/10,Y=d.getInt32(14)/10,vx=d.getInt16(18)/10,vy=d.getInt16(20)/10,r=hypot(X,Y);
 if(r>(rim+.2)*span||r<sunR||hypot(vx,vy)>700||a[24]>4||a[25]>60||a[26]>a[25])return;
 if(!p){
  if(pilots.size>=LIMIT)return;
  p={id,x:X,y:Y,a:0,trail:[],track:[],said:0,flow:0,call:callsign(id),col:hueOf(id),wisp:{dx:36,dy:-24,vx:0,vy:0}};pilots.set(id,p);
  if(connected()&&pilots.size<4){alertMe(p.call+' is here',2.4);bell(659,.5);bell(988,.6,.15)}
  lastSent=min(lastSent,t-3500) // answer a newcomer soon
 }
 if(hypot(X-p.x,Y-p.y)>1500){p.x=X;p.y=Y;p.track=[];p.trail=[]}
 Object.assign(p,{n,heard:t,tX:X,tY:Y,vx,vy,ta:d.getInt16(22)/1e4,boost:a[1]&1,away:a[1]&4,arm:a[24],tail:a[25],gold:a[26]})
}
function sweep(){
 for(let [id,p] of pilots)if(now()-p.heard>(p.away?15e4:13e3*crowdFactor()))pilots.delete(id)
}
function crowd(dt){ // glide toward where the last packet says each pilot should be now
 let k=1-exp(-dt*9);
 for(let p of pilots.values()){
  let s=min((now()-p.heard)/1000,2.6),w=p.wisp,q=age*.61+p.id%7;
  p.x+=(p.tX+p.vx*s-p.x)*k;p.y+=(p.tY+p.vy*s-p.y)*k;p.a+=atan2(sin(p.ta-p.a),cos(p.ta-p.a))*k;
  w.vx+=((49*cos(q)-p.vx*.076-w.dx)*19-8.4*w.vx)*dt;w.vy+=((39*sin(q)-p.vy*.076-w.dy)*19-8.4*w.vy)*dt;
  w.dx+=w.vx*dt;w.dy+=w.vy*dt;w.x=p.x+w.dx;w.y=p.y+w.dy;
  follow(p.track,p);p.flow+=(p.tail-p.flow)*(1-exp(-dt*2.5))
 }
}
const here=p=>({x:p.x-gx(stage)*span,y:p.y-gy(stage)*span});
function beside(p){ // a spot next to a pilot, on our side
 let q=here(p),d=distance(me,q)||1;return{x:q.x+(me.x-q.x)/d*70,y:q.y+(me.y-q.y)/d*70}
}
function visit(p){
 if(shutBy('heat',hypot(p.x,p.y)/(rim*span))){alertMe('Too hot there for your armour',2.4);bell(165,.4);return}
 homeView();steerTo(beside(p));homing=p;moved=true;alertMe('Flying to '+p.call,2)
}
function drawOthers(){
 let dt=cl((clock-crowdAt)/1000,0,.1);crowdAt=clock;
 if(!pilots.size)return;
 crowd(dt/2);crowd(dt/2);
 let list=[...pilots.values()].sort((a,b)=>apart(a)-apart(b)),u=gx(stage)*span,v=gy(stage)*span,arrows=0;
 cx+=u;cy+=v; // pilots live in coordinates around the sun
 let body=near(150,330),dot=1-near(190,480);
 for(let [i,p] of list.entries()){
  let x=sx(p.x),y=sy(p.y);
  if(edge(x,y,-90-p.flow*28*viewScale))continue;
  c.save();c.globalAlpha=p.away?.42:1;
  if(i<12)drawTail(p,p.track,p.flow,p.gold/p.tail);
  if(body&&i<12){if(near(420,421)&&stamp===clock)record(p,dt);else p.trail.length=0;spirit(p,false)}
  if(!edge(x,y,-12)){
   let k=body&&i<12?dot:1;
   if(k){c.save();c.globalAlpha*=k;flare(x,y,22,p.col,.8);arc(x,y,6,'#021017',p.col,1.4);local(x,y,p.a);path([4,0,-2,-2,-1,0,-2,2],white);done();c.restore()}
   if(i<24)label(p.call,x,y+18+22*near(330,900)*max(1,viewScale/scale),11,p.col,'center',600)
  }
  c.restore();
  if(!atHome())taps.push({x,y,r:22,f:()=>visit(p)})
 }
 cx-=u;cy-=v;
 if(atHome()||mapMix>.8)return;
 for(let p of list)if(!p.away&&arrows<3){ // where the nearest pilots are when they are out of sight
  let q=here(p),x=sx(q.x),y=sy(q.y),d=apart(p),m=30,t=compact?120:110,b=H-(compact?132:140);
  if(x>8&&x<W-8&&y>70&&y<H-90)continue;
  let U=W/2,V=(t+b)/2,dx=x-U,dy=y-V,k=min((U-m)/abs(dx||1),(b-t)/2/abs(dy||1)),px=U+dx*k,py=V+dy*k;
  arrows++;for(let n=0;n<6&&taps.some(v=>abs(v.x-px)<60&&abs(v.y-py)<44);n++)py+=py<V?46:-46;
  local(px,py,atan2(dy,dx));flare(0,0,18,p.col,.5);path([13,-4,18,0,13,4],null,p.col,1.7);done();arc(px,py,5,p.col+'55',p.col,1.6);
  let s=p.call+' '+(d<1e3?meters(d):(d/1e3).toFixed(1)+' km');c.font='600 10.5px ui-monospace,Menlo,monospace';let w=c.measureText(s).width/2+8;
  label(s,cl(px,w,W-w),py+18,10.5,p.col,'center',600,true);taps.push({x:px,y:py,r:24,f:()=>visit(p)})
 }
}
function status2(y){ // who you are to the others, and how many of them there are
 if(!online)return;
 let on=connected(),n=pilots.size;
 arc(4,y,3.4,on?hueOf(pilotID):sub+'88');
 label(on?callsign(pilotID)+' · '+(n?n+(n>1?' others':' other'):'online'):brokers.every(b=>b.fail>1)?'No signal':'Connecting…',15,y,11,sub,'left',500,true)
}
function setOnline(v){
 if(v===online)return;
 if(!v)announce(1);
 online=v;saveLocal('solo',v?'0':'1');pilots.clear();last=null;
 tune(channel,v&&hear);if(v)redial()
}
setInterval(()=>{maintain();transmit();sweep();nearby();keepUp()},120);
document.addEventListener('visibilitychange',()=>{if(!left){if(connected())announce();if(!document.hidden)redial()}});
// A closing page turns hidden after it says goodbye, and must not say hello again.
addEventListener('pagehide',()=>{if(connected())announce(1);left=true});
addEventListener('pageshow',()=>{left=false;lastSent=-1e5;redial()});addEventListener('online',redial);
