// SPDX-License-Identifier: MPL-2.0
// The lens and the atmosphere are deterministic. Shade them once per sector.
function universe(W,H,ox,oy,R,px,py,pr,level,coarse){
 const A=new Uint8ClampedArray(W*H*4),noise=new Float32Array(65536);
 let seed=Math.imul(12821+level,0x4d62c571)>>>0;
 function rnd(){seed^=seed<<13;seed^=seed>>>17;seed^=seed<<5;return (seed>>>0)*2.3283064365386963e-10}
 for(let k=0;k<65536;k++)noise[k]=rnd()
 const {cos,sin,abs,pow,max,min,exp,sqrt,atan2,floor}=Math;
 function n(x,y){
  let a=floor(x),b=floor(y),k=(a+(b<<8))&65535;
  x-=a;y-=b;x*=x*(3-2*x);y*=y*(3-2*y);
  return (1-y)*(noise[k]*(1-x)+noise[(k+1)&65535]*x)+y*(noise[(k+256)&65535]*(1-x)+noise[(k+257)&65535]*x)
 }
 function fb(x,y,j=5){let r=0,v=.55;for(let i=0;i<j;i++){
   r+=v*n(x,y);let a=x*1.63+y*1.36;x=y*1.63-x*1.36+17;y=a;v*=.5
 }return r}
 function bell(z){return 1/(1+z*z)}
 const tilt=[0,-.257,.196,-.102,.32,-.22][1+(level-1)%5],cs=cos(tilt),sn=sin(tilt);
 let band=new Float32Array(4096),line=new Float32Array(4096);
 for(let i=0;i<4096;i++){
   band[i]=fb(i*.044,9,6);line[i]=n(i*.52,17);
 }
 let i=0;
 for(let Y=0;Y<H;Y++){
 for(let X=0;X<W;X++){
   let u=(X-ox)/R,v=(Y-oy)/R,x=u*cs+v*sn,y=v*cs-u*sn,r=sqrt(x*x+y*y);
   let a=(X-W*.22)/H,b=(Y-H*.35)/H;
   let q=fb(3*a+1,3*b,3), t=fb(5*a-q*2,6*b+q,3);
   let z=fb(a*6+3*t,b*8+q*3,coarse?4:7);
   let w=fb(a*11+1.35*z+q*5,b*12+1.6*t,coarse?3:6);
   let m=bell((b-.36*a-.14+q*.44-t*.37)*4.8)*bell(a*1.65);
   let h=max(0,.64-z)*(.6+t)*(.32+w*w*3.0)*(.25+m*1.4);
   let fog=(.4+q*.6)*(.25+2.5*h*h+1.35*h)+w*.3+.44*m;
   let l=bell((b+1.6*a-.04+.5*(z-.5))*5)*max(.12,.92-w)*max(0,z-.35)*3;
   let rd=1+fog*5+l*12,gn=2+fog*12+h*25+l*75,bl=6+fog*22+h*36+l*118;
   let shadow=1,lum=0,rim=0,etch=0;
   if(r<1.02)shadow=max(0,(r-.994)*38);
   let ga=bell((r-1)*2.4),dop=1-.42*x/max(1,r);
   if(r>.976){
     let az=atan2(y,x),D=r-1,bandR=D*(y<0?1.04:1.85);
     let s=bandR*420+115+sin(az*4)*2.2+az*1.5;
     let streak=band[(s|0)&4095]*.85+line[(s|0)&4095]*.4;
     let grit=coarse?.5:n(az*27,bandR*90);
     let top= y<0?1:.4;
     let light= .13+1.2*pow(min(1,abs(x/r)),6)+top*.25;
     rim=dop*(.24+light)*(.25+streak*1.4+grit*.3)*bell((bandR-.084)*7.4)*min(1,max(0,D*55));
     rim+= (1.24+.82*dop)*bell(D*175)+.64*bell((D-.015)*80);
     rim+=.48*bell((D-.245)*36)*top*(.22+grit)*streak;
     lum+=rim*bell(max(0,r-1.28)*3);
   }
   let curve=.245*bell(x*.77)+.036*sin(x*.83),dist=y-curve;
   let scale=.054+abs(x)*.049, da=dist/scale,depth=sqrt(x*x+da*da*.32);
   if(abs(da)<15){
     let s=540+da*38+dist*110+sin(.74*x)*8,ang=atan2(da,x);
     let e=n(s*.11,x*4), sub=band[(s+e*6|0)&4095]*.86+.1+line[(s|0)&4095]*.47;
     let warp=1+2.8*max(0,.94-x*x);
     let e2=dist*warp/scale;
     let f=bell(e2*.99)*(.12+e*.74+sub*sub*1.8)+.36*bell((e2+.47)*4)*sub+2*bell(e2*6);
     let d=bell(x*.47)*(.72+dop*.55);
     etch=d*f*(.76+.24*w);
     lum+=etch;
   }
   let f= (ga*.27+(.019+.135*bell(x*.57))*bell(dist*2.1))*(.42+z*.85+w*.8)*dop*shadow;
   f+=.008*bell(dist*.6)*bell(x*.23);
   let dust=bell(dist/(.21+abs(x)*.051))*max(0,w*2.1-z-.55)*.24;
   let st=lum+f+dust*shadow;
   let alpha=shadow*.98+.02;
   rd=rd*alpha+302*(1-exp(-1.65*st));gn=gn*alpha+283*(1-exp(-.67*pow(st,1.13)));bl=bl*alpha+277*(1-exp(-.39*pow(st,1.32)));
   let gl=bell(dist*18)*bell((x+1.12)*1.1);
   rd+=40*gl;gn+=18*gl;bl+=8*gl;
   let U=(X-px)/pr,V=(Y-py)/pr,P=U*U+V*V;
   if(P<1.65){
     let d=sqrt(P),g=max(0,.61*U-.792*V);
     if(P<1){
       let Z=sqrt(1-P),j=max(0,g-Z*1.21);
       let k=fb(U*5+Z*4,V*7+Z*3,5);
       let c=fb(17*U+Z*9+k*4,15*V-Z*16+3*k,coarse?4:7);
       let p=fb(61*U+Z*41+6*c,59*V+k*7,coarse?3:5);
       let ridge=max(0,(c+p*.32+k*.2-.698)*3.5);
       let mat=j*(.44+p*.55+ridge*ridge*2.8);
       rd=3+4*k+mat*51;gn=6+7*k+mat*85;bl=13+15*k+mat*87;
       let air=pow(max(.001,g),3)*exp((d-1)*11);
       rd+=air*40;gn+=air*138;bl+=air*201;
       if(c>.57&&k>.59&&p>.54&&j<.08){
         let city=pow(rnd(),26)*n(U*550,V*550)*200;rd+=city;gn+=city*.61;bl+=city*.23
       }
     }
     let at=g*g*bell((d-1)*(d>1?28:113)), edge=bell((d-.996)*240)*g;
     rd+=45*at+159*edge;gn+=121*at+190*edge;bl+=168*at+190*edge
   }
   let grain=(rnd()-.5)*(3.6+min(1,st)*14+h*9);
   switch((level-1)%5){
   case 1: [rd,gn,bl]=[bl*.84+rd*0.16,gn*.92+rd*.12,rd];break;
   case 2: [rd,gn,bl]=[rd*.88+gn*.15,gn*.51+bl*.38,bl*.89+rd*.38];break;
   case 3: [rd,gn,bl]=[gn,rd,bl*.66+gn*.6];break;
   case 4: [rd,gn,bl]=[rd*.74+bl*.28,gn*.81,bl*.95+rd*.25];break;
   }
   A[i++]=rd+grain;A[i++]=gn+grain;A[i++]=bl+grain;A[i++]=255
 }}
 return A;
}
