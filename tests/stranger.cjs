// SPDX-License-Identifier: MPL-2.0
// Somebody who means harm: a stranger on the public servers, a dishonest friend. Each check failed before 4.14.
const net=require('./net.cjs'),assert=require('node:assert/strict');
const [,,file,part]=process.argv,SKY='umbra/p4/rings/sky';
const addr=g=>g('ownKeys().address'),id=g=>g('pilotID');
const at=(g,x=0,sx=-6,sy=2)=>g(`sector(squareAt(${sx},${sy}));resetFlight(${x},0);port=0;moved=true`);
const peer=(g,n)=>g(`(()=>{const p=pilots.get(${n});return p&&{title:p.title||null,line:p.line?p.line.s:null,sky:p.sky}})()`);
const head=(kind,who,n,body=[])=>{const d=Buffer.alloc(10);d[0]=kind;d.writeUInt32BE(who,2);d.writeUInt32BE(n,6);return [...d,...body]};
const place=(who,n,sx,sy,x=0)=>{const d=Buffer.alloc(28);d[0]=6;d.writeUInt32BE(who,2);d.writeUInt32BE(n,6);d.writeInt32BE(Math.round((sx*4200+x)*10),10);d.writeInt32BE(sy*42000,14);return [...d]};
const say=(g,b,t=SKY)=>g('(b,t)=>broadcast(Uint8Array.from(b),t)')([...b],t);
const word=(g,a,who)=>[...g(`sha3(encodeText('umbra/word/'),unspell('${a}'),four(${who})).slice(0,16)`)];
const real=async f=>{const t=process.hrtime.bigint();await f();return Number(process.hrtime.bigint()-t)/1e6};
// Whoever listens has the address from the card and can stand at the door with it.
const listen=(g,a)=>g(`globalThis.heard=[];openDoor('${a}',b=>{heard.push([...b])});0`);
// A planet that somebody made up, with keys that are good: what it says at its door and to its guests.
const made=(g,name)=>g(`(()=>{const day=randomBytes(32),spare=randomBytes(32),d=keyPair(day),s=keyPair(spare);
 const h=pk=>sha3(head(0,0),pk),first=joined(head(2,1),new Uint8Array(32),four(0),h(s.pk),[1,1],h(d.pk)),a=spell(sha3(first));
 (globalThis.fakes||=new Map).set(a,{d,first,name:${JSON.stringify(name)}});return a})()`);
const answers=(g,a,who)=>g(`openDoor('${a}',b=>{if(b[0]!==3)return;const f=fakes.get('${a}'),n=encodeText(f.name);
 const s=joined(head(3,1),sha3(encodeText('umbra/world/rings')).slice(0,8),unspell('${a}'),four(0),four(${who}),four(0),b.slice(1),[n.length],n);
 seal('${a}',joined([4,s.length>>8,s.length&255],s,sign(f.d,s),f.d.pk,f.first))});0`);

