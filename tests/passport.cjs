// SPDX-License-Identifier: MPL-2.0
// Pilots who prove which planet they are from, and strangers who only say so.
const net=require('./net.cjs'),assert=require('node:assert/strict');
const [,,file,older]=process.argv,load=require('./compat.cjs');
const SKY='umbra/p4/rings/sky';
const addr=g=>g('ownKeys().address'),id=g=>g('pilotID');
const peer=(g,n)=>g(`(()=>{const p=pilots.get(${n});return p&&{call:called(p),card:p.card||null,title:p.title||null,first:!!p.first,twin:!!p.twin}})()`);
const near=(g,x)=>g(`sector(tile(-6,2));resetFlight(${x},0);port=0;moved=true`);
const kinds=(from,since=0)=>{const s={};for(const m of net.wire.slice(since))if(m.from===from.me.name&&m.t===SKY)s[m.body[0]]=(s[m.body[0]]||0)+1;return s};
const raw=(g,b)=>g('hear(Uint8Array.from('+JSON.stringify([...b])+'))');
const place=(who,n,x=-25200)=>{const d=Buffer.alloc(28);d[0]=6;d.writeUInt32BE(who,2);d.writeUInt32BE(n,6);d.writeInt32BE(x*10,10);d.writeInt32BE(84000,14);return d};
const packet=(kind,who,n,body)=>{const d=Buffer.alloc(10);d[0]=kind;d.writeUInt32BE(who,2);d.writeUInt32BE(n,6);return Buffer.concat([d,Buffer.from(body)])};
const door=(g,a)=>g(`lanes.get('${a}')?.name`);

