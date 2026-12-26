// SPDX-License-Identifier: MPL-2.0
// The game and a running vault: node node/vault.cjs ws://127.0.0.1:8766/umbra .dev/tests.html
// Then what a careless or hostile client may send.
const assert=require('node:assert/strict'),{createHash,randomBytes}=require('node:crypto'),tcp=require('node:net');
const net=require('../tests/net.cjs'),[,,url,file,step]=process.argv;net.real=url;
const hash=b=>createHash('sha256').update(b).digest().subarray(0,16);
const field=b=>{b=Buffer.from(b);return Buffer.concat([Buffer.from([b.length>>8,b.length&255]),b])};
const packet=(head,...parts)=>{const b=Buffer.concat(parts.map(p=>Buffer.from(p)));let n=b.length;const h=[head];do{h.push(n&127|(n>127?128:0));n>>=7}while(n);return Buffer.concat([Buffer.from(h),b])};
const box=c=>'umbra/b1/rings/'+c.repeat(32),copy=(n=100,v=7)=>Buffer.concat([Buffer.from([8,1]),Buffer.alloc(n-2,v)]);
const hello=packet(16,field('MQTT'),[4,2,0,30],field('umtest'));
const open=async(greet=true)=>{const ws=new WebSocket(url,'mqtt');ws.binaryType='arraybuffer';const got=[],wait=[];ws.onmessage=e=>{const b=Buffer.from(e.data);wait.length?wait.shift()(b):got.push(b)};
 await new Promise((ok,no)=>{ws.onopen=ok;ws.onerror=()=>no(Error('No connection'))});const me={ws,say:b=>ws.send(b),next:(ms=2000)=>got.length?Promise.resolve(got.shift()):new Promise((ok,no)=>{const t=setTimeout(()=>{wait.splice(wait.indexOf(f),1);ok(null)},ms),f=b=>{clearTimeout(t);ok(b)};wait.push(f)}),
  gone:()=>new Promise(ok=>{if(ws.readyState>1)ok(true);ws.onclose=()=>ok(true);setTimeout(()=>ok(false),3000)}),
  sub:async(...names)=>{me.say(packet(130,[0,1],...names.flatMap(n=>[field(n),[0]])));assert.deepEqual([...await me.next()],[144,2+names.length,0,1,...names.map(()=>0)]);const r=[];for(const n of names){const m=await me.next(),at=m.indexOf(n)+n.length;assert.equal(m[0],49);r.push(m.subarray(at))}return r},
  put:(n,token,data,next=token)=>me.say(packet(49,field(n),token,hash(next),data)),
  heard:async n=>{const m=await me.next(700);if(!m)return null;assert.equal(m[0],48);return m.subarray(m.indexOf(n)+n.length)}};
 if(greet){me.say(hello);assert.deepEqual([...await me.next()],[32,2,0,0])}return me};