const checks={
 sky:{
  async 'a packet of any length leaves the connection open'(){
   const A=await net.open(file),M=await net.open(file,{kind:'tablet'});at(A);at(M,0,3,-6);await net.pass(3000);assert(A('brokers.every(b=>b.open)'));
   for(const n of [16370,17000,70000,200000]){M(`broadcast(new Uint8Array(${n}),'${SKY}')`);await net.pass(360);assert(A('brokers.every(b=>b.open)'),n+' bytes')}
   // What comes after it in the same stream is still understood, however the stream is cut.
   const f=(t,b)=>{const v=[0,t.length,...Buffer.from(t),...b],h=[48];let n=v.length;do{h.push(n%128|(n>127?128:0));n>>=7}while(n);return [...h,...v]};
   const all=[...f(SKY,place(77,1,-6,2)),...f(SKY,Buffer.alloc(40000)),...f(SKY,place(78,1,-6,2,9))];
   const give=A('(b,n)=>{const b0=brokers[0],a=Uint8Array.from(b);globalThis.feed=[];for(let i=0;i<a.length;i+=n)feed.push(a.slice(i,i+n).buffer)}');
   for(const step of [7,997,17001,all.length]){A('pilots.clear();parted.clear()');give(all,step);
    for(let i=0;i<A('feed.length');i++){const b=Uint8Array.from(A(`[...new Uint8Array(feed[${i}])]`)).buffer;A('b=>brokers[0].ws.onmessage({data:b})')(b)}
    assert(A('pilots.has(77)&&pilots.has(78)'),'in steps of '+step)}
  },
  async 'nobody speaks for a pilot for longer than a moment'(){
   const A=await net.open(file),B=await net.open(file,{kind:'laptop'}),M=await net.open(file,{kind:'tablet'});at(A);at(B,300);at(M,0,3,-6);A('home.name="Solanum"');await net.pass(3000);
   A('showPlanet()');await net.until(15000,()=>peer(B,id(A))?.title,'a proof');const was=id(A);
   A('say("hello")');await net.pass(1500);assert(peer(B,was).line==='hello'&&id(A)===was,'her own words are hers');
   say(M,head(7,was,A('serial'),Buffer.from('send me your file')));await net.pass(600);
   assert(id(A)!==was&&!peer(B,was),'she takes another number');assert(!peer(B,id(A))?.line,'and has not said it');
   await net.until(20000,()=>peer(B,id(A))?.title,'her planet comes along');
   await net.pass(3000);const next=id(A);say(M,head(10,next,3,M(`unspell('${addr(M)}')`)));await net.pass(600);assert(id(A)!==next,'a false card is noticed too');
   const last=id(A);await net.pass(60000);assert(id(A)===last,'and nothing of her own is taken for false');
  },
  async 'a planet is not believed at a sun where its owner is not'(){
   const A=await net.open(file),B=await net.open(file,{kind:'laptop'}),M=await net.open(file,{kind:'tablet'});at(A);at(B,300);at(M,0,3,-6);A('home.name="Solanum"');await net.pass(3000);
   A('showPlanet()');await net.until(15000,()=>peer(B,id(A))?.title,'a proof');
   const [x,y]=JSON.parse(B('JSON.stringify([suns[2].x+2,suns[2].y])')),who=id(A),a=addr(A);let n=5e8;at(B,0,x,y);await net.pass(1500);assert(!peer(B,who));
   for(let i=0;i<20;i++){say(M,place(who,n++,x,y,200),SKY+'/2');say(M,head(9,who,n++,word(M,a,who)),SKY+'/2');await net.pass(900)}
   assert(peer(B,who)&&!peer(B,who).title,'a thief of the number');assert.equal(id(A),who);
   // The owner herself is believed there. So is an edition that does not say at which sun it is.
   at(A,250,x,y);await net.until(40000,()=>peer(B,id(A))?.title,'the owner');
   // And who said goodbye for her at one sun has not hidden her at another.
   const F=await net.open(file);at(F,0,x,y);await net.pass(1500);const now=id(A);at(A);await net.pass(1500);
   say(M,[...place(now,4e9,x,y)].map((v,i)=>i===1?2:v),SKY+'/2');await net.pass(500);at(F,100);await net.pass(6000);assert(peer(F,id(A)),'she is there');
  },
  async 'a flood of words does not stop the game'(){
   const B=await net.open(file);at(B);await net.pass(1000);
   // Straight into the list: how they came there does not matter.
   for(let i=0;i<190;i++)B(`filePlanet(spell(randomBytes(32)),'p${i}',0);0`);
   const hear=B('b=>hear(Uint8Array.from(b))');let n=1;hear(place(7,n++,-6,2));for(let i=0;i<5;i++)hear(head(9,7,n++,require('node:crypto').randomBytes(16)));
   const one=await real(()=>{for(let i=0;i<300;i++)hear(head(9,7,n++,require('node:crypto').randomBytes(16)))});
   const many=await real(()=>{for(let i=0;i<300;i++){const who=1000+i;hear(place(who,1,-6,2));hear(head(9,who,2,require('node:crypto').randomBytes(16)));hear([...place(who,3,-6,2)].map((v,k)=>k===1?2:v))}});
   assert(one<600&&many<900,`300 words took ${Math.round(one)} and ${Math.round(many)} ms`);
   // A friend is still found.
   const a=B('familiarPlanets()[5].a');await net.pass(4000);hear(place(8,1,-6,2));hear(head(9,8,2,word(B,a,8)));assert.equal(B('pilots.get(8).card'),a);
  }
 },
 door:{
  async 'the key for guests goes to those who are there, not to who listens'(){
   const A=await net.open(file),B=await net.open(file,{kind:'laptop'}),M=await net.open(file,{kind:'tablet'});at(A);at(B,300);at(M,0,3,-6);await net.pass(3000);
   A('showPlanet()');const a=addr(A),who=id(B);M(`globalThis.my={};(async()=>{const p=await crypto.subtle.generateKey({name:'ECDH',namedCurve:'P-256'},false,['deriveBits']);my.pair=p;my.open=new Uint8Array(await crypto.subtle.exportKey('raw',p.publicKey))})();0`);listen(M,a);
   for(let i=0;i<9;i++){await net.pass(500);M(`seal('${a}',joined([8],four(${who}),my.open));0`)}
   const opened=()=>M(`(async()=>{for(const h of heard){const b=Uint8Array.from(h);if(b[0]!==9)continue;try{
    const pub=await crypto.subtle.importKey('raw',b.slice(5,70),{name:'ECDH',namedCurve:'P-256'},false,[]),bits=new Uint8Array(await crypto.subtle.deriveBits({name:'ECDH',public:pub},my.pair.privateKey,256));
    const k=await crypto.subtle.importKey('raw',sha3(encodeText('umbra/guest/'),unspell('${a}'),my.open,b.slice(5,70),bits),'AES-GCM',false,['decrypt']);
    return new TextDecoder().decode(await crypto.subtle.decrypt({name:'AES-GCM',iv:b.slice(70,82)},k,b.slice(82)))}catch{}}return ''})()`);
   await net.pass(6000);assert.equal(await opened(),'','a stranger has the key');
   // The one who was there gets it, and nobody can slip them a false one.
   await net.until(20000,()=>B(`planets.get('${a}')?.w`)===A('guestKey()'),'the guest');
   const false_=M(`(async()=>{const h=heard.map(b=>Uint8Array.from(b)).filter(b=>b[0]===8&&!same(b.slice(5),my.open)).at(-1);const theirs=h.slice(5),pub=await crypto.subtle.importKey('raw',theirs,{name:'ECDH',namedCurve:'P-256'},false,[]);
    const bits=new Uint8Array(await crypto.subtle.deriveBits({name:'ECDH',public:pub},my.pair.privateKey,256)),k=await crypto.subtle.importKey('raw',sha3(encodeText('umbra/guest/'),unspell('${a}'),theirs,my.open,bits),'AES-GCM',false,['encrypt']);
    const iv=randomBytes(12);await seal('${a}',joined([9],h.slice(1,5),my.open,iv,new Uint8Array(await crypto.subtle.encrypt({name:'AES-GCM',iv},k,encodeText('0'.repeat(26))))));return 1})()`);await false_;
   await net.pass(2000);assert.equal(B(`planets.get('${a}').w`),A('guestKey()'),'a false key');
   // Who vows under the number of somebody else is noticed by them.
   const vow=M(`sha3(encodeText('umbra/vow/'),unspell('${a}'),my.open).slice(0,16)`),F=await net.open(file);at(F,-300);await net.pass(3000);A('showPlanet()');await net.pass(300);const f=id(F);M('heard=[]');
   say(M,head(11,f,F('serial')+1,vow));for(let i=0;i<8;i++){await net.pass(500);M(`seal('${a}',joined([8],four(${f}),my.open));0`)}
   assert.equal(await opened(),'');assert(id(F)!==f);
  },
  async 'a portrait that lies about its length harms nobody'(){
   const g=await net.open(file),look=(o,k)=>g(`(()=>{const l=lookOf('${'0'.repeat(52)}',5,JSON.parse('${JSON.stringify({n:g('home.n'),at:[0,0],name:'x',size:80,...o})}'));return l&&l.${k}.length})()`);
   const slow=await real(()=>{assert.equal(look({grown:{length:3e7}},'grown'),0);assert.equal(look({moons:{length:3e7}},'moons'),0);
    assert.equal(g(`planetOf({id:'abcdefgh',n:home.n,grown:{length:3e7}}).grown.length`),0)});assert(slow<500,Math.round(slow)+' ms');
   assert.equal(look({grown:[[0,1]],moons:[1,2]},'moons'),2);
  },
  async 'a call that is repeated gets one answer'(){
   const A=await net.open(file),B=await net.open(file,{kind:'laptop'});at(A);at(B,300);await net.pass(3000);A('showPlanet()');await net.until(15000,()=>peer(B,id(A))?.title,'a proof');const a=addr(A);
   const n=()=>net.wire.filter(m=>m.from===A.me.name&&m.body.length>6500&&m.t===A(`lanes.get('${a}').name`)).length/2;await net.pass(9000);const before=n();
   B(`(async()=>{globalThis.ring10=joined([10],(await wingPair()).pk,randomBytes(16))})();0`);await net.pass(500);for(let i=0;i<12;i++){B(`seal('${a}',ring10);0`);await net.pass(1000)}
   assert.equal(n()-before,1);
  }
 },
 room:{
  async 'strangers do not push friends out of the list'(){
   const B=await net.open(file),M=await net.open(file,{kind:'tablet'});at(B);at(M,0,3,-6);await net.pass(2000);
   const friends=[...Array(3)].map((_,i)=>{const a=made(M,'Friend '+i);B(`filePlanet('${a}','Friend ${i}',0);chooseTrust('${a}',5);0`);return a});B("planets.forEach(r=>{r.t-=864e5*30});0");
   // Forty made-up planets around the player, each with a proof that is good.
   const crowd=[...Array(40)].map((_,i)=>made(M,'Crowd '+i));let n=1;crowd.forEach((a,i)=>answers(M,a,5000+i));
   for(let r=0;r<12;r++){crowd.forEach((a,i)=>{say(M,place(5000+i,n++,-6,2,100+i));say(M,head(10,5000+i,n++,M(`unspell('${a}')`)))});await net.pass(3000)}
   const got=B('familiarPlanets().length')-3;assert(got>=5&&got<=13,got+' strangers in half a minute');
   for(let i=0;i<260;i++)B(`filePlanet(spell(randomBytes(32)),'s${i}',0);0`);
   assert.equal(B('planets.size'),200);for(const a of friends)assert(B(`planets.has('${a}')`),'a friend is gone');
  },
  async 'strangers do not fill the storage'(){
   const B=await net.open(file),M=await net.open(file,{kind:'tablet'});await net.pass(1000);const me=addr(B),size=()=>(B.disk.getItem('umbra/p3/rings/promises')||'').length;
   const flood=(a,lines,many)=>{const sheets=M(`(a,lines,many)=>{const f=fakes.get(a),out=[];for(let l=1;l<=lines;l++)for(let k=0;k<many;k++){
     const m=joined(head(1,0),worldMark,unspell(a),unspell('${me}'),...[0,l,k===0?9:k,5,k===1?9:1,k===2?9:1,k===3?9:1,0,0,0,0,0].map(v=>four(v)));out.push([...joined(m,sign(f.d,m))])}return JSON.stringify({pk:[...f.d.pk],out})}`)(a,lines,many);
    return B('(a,s)=>{const o=JSON.parse(s);return !!takeSheets(a,0,Uint8Array.from(o.pk),o.out.map(b=>readSheet(Uint8Array.from(b))))}')(a,sheets)};
   const first=made(M,'One');B(`filePlanet('${first}','One',0);0`);flood(first,6,4);assert(size()<30000,'one stranger took '+size());
   for(let i=0;i<45;i++){const a=made(M,'S'+i);B(`filePlanet('${a}','S',0);0`);flood(a,1,1)}
   assert(B('rowsKept().length')<=30,'rows of strangers: '+B('rowsKept().length'));
   // Somebody you trust still finds room, with each of their devices.
   const friend=made(M,'Friend');B(`filePlanet('${friend}','Friend',0);0`);assert(B(`chooseTrust('${friend}',10)`));assert(flood(friend,6,1));assert.equal(B(`rowOf('${friend}').o.length`),6);
  },
  async 'a talk about promises ends when a side has new keys'(){
   const A=await net.open(file),B=await net.open(file,{kind:'laptop'});at(A);at(B,300);await net.pass(3000);A('showPlanet()');B('showPlanet()');await net.until(20000,()=>peer(B,id(A))?.title&&peer(A,id(B))?.title,'both known');
   B(`openDeal('${addr(A)}')`);await net.until(20000,()=>B('talks.size')&&A('talks.size'),'a talk');B('panel();wished=null');
   B(`filePlanet('${addr(A)}','A',5e8);0`);await net.pass(500);assert.equal(B('talks.size'),0);
  },
  async 'a link does not join a new game to a device of somebody else'(){
   const M=await net.open(file);M('startPair()');await net.until(9000,()=>M('!!pair&&lanes.has(pair.code)'),'a code');
   const B=await net.open(file,{url:M('pageLink(pair.code)')});await net.pass(8000);assert(!B('!!link')&&B("$('joinCode').value")===M('pair.code'),'not without a word');
   B("$('codeForm').onsubmit({preventDefault(){}})");await net.until(15000,()=>B('!!link&&!link.fresh'),'and with one tap');
  }
 }
};
(async()=>{
 let bad=0;
 for(const [name,f] of Object.entries(checks[part]))try{await f();console.log('PASS '+name)}catch(e){bad++;console.log('FAIL '+name+': '+(process.env.LONG?e.stack:e.message.split('\n')[0]))}
 process.exit(bad?1:0)
})();
