// SPDX-License-Identifier: MPL-2.0
// Manta · edition 02. Purely local, driven by either pilot's existing signal.
let wake=-100,wakeSector=0;
function manta(){
 const t=age-wake;
 if(t>=11||wakeSector!==stage||mapMix>.8)return;
 const phase=t*.63,F=cl(min(t*1.5,(11-t)*.74),0,1)*(1-mapMix);
 const S=min(W*.172,H*.252),x=W*(.215+t*.058),y=H*(.44-.005*t+.125*cos(phase-1.4));
 local(x,y,-.42+.27*cos(phase),S);
 c.globalCompositeOperation='lighter';c.lineJoin='round';
 const tint=resonance>0?'#ffc283':'#6efaff';
 function ink(a,color=tint){c.globalAlpha=a*F;c.strokeStyle=color}
 function node(u,v){
  let a=abs(u),w=a**1.52,flutter=2.4*t-3.1*a-1.7*v,roll=.49+.26*sin(t*1.15);
  let h=.16*cos(a*PI)+w*.46*sin(flutter)+v*v*.13;
  let z=u*cos(roll)+h*sin(roll),q=1+.14*(h*cos(roll)-u*sin(roll));
  let r=.58-.87*a**1.24+.115*sin(PI*a)-v*(1-a)*(.98-.26*sin(a*PI*1.26));
  return [(r+.038*sin(t*2+v*3)*v)*q,z*q]
 }
 function thread(n,pt,a,k,w=1){
  ink(a,k);c.beginPath();for(let i=0;i<=n;i++)c.lineTo(...pt(i/n));c.lineWidth=w/S;c.stroke()
 }
 flare(0,0,.86,'#07a4ff',F*.46,.6);
 for(let j=0;j<=19;j++){
  let z=j/19;
  thread(32,u=>node(u*2-1,z),j===0?.92:j===19?.66:.17,tint,j===0?1.65:.88)
 }
 for(let j=-21;j<=21;j++){
  let a=j/21;
  thread(10,v=>node(a,v),.26+.13*sin(j*12+t*2),'#a7d2ff');
  const [p,q]=node(a,.34+.16*cos(j*.61+t*2));
  c.globalAlpha=F*(.45+.4*sin(j*.68-t*4));arc(p,q,.008,'#d1ffff')
 }
 for(let j=-2;j<=2;j++){
  thread(36,v=>{
   let [p,q]=node(j*.039,1);
   return [p-1.58*v,q+v*(.16*sin(v*6-t*2)+.055*j*v)]
  },j===0?.83:.34,j?'#7ca8ff':tint)
 }
 for(let s of [-1,1]){
  thread(13,v=>{let [p,q]=node(s*.168,0);return[p+.255*v,q+s*.048*sin(v*4)]},.9,tint,1.75);
  let [p,q]=node(s*.158,.05);flare(p,q,.076,'#d9ffff',F)
 }
 c.globalAlpha=F;c.scale(1/S,1/S);glitter(c,.14*S,.15*S,13,tint);done()
}
