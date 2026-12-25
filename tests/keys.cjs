// SPDX-License-Identifier: MPL-2.0
// The keys of a planet: the signatures themselves, and how keys are born, kept and moved.
const net=require('./net.cjs'),assert=require('node:assert/strict'),crypto=require('node:crypto'),fs=require('node:fs');
const file=process.argv[2],KEYS='umbra/p3/rings/keys';
const sha=x=>crypto.createHash('sha256').update(x).digest('hex');
const own=g=>JSON.parse(g('JSON.stringify(ownKeys())')),addr=g=>own(g).address;
// Does the device a sign with a day key that the lists on the device b name?
const proves=(a,b=a)=>{const m='Uint8Array.from([1,2,3])',pk=[...a('dayKey().pk')],sig=[...a(`sign(dayKey(),${m})`)];
 return b(`(pk,sig)=>{const k=ownKeys().k,w=who(fromBase64(k.g),fromBase64(k.u));pk=Uint8Array.from(pk);return w.address===ownKeys().address&&w.ver===k.v&&w.days.some(d=>same(d,keyHash(pk)))&&valid(pk,${m},Uint8Array.from(sig))}`)(pk,sig)};
const open=(g,text)=>{const b=Buffer.from(text);return g('f=>receive(f)')({size:b.length,arrayBuffer:async()=>new Uint8Array(b).buffer})};
const said=g=>g("$('carried').textContent");
const earn=(g,n)=>g(`cargo=0;enterHome();shards+=${n};home.trips=(home.trips||0)+1;saveLocal('shards',String(shards));saveHome()`);
async function pair(host,guest){host('startPair()');await net.until(5000,()=>host('!!pair'),'a code');guest(`join(readCode(${JSON.stringify(host('pageLink(pair.code)'))}))`);
 await net.until(12000,()=>guest('!!link&&(!link.fresh||!!offer)'),'linked');guest("offer&&$('take').onclick()");await net.pass(4000)}

