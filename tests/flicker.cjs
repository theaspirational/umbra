// SPDX-License-Identifier: MPL-2.0
// A message goes from a screen to a camera. The camera here is made of numbers: it stands askew, shakes, is out of focus and noisy.
const load=require('./compat.cjs'),assert=require('node:assert/strict'),crypto=require('node:crypto');
let s=11;const rnd=()=>(s=s*48271%2147483647)/2147483647,span=(a,b)=>a+(b-a)*rnd();
const N=53,Q=N+8;
// What a camera of size w x h sees of a code whose four outer corners are at these places.
function look(dark,w,h,quad,{blur=0,noise=0,light=[20,235],shine=0}={}){
 // Unit square to the quad, then backwards for every pixel.
 const [[x0,y0],[x1,y1],[x2,y2],[x3,y3]]=quad,dx1=x1-x2,dx2=x3-x2,dy1=y1-y2,dy2=y3-y2,sx=x0-x1+x2-x3,sy=y0-y1+y2-y3,z=dx1*dy2-dx2*dy1;
 const g=(sx*dy2-dx2*sy)/z,k=(dx1*sy-sx*dy1)/z,a=x1-x0+g*x1,b=x3-x0+k*x3,d=y1-y0+g*y1,e=y3-y0+k*y3;
 const I=[e-y0*k,x0*k-b,b*y0-x0*e,y0*g-d,a-x0*g,x0*d-a*y0,d*k-e*g,b*g-a*k,a*e-b*d];
 let out=new Float32Array(w*h);const shot=(x,y)=>{const t=I[6]*x+I[7]*y+I[8],u=(I[0]*x+I[1]*y+I[2])/t*Q-4,v=(I[3]*x+I[4]*y+I[5])/t*Q-4;
  if(u<-4||v<-4||u>=N+4||v>=N+4)return 90+30*Math.sin(x/37)+20*Math.cos(y/23);const i=Math.floor(u),j=Math.floor(v);return i>=0&&j>=0&&i<N&&j<N&&dark[i+N*j]?light[0]:light[1]};
 for(let y=0;y<h;y++)for(let x=0;x<w;x++)out[x+w*y]=(shot(x+.25,y+.25)+shot(x+.75,y+.75)+shot(x+.25,y+.75)+shot(x+.75,y+.25))/4+shine*x/w;
 for(let pass=0;pass<blur;pass++){const c=out.slice();for(let y=1;y<h-1;y++)for(let x=1;x<w-1;x++){const i=x+w*y;out[i]=(4*c[i]+2*(c[i-1]+c[i+1]+c[i-w]+c[i+w])+c[i-w-1]+c[i-w+1]+c[i+w-1]+c[i+w+1])/16}}
 const px=new Uint8ClampedArray(4*w*h);for(let i=0;i<w*h;i++){const v=out[i]+noise*(rnd()+rnd()-1);px[4*i]=px[4*i+1]=px[4*i+2]=v;px[4*i+3]=255}return px}
const quad=(w,h,size,{turn=0,lean=0}={})=>{const c=Math.cos(turn),n=Math.sin(turn),r=size/2,at=(x,y)=>{const X=c*x-n*y,Y=n*x+c*y,z=1+lean*X/r*.5+lean*.6*Y/r*.5;return[w/2+X/z,h/2+Y/z]};return[at(-r,-r),at(r,-r),at(r,r),at(-r,r)]};
module.exports={look,quad};

