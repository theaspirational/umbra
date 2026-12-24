// SPDX-License-Identifier: MPL-2.0
// One size of QR code: version 5, level L, mask 0, up to 106 bytes. A phone
// camera reads it by itself, so the game needs no scanner.
function qrCode(text){
 const N=37,data=[...enc.encode(text)],bits=[],ec=Array(26).fill(0),power=[],log=[];
 if(data.length>106)return null;
 const put=(v,n)=>{while(n--)bits.push(v>>n&1)};
 put(4,4);put(data.length,8);for(let b of data)put(b,8);put(0,min(4,864-bits.length));while(bits.length%8)bits.push(0);
 for(let i=0;bits.length<864;i++)put(i%2?17:236,8);
 // Reed-Solomon over GF(256): 108 data bytes, 26 to repair them.
 for(let i=0,x=1;i<255;i++){power[i]=x;log[x]=i;x=x<<1^(x>>7)*285}
 const mul=(a,b)=>a&&b?power[(log[a]+log[b])%255]:0;
 let g=[1];for(let i=0;i<26;i++)g=[...g,0].map((v,j)=>v^(j?mul(g[j-1],power[i]):0));
 for(let i=0;i<108;i++){
  let lead=ec.shift()^parseInt(bits.slice(i*8,i*8+8).join(''),2);ec.push(0);
  for(let j=0;j<26;j++)ec[j]^=mul(g[j+1],lead)
 }
 for(let v of ec)put(v,8);put(0,7);
 const m=Array.from({length:N},()=>Array(N)); // rows of dark modules, empty where data goes
 const ringAt=(x,y,r,R)=>{for(let v=-R;v<=R;v++)for(let u=-R;u<=R;u++)if(m[y+v]&&x+u>=0&&x+u<N){let k=max(abs(u),abs(v));m[y+v][x+u]=r.includes(k)}};
 for(let i=0;i<N;i++)m[6][i]=m[i][6]=i%2===0;
 ringAt(3,3,[0,1,3],4);ringAt(N-4,3,[0,1,3],4);ringAt(3,N-4,[0,1,3],4);ringAt(30,30,[0,2],2);
 [...'111011111000100'].forEach((b,i)=>{ // level L, mask 0
  b=b==='1';
  m[8][i<6?i:i<8?i+1:N-15+i]=b;
  m[i<7?N-1-i:i<9?15-i:14-i][8]=b;if(i===7)m[8][N-8]=b
 });
 m[N-8][8]=true;
 for(let x=N-1,k=0,up=true;x>0;x-=2,up=!up){
  if(x===6)x--;
  for(let i=0;i<N;i++)for(let u=0;u<2;u++){let y=up?N-1-i:i;if(m[y][x-u]===undefined)m[y][x-u]=!!bits[k++]!==((x-u+y)%2===0)}
 }
 return m
}
function drawCode(text,canvas){
 let m=qrCode(text);canvas.hidden=!m;if(!m)return;
 let s=8,g=canvas.getContext('2d'),n=(m.length+8)*s;canvas.width=canvas.height=n;
 g.fillStyle='#fff';g.fillRect(0,0,n,n);g.fillStyle='#000';
 m.forEach((row,y)=>row.forEach((on,x)=>{if(on)g.fillRect((x+4)*s,(y+4)*s,s,s)}))
}