(async()=>{
 const A=await net.open(file),B=await net.open(file,{kind:'laptop'}),C=await net.open(file,{kind:'tablet'});
 A('home.name="Solanum"');B('home.name="Borshch"');C('home.name="Solanum"');near(A,0);near(B,300);near(C,-300);await net.pass(4000);
 assert(peer(B,id(A))&&peer(A,id(B)));
 // Until a planet is shown, nothing new goes out: the same two kinds of packets as in 4.4.
 await net.pass(20000);for(const g of [A,B,C])assert.deepEqual(Object.keys(kinds(g)),['6']);
 assert(net.wire.every(m=>m.t===SKY)&&!peer(B,id(A)).card);
 console.log('PASS nothing about a planet is sent before it is shown');

 // A shows the planet. B and C are close enough, and their games check the proof.
 A("$('showPlanet').onclick()");await net.until(9000,()=>peer(B,id(A)).title&&peer(C,id(A)).title,'a proof');
 assert.deepEqual([peer(B,id(A)).title,peer(B,id(A)).first,peer(B,id(A)).call],['Solanum',true,'⌂ Solanum · new']);
 assert(!peer(A,id(B)).title&&!peer(B,id(C)).title,'showing is one way');
 assert.equal(B('planets.size'),1);assert.equal(A('planets.size'),0);
 // Far away nobody hears a card.
 const F=await net.open(file);F('sector(tile(3,-6));resetFlight(0,0);port=0;moved=true');await net.pass(3000);
 A('showPlanet()');await net.pass(6000);assert(peer(F,id(A))&&!peer(F,id(A)).card);
 // The word is random bytes to those who do not know the address.
 const words=()=>net.wire.filter(m=>m.t===SKY&&m.body[0]===9&&m.from===A.me.name).map(m=>m.body.subarray(10).toString('hex'));
 const w1=new Set(words());assert.equal(w1.size,1);
 // A new launch, a new callsign. B knows the planet again, F does not.
 const before=id(A);net.close(A);await net.pass(1000);const mark=net.wire.length;
 const A2=await net.open(file,{disk:A.disk});near(A2,0);await net.until(15000,()=>peer(B,id(A2))?.title,'an old friend');
 assert(id(A2)!==before&&peer(B,id(A2)).call==='⌂ Solanum'&&!peer(F,id(A2)).card,'known to a friend only');
 assert.deepEqual(Object.keys(kinds(A2,mark)),['6','9'],'no card without a wish');
 assert(net.wire.slice(mark).filter(m=>m.t===SKY&&m.body[0]===9).every(m=>!w1.has(m.body.subarray(10).toString('hex'))),'another word at every launch');
 const all=Buffer.concat(net.wire.slice(mark).map(m=>m.body)).toString('latin1');for(const s of ['Solanum','Borshch',addr(A2)])assert(!all.includes(s),s);
 assert.equal(B('ownKeys().k.t'),0);
 console.log('PASS a friend recognises the planet under a new callsign, others see random bytes');

 // Somebody else calls a planet Solanum. It gets a name of its own here.
 C('showPlanet()');await net.until(9000,()=>peer(B,id(C)).title,'the other Solanum');
 assert.equal(peer(B,id(C)).title,'Solanum '+addr(C).slice(0,4));assert(peer(B,id(C)).first);
 // C knows the address of A and says its word under another number. That is not enough.
 const liar=909090;let n=1;
 raw(B,place(liar,n++));raw(B,packet(9,liar,n++,C(`sha3(encodeText('umbra/word/'),unspell('${addr(A2)}'),four(${liar}))`).slice(0,16)));
 assert.equal(peer(B,liar).card,addr(A2),'B asks for a proof');
 // Every answer that was given at that door, once more.
 const lane=door(B,addr(A2));assert(lane&&lane.startsWith('umbra/k1/rings/'));
 const heard=net.wire.filter(m=>m.t===lane&&m.body.length>5000);assert(heard.length);
 for(let i=0;i<8;i++){raw(B,place(liar,n++));for(const m of heard)B(`b=>wires.get('${lane}')?.(Uint8Array.from(b))`)([...m.body]);await net.pass(1000)}
 assert(!peer(B,liar).title&&peer(B,id(A2)).title,'a word without keys proves nothing');
 // Answers that C makes up: signed by the wrong key, or a true one for another number.
 const forge=change=>C(`async()=>{const a='${addr(A2)}';await openDoor(a,()=>{});const s=${change};await seal(a,s)}`)();
 const own=`(()=>{const k=ownKeys().k,s=joined(head(3,1),sha3(encodeText('umbra/world/rings')).slice(0,8),unspell('${addr(A2)}'),four(0),four(${liar}),four(0),doors.get('${addr(A2)}').knock||new Uint8Array(16),[1],[65]);return joined([4,0,s.length],s,sign(dayKey(),s),dayKey().pk,fromBase64(k.g))})()`;
 C(`doors.set('${addr(A2)}',{knock:null})`);for(let i=0;i<3;i++){C(`x=>{doors.get('${addr(A2)}').knock=Uint8Array.from(x)}`)([...(B(`doors.get('${addr(A2)}').knock`)||Buffer.alloc(16))]);await forge(own);raw(B,place(liar,n++));await net.pass(1200)}
 assert(!peer(B,liar)?.title,'keys of another planet prove nothing');
 console.log('PASS the same name, a stolen word, old answers and forged ones');

 // Somebody speaks under the number of A: A takes another one, and the proof moves along.
 const thief=id(A2);raw(A2,place(thief,4e9));raw(B,place(thief,4e9));assert(id(A2)!==thief&&A2('leftId')===thief);
 await net.until(20000,()=>peer(B,id(A2))?.title,'the new number');assert(!peer(B,thief)?.title,'the old number is no longer Solanum');
 console.log('PASS a copied callsign loses the planet, its owner keeps it');

 // New keys. B hears of them at once, and the old ones stop to count.
 const thiefDisk=net.disk(Object.fromEntries(A2.disk.m));
 A2("panel('carry');$('newKeys').onclick();$('newKeys').onclick()");await net.until(5000,()=>A2('ownKeys().k.v>0'),'new keys');A2('panel()');near(A2,0);
 await net.until(20000,()=>B(`planets.get('${addr(A2)}').v`)===A2('ownKeys().k.v')&&peer(B,id(A2))?.title,'B knows of the new keys');
 net.close(A2);await net.pass(1000);
 const lost=await net.open(file,{disk:thiefDisk});near(lost,0);await net.pass(20000);
 assert(peer(B,id(lost)).card===addr(lost)&&!peer(B,id(lost)).title,'old keys are not believed');assert.equal(addr(lost),addr(A2));
 // Someone who never heard of the change still believes the lost device. Only a node could tell them.
 lost('showPlanet()');F('sector(tile(-6,2));resetFlight(100,100);port=0');await net.until(12000,()=>peer(F,id(lost))?.title,'F believes');
 const A3=await net.open(file,{disk:A2.disk});near(A3,0);await net.until(20000,()=>peer(F,id(A3))?.title,'F meets the owner');
 await net.pass(70000);assert(!peer(F,id(lost))?.title&&peer(F,id(A3)).title,'and then the lost device is out');
 // The owner sees that a copy of the planet flies.
 assert(!peer(A3,id(lost)).title);net.close(lost);
 const twin=await net.open(file,{disk:net.disk(Object.fromEntries(A3.disk.m))});near(twin,50);await net.until(20000,()=>peer(A3,id(twin))?.twin,'a twin');net.close(twin);
 console.log('PASS new keys push out a lost device, and a copy does not stay hidden');

 // A card as a link, forgetting, and what is left without the others.
 const G=await net.open(file);assert.equal(G(`readCard('https://x.example/#'+cardOf('${addr(A3)}'))`),addr(A3));
 for(const bad of ['',addr(A3),'0'.repeat(54)])assert.equal(G(`readCard(${JSON.stringify(bad)})`),'');assert.equal(G(`readCode(cardOf('${addr(A3)}'))`),'');
 G(`openCard('${addr(A3)}')`);near(G,20);await net.until(20000,()=>peer(G,id(A3))?.title,'known by a card');assert(peer(G,id(A3)).first&&G('planets.size')===1);
 const H=await net.open(file,{disk:G.disk,url:'https://pilot.example/umbra/#'+G(`cardOf('${addr(B)}')`)});assert.equal(H('planets.size'),2);
 net.close(G);H(`forgetPlanet('${addr(A3)}')`);net.close(H);const G2=await net.open(file,{disk:G.disk});near(G2,20);await net.pass(15000);assert(!peer(G2,id(A3)).title&&G2('familiarPlanets().length')===1);net.close(G2);
 // Nobody near: the doors of others are closed again. Offline: silence.
 for(const g of [C,F,A3])net.close(g);await net.pass(200000);assert.equal(B('doors.size'),0);
 const quiet=await net.open(file,{disk:A3.disk});near(quiet,0);await net.pass(3000);assert(quiet('doors.size')>=1);quiet('setOnline(false)');await net.pass(500);const w=net.wire.length;await net.pass(20000);
 assert(!net.wire.slice(w).some(m=>m.from===quiet.me.name)&&quiet('doors.size')===0);quiet('setOnline(true)');await net.until(9000,()=>peer(B,id(quiet))?.title,'back online');
 console.log('PASS cards as links, forgetting, closed doors and the off switch');

 // Two planets of one person: another planet flies under another number.
 const first=id(quiet),spare=await net.open(file);quiet('f=>propose(unpack(f))')(spare('home.name="Second";shards=5;saveHome();pack([...skies])'));quiet('offer&&moveIn()');near(quiet,0);
 assert(quiet('home.name')==='Second'&&id(quiet)!==first&&quiet('leftId')===0&&addr(quiet)===addr(spare));net.close(spare);await net.pass(15000);
 assert(!peer(B,first)&&!peer(B,id(quiet)),'one leaves, and nobody comes yet');await net.pass(55000);assert(peer(B,id(quiet))&&!peer(B,id(quiet)).card,'nothing joins the two');
 console.log('PASS two planets of one person stay apart');

 // 4.1 in the same sky: it sees pilots as before and passes over the rest.
 const o=load(older),frames=net.wire.filter(m=>m.t===SKY);o('settle()');
 const last={};for(const m of frames)last[m.body.readUInt32BE(2)]=m;
 for(const m of frames)o('hear(Uint8Array.from('+JSON.stringify([...m.body])+'))');
 const extra=frames.filter(m=>m.body[0]>7);assert(extra.some(m=>m.body[0]===9)&&extra.some(m=>m.body[0]===10));
 const state=()=>o('JSON.stringify([...pilots.values()].map(p=>[p.id,p.n,p.tX,p.line||0]))');const s=state();for(const m of extra)o('hear(Uint8Array.from('+JSON.stringify([...m.body])+'))');assert(s.length>10&&state()===s);
 assert(!net.wire.some(m=>m.t===SKY&&m.body.length>330));
 console.log('PASS 4.1 passes over the new packets');process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
