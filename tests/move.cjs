// SPDX-License-Identifier: MPL-2.0
// A planet moves between devices as a file. Nothing that is here may vanish.
const load=require('./compat.cjs'),assert=require('node:assert/strict');
const [,,file,fork]=process.argv;
const shelf=()=>{const m=new Map;return{m,get length(){return m.size},key:i=>[...m.keys()][i],getItem:k=>m.get(k)??null,setItem:(k,v)=>m.set(k,String(v))}};
function device(localStorage=shelf(),path=file){
 const heard={},g=load(path,null,'https://pilot.example/',{localStorage,addEventListener:(e,f)=>(heard[e]||=[]).push(f)});
 g('W=800;H=600;centX=400;centY=339;scale=viewScale=1;settle()');g.heard=heard;g.disk=localStorage;return g
}
const text=g=>g('packAll()');
const open=async(g,data)=>{const b=Buffer.from(data);g.file={size:b.length,arrayBuffer:async()=>new Uint8Array(b).buffer};
 await g('f=>receive(f)')(g.file);return g("$('carried').textContent")};
const own=g=>JSON.parse(g('JSON.stringify({home,shards,cargo,rare,stage,relics:[...archive].sort(),x:me.x,y:me.y})'));
const grown='[{k:34,l:3},null,{k:0,l:1}]';
const rich=(g,light=1240)=>g(`home.name='Нова ✦';shards=${light};home.spent=340;home.shown=${light}+340;home.arm=2;home.trips=9;home.used=4;home.met=1;home.flew=2;home.grown=${grown};remember(5);remember(40);saveLocal('relics',JSON.stringify([...archive]));sector(tile(-5,2));resetFlight(300,-200);port=0;moved=true;cargo=37;rare=9;saveHome()`);