(async()=>{
 const token=randomBytes(16),A=box('a');
 if(step==='again'){                     // after a restart
  const c=await open();assert((await c.sub(A))[0].equals(copy(12288,9)),'still there after a restart');process.exit()
 }
 // The game itself: a visit while the owner is away, and a laptop that catches up with a phone.
 const O=await net.open(file,{node:url}),F=await net.open(file,{node:url,kind:'laptop'});for(const[g,x]of[[O,0],[F,200]])g(`sector(tile(-6,2));resetFlight(${x},0);port=0;moved=true`);O('home.name="Solanum";saveHome()');await net.pass(3000);
 O('showPlanet()');const seen=g=>g(`looks.get('${O('ownKeys().address')}')?.name`);await net.until(20000,()=>seen(F)==='Solanum','shown');net.close(F);
 O("enterHome();home.name='Later';saveHome()");await net.pass(5000);await net.until(20000,()=>!O('boxes.size'),'kept');net.close(O);
 const F2=await net.open(file,{node:url,disk:F.disk});F2(`lookAt('${O('ownKeys().address')}',60)`);await net.until(20000,()=>seen(F2)==='Later','a visit while the owner is away');net.close(F2);
 console.log('PASS the game visits a planet whose owner is away, over a real node');
 const P=await net.open(file,{node:url}),L=await net.open(file,{node:url,kind:'laptop'});P('startPair()');await net.until(5000,()=>P('!!pair'),'a code');L(`join('${P('pair.code')}')`);await net.until(12000,()=>L('!!link&&(!link.fresh||!!offer)'),'linked');L("offer&&$('take').onclick()");await net.pass(3000);net.close(L);P('takeTurn()');
 P("enterHome();shards+=777;home.trips=1;saveLocal('shards',String(shards));holdStars(9,new Uint8Array(512).fill(85));remember(9);saveHome()");await net.pass(90000);net.close(P);net.clock+=3.6e6;
 const L2=await net.open(file,{node:url,disk:L.disk,kind:'laptop'});await net.until(20000,()=>L2('shards')===777&&L2('archive.has(9)&&!!oldStars.get(9)?.every(b=>b===85)'),'caught up');net.close(L2);
 console.log('PASS a laptop catches up with a phone that is gone, over a real node');
 const page=await(await fetch(url.replace(/^ws/,'http'))).text();assert.match(page,/^An Umbra vault\. \d+ sealed copies/);

 // Words by hand. An empty box answers too, a kept copy is an echo and an answer to the next one.
 const a=await open(),b=await open();assert.equal((await a.sub(A))[0].length,0);await b.sub(A,box('b'));
 a.put(A,token,copy());assert((await a.heard(A)).equals(copy())&&(await b.heard(A)).equals(copy()));
 const guess=randomBytes(16);b.put(A,guess,copy(100,1));assert.equal(await b.heard(A),null,'a wrong token changes nothing');
 const c=await open();assert((await c.sub(A))[0].equals(copy()));
 // The token may change, and then the old one is worth nothing.
 const next=randomBytes(16);a.put(A,token,copy(12288,9),next);assert.equal((await a.heard(A)).length,12288);for(const x of [b,c])await x.next();a.put(A,token,copy());assert.equal(await a.heard(A),null);
 a.put(box('d'),token,copy());await a.next(300);a.put(box('d'),token,Buffer.alloc(0));const d=await open();assert.equal((await d.sub(box('d')))[0].length,0,'emptied');
 // A box that is closed is silent. A ping gets its answer.
 b.say(packet(162,[0,2],field(A)));assert.deepEqual([...await b.next()],[176,2,0,2]);a.put(A,next,copy(12288,9));assert.equal((await a.heard(A)).length,12288);assert.equal(await b.next(300),null);b.say(Buffer.from([192,0]));assert.deepEqual([...await b.next()],[208,0]);
 // Everything else ends the line, and only that line.
 const bad={topic:packet(130,[0,1],field('umbra/p4/rings/sky'),[0]),all:packet(130,[0,1],field('#'),[0]),name:packet(130,[0,1],field(box('g')),[0]),quality:packet(130,[0,1],field(A),[1]),none:packet(130,[0,1]),cut:packet(130,[0,1],[0,99,1]),
  spread:packet(48,field(A),token,hash(token),copy()),plain:packet(49,field(A),token,hash(token),Buffer.alloc(100)),short:packet(49,field(A),token),big:packet(49,field(A),token,hash(token),copy(12289)),huge:Buffer.alloc(70000),length:Buffer.from([49,200,1,0]),empty:Buffer.alloc(0),twice:hello,
  many:packet(130,[0,1],...Array.from({length:65},(_,i)=>[field('umbra/b1/rings/'+String(i).padStart(32,'0')),Buffer.from([0])]).flat())};
 for(const[name,data]of Object.entries(bad)){const x=await open();x.say(data);assert(await x.gone(),name)}
 for(const first of [Buffer.from([192,0]),packet(16,field('MQTT'),[5,2,0,30],field('x'))]){const x=await open(false);x.say(first);assert(await x.gone())}
 const text=await open();text.ws.send('hello');assert(await text.gone());
 const fast=await open();for(let i=0;i<700;i++)fast.say(Buffer.from([192,0]));assert(await fast.gone(),'too fast');
 // Frames as no browser sends them: without a mask, in pieces, with a ping between, and half a greeting.
 const raw=(send,ms=1500)=>new Promise(ok=>{const u=new URL(url),s=tcp.connect(u.port,u.hostname,()=>s.write('GET /umbra HTTP/1.1\r\nHost: x\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: mqtt\r\nSec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n\r\n'));
  let all=Buffer.alloc(0),sent=false;s.on('data',x=>{all=Buffer.concat([all,x]);if(!sent&&all.includes('\r\n\r\n')){sent=true;assert(all.includes('s3pPLMBiTxaQ9kYGzzhZRbK+xOo='));all=Buffer.alloc(0);send.forEach(f=>s.write(f))}});s.on('error',()=>{});s.on('close',()=>ok({all,closed:true}));setTimeout(()=>{ok({all,closed:false});s.destroy()},ms)});
 const frame=(first,data,mask=true)=>{const m=randomBytes(4);return Buffer.concat([Buffer.from([first,(mask?128:0)|data.length]),mask?m:Buffer.alloc(0),mask?Buffer.from(data.map((v,i)=>v^m[i&3])):data])};
 if(url.startsWith('ws:')){let r=await raw([frame(2,hello.subarray(0,5)),frame(137,Buffer.from('hi')),frame(128,hello.subarray(5))]);assert.deepEqual([...r.all],[138,2,104,105,130,4,32,2,0,0]);
 for(const f of [[frame(130,hello,false)],[frame(2,hello.subarray(0,5)),frame(130,hello)],[frame(194,hello)],[Buffer.from([130,255,255,255,255,255,255,255,255,255])]])assert((await raw(f)).closed)}
 assert((await a.sub(A))[0].equals(copy(12288,9)),'the others noticed nothing');
 console.log('PASS locks, empty boxes, limits, and clients that misbehave');process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
