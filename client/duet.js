// SPDX-License-Identifier: MPL-2.0
// Two nearby pulses light a larger area. The resulting bit mask is idempotent.
let mine=-1e5,theirs=-1e5,resonance=0;
function resonate(){
 let ally=publicMode?airAlly:teammate();
 if(publicMode&&ally&&distance(me,ally)>540)return false;
 if(!ally||abs(theirs-mine)>3000||mine<0||theirs<0)return false;
 mine=theirs=-1e5;resonance=3.2;light=.43;
 let gained=0;
 for(let p of mission)if(min(distance(p,me),hypot(p.x-ally.tx,p.y-ally.ty))<=420)gained|=1<<p.i;
 for(let v of [ally,me])shots.push({x:v.x,y:v.y,r:420,max:1.52,life:1.52,col:v===me?ice:pink,burst:true});
 if(!publicMode)newBits(gained);
 for(let f of [330,494,659,831,988])bell(f,1.9,(f-330)*.00052);
 if(!gate)alertMe('Resonance · 420 m',2.6);
 return true
}
function bridge(a,b){
 let x=sx(a.x),y=sy(a.y),dx=sx(b.x)-x,dy=sy(b.y)-y,r=hypot(dx,dy);
 if(r<5)return;
 let f=cl(resonance,0,1)*cl((3.2-resonance)*3,0,1),n=cl(Math.floor(r/7),18,130);
 local(x,y,atan2(dy,dx));c.globalCompositeOperation='lighter';
 let tone=c.createLinearGradient(0,0,r,0);
 tone.addColorStop(0,ice);tone.addColorStop(.5,'#ede3ff');tone.addColorStop(1,pink);
 for(let j=0;j<5;j++){
  c.beginPath();c.moveTo(0,0);
  for(let k=1;k<=n;k++){
   let t=k/n,amplitude=sin(t*PI)*(9+15*min(1,r/230))*f;
   c.lineTo(r*t,amplitude*sin(t*9+age*5+j*1.32))
  }
  c.strokeStyle=tone;c.lineWidth=j===0?3:1.2;c.globalAlpha=(j===0?.7:.53)*f;c.stroke()
 }
 for(let i=0;i<26;i++){
  let k=mod(i*.373+age*(.38+.11*cos(i*19)),1);
  let h=sin(k*PI)*sin(9*k+age*5+i*1.42)*(i+5)*f;
  flare(k*r,h,i%2?6:4,i%2?ice:pink,f*.85);
 }
 flare(r*.5,0,73,'#9598ff',f*.8);glitter(c,r*.5,0,17,'#fff3fb');done()
}