(async()=>{
 // From a phone to an empty Mac: at once, whole, and still there after a restart.
 const phone=device(),mac=device();rich(phone);
 const sent=text(phone),before=own(phone);
 assert.equal(await open(mac,sent),'');
 assert.equal(mac('JSON.stringify([visible,!offer,flash])'),JSON.stringify(['',true,'Нова ✦ is here']));
 const same=(a,b)=>{for(const o of [a,b])delete o.home.at;assert.deepEqual(a,b)};
 same(own(mac),before);same(own(device(mac.disk)),own(phone));
 assert.equal(mac('shelf().length'),0,'an untouched planet needs no shelf');
 // And back, after a flight on the Mac.
 mac('cargo=rare=0;shards+=500;enterHome();saveHome();saveLocal("shards",String(shards))');
 await open(phone,text(mac));
 assert(phone('offer&&shards===1240&&cargo===37'),'nothing moves before a yes');
 assert(phone("$('older').hidden"));
 phone('moveIn()');
 assert(phone('shards===1740&&cargo===0&&port===home.n&&shelf().length===1'));
 console.log('PASS phone to Mac and back: light, armour, planet, relics, place and load');

 // A device that already has a planet keeps it among its planets, and goes back to it whole.
 const other=device();rich(other,90);other('home.name="Mine";home.arm=1;saveHome()');const mine=own(other);
 await open(other,sent);
 assert(other("$('mine').textContent.startsWith('Mine\\n')&&$('theirs').textContent.startsWith('Нова')&&$('older').hidden&&!$('swap').hidden"));
 other("$('keep').onclick()");same(own(other),JSON.parse(JSON.stringify(mine)));
 other("panel('carry')");assert(other('!offer&&!shelf().length'));
 await open(other,sent);other('moveIn()');assert(other('home.arm===2&&shards===1240'));
 const later=device(other.disk);
 assert(later('home.name')==='Нова ✦'&&later('shelf().length===0&&others.size===1'));
 later('cargo=0;travelTo([...others.keys()][0])');same(own(later),mine);
 assert(later('[...others.values()][0].p.arm===2&&others.size===1'),'the way back leads both ways');
 // The same planet from an older file: one of two copies goes to the shelf, after a warning.
 const poorer=text(later);later('cargo=0;shards+=60;saveHome();saveShards()');await open(later,poorer);assert(later("offer&&!$('older').hidden"),'a poorer copy comes with a warning');
 later('moveIn()');assert(later('shards===90&&others.size===1&&shelf().length===1'));
 later('propose(unpack(shelf()[0]))');later('moveIn()');assert(later('shards===150&&others.size===1&&shelf().length===1'),'and both ways again');
 // Two wrong files in a row, and the first planet is still there.
 for(const k of [1,2]){const x=device();x(`shards=${k};saveHome()`);await open(later,text(x));later('moveIn()')}
 assert(later('others.size===3&&[...others.values()].some(r=>r.p.name==="Mine")'));
 // Without room for the present planet nothing changes.
 const full=shelf(),tight=device(full);rich(tight);full.setItem=()=>{throw Error('quota')};
 const kept=own(tight);await open(tight,text(mac));tight('moveIn()');
 same(own(tight),kept);assert(tight("$('carried').textContent.includes('nothing has changed')&&!offer"));
 // A second window with the old planet must not save it over the new one.
 const disk=shelf(),a=device(disk);rich(a);const b=device(disk);
 await open(a,text(mac));a('moveIn()');const saved=disk.getItem('umbra/p3/rings/home');
 b('wakeLink()');for(const f of b.heard.storage)f({key:'umbra/p3/rings/open',newValue:'another'});
 b('saveHome()');assert(b('gone&&resting()')&&disk.getItem('umbra/p3/rings/home')===saved);
 console.log('PASS conflict, warning, way back, no room and a second window');

 // Damaged, foreign, newer and hostile files.
 const safe=device();rich(safe);const was=own(safe),o=JSON.parse(sent),flip=Buffer.from(sent);flip[flip.length>>1]^=1;
 const forge=change=>{const x=JSON.parse(sent);delete x.sum;change(x);return safe('o=>JSON.stringify({...o,sum:sumOf(o)})')(x)};
 for(const [name,data] of Object.entries({empty:'',cut:sent.slice(0,-9),half:sent.slice(0,sent.length/2),flipped:flip,binary:Buffer.from([255,254,0,1]),
  json:'{}',nothing:'null',list:'[]',save:JSON.stringify(o.planets[0]),richer:sent.replace('"shards":1240','"shards":9240'),
  world:forge(x=>x.world='pelagos'),none:forge(x=>x.planets=[]),two:forge(x=>x.planets.push(x.planets[0])),nowhere:forge(x=>x.planets[0].n=9999),
  sun:forge(x=>x.planets[0].n=2.5),relics:forge(x=>x.relics=7)})){
  assert(!name||(await open(safe,data)).includes('Nothing has changed'),name);same(own(safe),JSON.parse(JSON.stringify(was)));assert(safe('!offer'))
 }
 const big={size:7e6,arrayBuffer(){throw Error('read')}};await safe('f=>receive(f)')(big);assert(safe("$('carried').textContent").includes('Nothing'));
 assert((await open(safe,JSON.stringify({umbra:3,planets:[{key:'…'}]}))).includes('newer Umbra'));
 const odd=device();
 await open(odd,forge(x=>{x.planets[0]={n:o.planets[0].n,name:'\u202e<b>'+'x'.repeat(99),shards:'1e99',spent:-5,shown:null,arm:77,used:{},grown:[{k:'constructor',l:99},{k:99},5],at:[1e999,9999,'x']};x.relics=[-1,'a',1e9,7,null]}));
 assert(odd("shards===1e9&&home.spent===0&&home.arm===4&&home.used===60&&home.name.length<=16&&!/[\\p{C}]/u.test(home.name)&&archive.size===1&&port===home.n"));
 assert(odd('home.grown[0].k===0&&home.grown[0].l===5&&!home.grown[1]&&!home.at&&[...Array(90)].every(()=>(flight(1/90),Number.isFinite(me.x+shards+home.shown)))'));
 console.log('PASS damaged, foreign, newer and hostile files');

 // Sky files that 4.1 and earlier editions exported hold nothing for this game, and it says so.
 const sky=n=>{const head=Buffer.from('umbra/m1/'+n+'/\n'),part=Buffer.alloc(514,3),end=Buffer.alloc(4);part.writeUInt16BE(77);
  let h=2166136261;for(const x of Buffer.concat([head,part]))h=Math.imul(h^x,16777619);end.writeUInt32BE(h>>>0);return Buffer.concat([head,part,end])};
 assert((await open(safe,sky('rings'))).includes('only stars'));assert(safe('!offer&&!oldStars.size'));same(own(safe),JSON.parse(JSON.stringify(was)));
 // A planet file from 4.17 or earlier has the stars its familiar woke. The planet comes, they do not.
 const lit=device();assert.equal(await open(lit,forge(x=>x.stars=[[5,Buffer.alloc(512,1).toString('base64')],[40,Buffer.alloc(512,170).toString('base64')]])),'');
 assert(lit('home.name==="Нова ✦"&&shards===1240&&archive.size===2&&!oldStars.size'));assert.deepEqual(JSON.parse(text(lit)).stars,[]);
 if(fork)assert((await open(device(shelf(),fork),sent)).includes('Nothing'));
 // What the file says, and what it must not say.
 assert.deepEqual(Object.keys(o),['umbra','note','world','saved','planets','keys','friends','promises','quiet','names','relics','stars','growth','sum']);
 assert(o.umbra===1&&o.stars.length===0&&o.note.includes('Anyone who has this file'));
 assert(!sent.includes(String(phone('pilotID')))&&!sent.includes('pilot.example'));
 console.log('PASS files with stars, separate worlds and what a file holds')
})().catch(e=>{console.error(e);process.exit(1)});