if(require.main===module){
 const g=load(process.argv[2]),here=b=>g('a=>Uint8Array.from(a)')([...b]),kind='bigCode.cljs$core$IDeref$_deref$arity$1?.(null)';
 const text=(a,b)=>Buffer.from(a||[]).equals(Buffer.from(b));
 g('var bigKind=null');const draw=bytes=>{let rows=new Uint8Array(N*N);g('(b,c)=>drawBig(b,c)')(here(bytes),{width:0,height:0,getContext:()=>({fillRect(x,y,w){if(w<100)rows[x/8-4+N*(y/8-4)]=1}})});return rows};
 // ---------- reading one picture ----------
 const clear={size:420},views=[['straight',clear,{}],['turned',{size:400,turn:.5},{noise:20}],['upside down',{size:400,turn:3.1},{noise:20}],['leaning',{size:430,turn:.1,lean:.2},{noise:20}],['leaning the other way',{size:430,turn:-.3,lean:-.2},{noise:20}],
  ['small',{size:250},{noise:12}],['out of focus',{size:430,turn:.2},{blur:3,noise:16}],['pale, in the sun',{size:430,lean:.15},{light:[110,190],shine:50,noise:16}],['dark',{size:430},{light:[8,70],noise:10}]];
 for(const [name,at,how] of views){let good=0;for(let i=0;i<4;i++){const b=crypto.randomBytes(230),px=look(draw(b),600,600,quad(600,600,at.size*span(.96,1.04),{turn:(at.turn||0)+span(-.05,.05),lean:at.lean}),how);if(text(g('readPicture')(px,600,600),b))good++}assert(good>=3,name+' '+good)}
 // A card fills less than a fifth of a picture. The rest is empty, and its chequered pattern must not pass for corners.
 for(const [turn,lean] of [[0,0],[1.57,0],[3.14,0],[0,.1]]){const m=here(crypto.randomBytes(41));let good=0;for(let i=0;i<4;i++){const b=g('picture')(m,i),px=look(draw(b),600,600,quad(600,600,430*span(.96,1.04),{turn:turn+span(-.02,.02),lean}),{noise:14});if(text(g('readPicture')(px,600,600)||[],b))good++}assert(good>=3,'a card held straight '+turn+' '+good)}
 for(let i=0;i<3;i++){const px=new Uint8ClampedArray(600*600*4);for(let j=0;j<px.length;j++)px[j]=i?rnd()*255:128;assert(!g('readPicture')(px,600,600))}
 console.log('PASS a code read askew, upside down, small, blurred, pale and dark');

 // ---------- repair ----------
 const mend=g('mendBlock'),clean=(()=>{const p=new Uint8Array(146);p[3]=0;return p})();
 {let g1=[1];const mul=g('mul'),pw=g('powers');for(let i=0;i<30;i++){const n=[...g1,0];for(let j=0;j<g1.length;j++)n[j+1]^=mul(g1[j],pw[i]);g1=n}
  for(let t=0;t<200;t++){const data=[...crypto.randomBytes(116)],rest=[...data,...Array(30).fill(0)];for(let i=0;i<116;i++){const l=rest[i];if(l)for(let j=0;j<31;j++)rest[i+j]^=mul(g1[j],l)}
   const word=here([...data,...rest.slice(116)]),bad=word.slice(),places=new Set;while(places.size<t%16)places.add(Math.floor(rnd()*146));for(const p of places)bad[p]^=1+Math.floor(rnd()*255);
   assert(text(mend(bad,30),word),'repairs '+places.size);if(t<40){const lost=word.slice();for(let i=0;i<25;i++)lost[i*5]^=1+Math.floor(rnd()*255);const m=mend(lost,30);assert(!m||!text(m,word))}}
  assert(text(mend(clean,30),clean))}

 // ---------- a whole message with pictures lost ----------
 for(const n of [1,33,221,222,3500,5600,9000]){const m=here(crypto.randomBytes(n)),k=Math.ceil(n/221);let worst=0;
  for(let from=0;from<30;from+=7){const c=g('collector()');let got=null,used=0;for(let i=from;!got;i++){assert(i<from+400);if(rnd()<.4)continue;used++;got=g('collectPicture')(c,g('picture')(m,i))}assert(text(got,m));worst=Math.max(worst,used)}
  assert(worst<=k+12,`${n} bytes: ${worst} pictures for ${k} blocks`)}
 // Pictures of two messages mixed up, and noise in between.
 {const a=here(crypto.randomBytes(900)),b=here(crypto.randomBytes(900)),c=g('collector()');let got=null;for(let i=0;i<9&&!got;i++){g('collectPicture')(c,g('picture')(a,i));g('collectPicture')(c,here(crypto.randomBytes(230)))}
  for(let i=0;i<40&&!got;i++)got=g('collectPicture')(c,g('picture')(b,i));assert(text(got,b))}
 console.log('PASS a message arrives with four of ten pictures lost, from any start');process.exit()
}