(async()=>{
 // ---------- ML-DSA-65 against the vectors of NIST and signatures made elsewhere ----------
 const v=JSON.parse(fs.readFileSync(__dirname+'/ml-dsa.json')),a=await net.open(file);
 const bytes=a('s=>Uint8Array.from(atob(s),c=>c.charCodeAt(0))'),raw=a('validRaw'),make=a('keyPair');
 for(const n of [0,1,135,136,137,300]){const m=crypto.randomBytes(n);assert.equal(Buffer.from(a('sha3')(bytes(m.toString('base64')))).toString('hex'),crypto.createHash('sha3-256').update(m).digest('hex'),'SHA3 of '+n)}
 for(const [seed,pk] of v.keys)assert.equal(sha(make(bytes(seed)).pk),pk);
 for(const t of v.check)assert.equal(!!raw(bytes(v.pk),bytes(t.m),bytes(t.sig)),t.ok,t.why);
 for(const t of v.sign){const k=make(bytes(t.seed)),s=a('signRaw')(k,bytes(t.m),bytes(t.rnd));assert.equal(sha(s),t.sig);assert(raw(k.pk,bytes(t.m),s))}
 {const k=make(bytes(v.sign[0].seed)),m=bytes('AQID'),s=a('sign')(k,m);assert(a('valid')(k.pk,m,s)&&!raw(k.pk,m,s),'a signature for Umbra is for Umbra');
  for(let i=0;i<60;i++){const bad=s.slice();bad[i*56]^=1<<i%8;assert(!a('valid')(k.pk,m,bad),'one bit at '+i*56)}
  assert(!a('valid')(k.pk,m,s.slice(1))&&!a('valid')(k.pk.slice(1),m,s))}
 console.log('PASS ML-DSA-65: '+v.keys.length+' keys and '+v.check.length+' checks of NIST, '+v.sign.length+' signatures of another implementation');

 // ---------- born with the planet, and never lost to an older edition ----------
 const b=await net.open(file);assert.match(addr(a),/^[0-9a-hjkmnp-tv-z]{52}$/);assert.notEqual(addr(a),addr(b));
 assert(a.disk.getItem(KEYS),'kept from the first second');assert(proves(a));
 const was=addr(a);net.close(a);
 // A 4.4 save has a planet and no keys. What 4.4 saves later does not touch them either.
 const save=JSON.parse(a.disk.getItem('umbra/p3/rings/home'));assert(!('key' in save)&&!JSON.stringify(save).includes(own(a).k.d));
 const old=await net.open(file,{disk:net.disk({'umbra/p3/rings/home':JSON.stringify({...save,name:'Older'}),'umbra/p3/rings/shards':'700'})});
 assert(old('home.name')==='Older'&&old('shards')===700&&addr(old)!==was,'an old save gets keys');
 const twice=await net.open(file,{disk:a.disk});assert.equal(addr(twice),was,'the same after a restart');
 for(const junk of ['x','null','7','[]','{"constructor":1}']){const d=net.disk(Object.fromEntries(a.disk.m));d.setItem(KEYS,junk);const g=await net.open(file,{disk:d});assert(addr(g)!==was&&proves(g));net.close(g)}
 for(const g of [b,old,twice])net.close(g);
 console.log('PASS every planet has keys, old saves get them, and they stay');

 // ---------- in a file ----------
 const phone=await net.open(file),mac=await net.open(file,{kind:'laptop'});phone('home.name="Solanum"');earn(phone,900);
 phone('fileRows([{a:"'+addr(mac)+'",n:"Mac",t:5,v:0,x:0}])');
 const text=phone('pack([...skies])'),o=JSON.parse(text);assert(o.note.includes('holds the planet')&&o.keys.d&&o.keys.s);
 const first=addr(mac);await open(mac,phone('absorb(9,new Uint8Array(512).fill(1));pack([...skies])'));
 assert(addr(mac)===addr(phone)&&proves(mac,phone)&&mac('planets.size')===1,'the file brings the keys');
 // The planet that was here waits with its own keys. An older copy on the shelf has keys too, and no list of friends goes there.
 const other=await net.open(file);earn(other,50);const mine=addr(other);await open(other,text);other('moveIn()');assert.equal(addr(other),addr(phone));
 other('travelTo([...others.keys()][0])');assert.equal(addr(other),mine);assert.equal(other('planets.size'),0,'each planet has friends of its own');
 other('travelTo([...others.keys()][0])');assert(addr(other)===addr(phone)&&other('planets.size')===1);
 earn(other,7);await open(other,text);other('moveIn()');assert(other('shelf().length')===1&&!other('shelf()[0]').includes(addr(mac)));other.disk.setItem(KEYS,'{}');
 other('propose(unpack(shelf()[0]));moveIn()');assert(addr(other)===addr(phone)&&proves(other),'keys come back from the shelf');
 // Files of 4.2 to 4.4 have no keys. A planet that is known here keeps its own, another one gets new ones.
 const forge=change=>{const x=JSON.parse(text);delete x.sum;change(x);return phone('o=>JSON.stringify({...o,sum:sumOf(o)})')(x)};
 const bare=forge(x=>{delete x.keys;delete x.friends});
 const third=await net.open(file);await open(third,bare);assert(third('home.name')==='Solanum'&&addr(third)!==addr(phone)&&proves(third));
 const back=await net.open(file);await open(back,text);await open(back,bare);back('moveIn()');assert.equal(addr(back),addr(phone),'a detour over 4.4 costs nothing');
 // Keys that do not fit together are not taken.
 const x1=own(third).k,x2=o.keys;
 for(const [name,k] of Object.entries({mixed:{...x2,d:x1.d},spare:{...x2,s:x1.s},list:{...x2,g:x2.g.slice(4)},claimed:{...x2,d:x1.d,v:4e9},number:7,change:{...x2,u:x2.g}})){
  const g=await net.open(file);await open(g,forge(x=>{x.keys=k}));assert(g('home.name')==='Solanum'&&proves(g),name);
  if(name==='spare')assert(addr(g)===addr(phone)&&own(g).k.s==='','a wrong spare key is dropped');else assert.notEqual(addr(g),addr(phone),name);net.close(g)}
 for(const g of [mac,other,third,back])net.close(g);
 console.log('PASS keys in a file, on the shelf, from older files and from broken ones');

 // ---------- on linked devices ----------
 net.wire.length=0;
 const laptop=await net.open(file,{kind:'laptop'});await pair(phone,laptop);
 assert(addr(laptop)===addr(phone)&&proves(laptop,phone),'a linked device can speak for the planet');
 assert.equal(laptop('planets.size'),1,'and knows the same planets');
 assert(new Set(net.wire.filter(m=>m.t.startsWith('umbra/s1/')).map(m=>m.body.length)).size<=2,'two sizes only');
 assert(!Buffer.concat(net.wire.map(m=>m.body)).toString('latin1').includes(own(phone).k.d));
 // Two devices linked under 4.4 update one after the other, so each made keys for the same planet.
 const both=async(shownBy)=>{const p=await net.open(file),l=await net.open(file,{kind:'laptop'});earn(p,10);await pair(p,l);
  for(const g of [p,l]){net.close(g);g.disk.setItem(KEYS,'{}')}
  const P=await net.open(file,{disk:p.disk}),k1=addr(P);if(shownBy===1)P('markShown()');net.close(P);const L=await net.open(file,{disk:l.disk,kind:'laptop'}),k2=addr(L);if(shownBy===2)L('markShown()');
  assert.notEqual(k1,k2);const P2=await net.open(file,{disk:p.disk});await net.until(20000,()=>addr(P2)===addr(L),'one set of keys');await net.pass(3000);
  assert(addr(P2)===addr(L)&&proves(P2,L));if(shownBy)assert.equal(addr(L),shownBy===1?k1:k2,'the ones that were shown stay');else assert([k1,k2].includes(addr(L)));
  net.close(P2);net.close(L)};
 for(const by of [0,1,2])await both(by);
 console.log('PASS linked devices share the keys and settle on one set');

 // ---------- a lost device ----------
 const lost=await net.open(file,{kind:'tablet'});await pair(phone,lost);assert.equal(addr(lost),addr(phone));
 const oldFile=phone('pack([...skies])'),dayWas=own(phone).k.d,at=addr(phone);
 phone("panel('carry');$('newKeys').onclick()");await net.pass(500);assert.equal(own(phone).k.v,0,'not by one tap');phone("$('newKeys').onclick()");await net.until(5000,()=>own(phone).k.v>0,'new keys');await net.pass(2000);
 assert(!phone('link')&&addr(phone)===at&&own(phone).k.d!==dayWas&&said(phone).includes('new keys'),'same planet, new keys, no link');
 assert(!proves(lost,phone)&&proves(phone));assert.equal(own(lost).k.d,dayWas,'the lost device hears nothing');
 laptop('leave()');await net.pass(500);await pair(phone,laptop);await net.until(20000,()=>own(laptop).k.u===own(phone).k.u,'the proof of the change');
 assert(proves(laptop,phone)&&!laptop('unproven()')&&own(laptop).k.u.length>7000);
 // An old copy does not bring the old keys back here, and a new device takes the new ones from a new copy.
 await open(phone,oldFile);phone('offer&&moveIn()');assert(own(phone).k.d!==dayWas&&own(phone).k.v>0,'an old file changes nothing about the keys');
 const fresh=await net.open(file);await open(fresh,phone('pack([...skies])'));assert(own(fresh).k.v===own(phone).k.v&&own(fresh).k.u===own(phone).k.u);
 console.log('PASS new keys for a lost device, their way to the other ones, old copies');

 // ---------- the spare key taken out ----------
 phone("panel('carry')");const spareText=phone('packSpare(home.name,ownKeys().k)');assert(!spareText.includes(own(phone).k.d));
 phone("$('spareOut').onclick()");assert(own(phone).k.s!=='','first the file');phone("$('spareOut').onclick()");assert(own(phone).k.s===''&&phone("$('newKeys').disabled&&!$('spareGone').hidden"));
 await net.until(9000,()=>own(laptop).k.s==='','gone from the linked device too');
 await open(phone,oldFile);phone('offer&&moveIn()');assert.equal(own(phone).k.s,'','an old copy does not bring it back');
 const v1=own(phone).k.v;phone('changeKeys()');await net.pass(500);assert.equal(own(phone).k.v,v1,'nothing without the spare key');
 const alien=await net.open(file);await open(phone,alien('packSpare(home.name,ownKeys().k)'));assert(said(phone).includes('another planet'));
 phone("panel();panel('carry')");await open(phone,spareText);assert(!phone("$('newKeys').disabled"));phone("$('newKeys').onclick();$('newKeys').onclick()");await net.until(5000,()=>own(phone).k.v>v1,'new keys from the file');
 assert(addr(phone)===at&&own(phone).k.s===''&&proves(phone));
 await open(phone,spareText.replace('Solanum','Solanin'));assert(said(phone).includes('damaged'));
 console.log('PASS the spare key in a file of its own');process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
