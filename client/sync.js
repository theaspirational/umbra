// SPDX-License-Identifier: MPL-2.0
// Linked devices play one planet. They share a secret and meet on a topic that
// follows from it. Servers and strangers see blocks of random bytes there.
// One device flies, the others rest. A counter per device tells whether one copy
// of the planet already holds everything another one did; if both flew apart,
// the later flight counts and the other copy goes to the shelf. Light never adds up.
const marks='0123456789abcdefghjkmnpqrstvwxyz'; // no i, l, o or u to misread
const nonce=token(12),lanes=new Map,known=new Set,queue=new Set;
let link=null,pair=null,settling=0,startLoad=0,lastState=0,told='',placeWas='',choice=null;
function token(n){return[...crypto.getRandomValues(new Uint8Array(n))].map(x=>marks[x&31]).join('')}
const check2=s=>{let h=checkSky(enc.encode(s));return marks[h&31]+marks[h>>5&31]};
const newCode=()=>{let s=token(26);return s+check2(s)}; // 130 random bits and a check
function readCode(s){ // typed, pasted or the whole address from the QR code
 s=String(s).split('#').pop().toLowerCase().replace(/[^a-z0-9]/g,'').replace(/o/g,'0').replace(/[il]/g,'1');
 return s.length===28&&check2(s.slice(0,26))===s.slice(26)?s:''
}
const deviceName=()=>{let u=navigator.userAgent;return /iPhone/.test(u)?'iPhone':/iPad/.test(u)||/Mac/.test(u)&&coarse?'iPad':/Android/.test(u)?'Android':/Mac/.test(u)?'Mac':/Windows/.test(u)?'Windows':/CrOS/.test(u)?'Chromebook':'Computer'};
const resting=()=>gone||!!link&&!link.fresh&&!!link.holder&&link.holder!==link.id;

// ---------- sealed messages ----------
async function openLane(code,listener){ // the secret gives an address and a key, and neither gives the other
 let hash=p=>crypto.subtle.digest('SHA-256',enc.encode('umbra/s1/'+WORLD+'/'+p+'/'+code));
 let name='umbra/s1/'+WORLD+'/'+[...new Uint8Array(await hash('topic'))].slice(0,16).map(digits16).join('');
 let lane={code,name,key:await crypto.subtle.importKey('raw',await hash('key'),'AES-GCM',false,['encrypt','decrypt'])};
 lanes.set(code,lane);
 tune(name,async a=>{
  if(a.length<46||a.length>4000||a[0]!==8||a[1]!==1)return;
  a=a.slice();let id=a.slice(2,14).join();if(known.has(id))return; // both servers bring it
  try{
   let b=new Uint8Array(await crypto.subtle.decrypt({name:'AES-GCM',iv:a.slice(2,14),additionalData:enc.encode(name)},lane.key,a.slice(14)));
   if(known.has(id)||lanes.get(code)!==lane)return;known.add(id);if(known.size>4000)known.delete(known.values().next().value);
   if(b[0]===1)listener(JSON.parse(plain.decode(b.slice(1))));else if(b[0]===2&&b.length===516)hearSquare(b)
  }catch{}
 });
 return lane
}
function closeLane(code){let l=lanes.get(code);lanes.delete(code);if(l)tune(l.name)}
async function seal(code,body){
 let lane=lanes.get(code);if(!lane||!connected())return;
 // Every note has the same length, so its size tells nothing.
 if(!body.length)body=concat([1],enc.encode(JSON.stringify(body).padEnd(1200)));
 let iv=crypto.getRandomValues(new Uint8Array(12)),box=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:enc.encode(lane.name)},lane.key,body);
 known.add(iv.join());broadcast(concat([8,1],iv,new Uint8Array(box)),lane.name)
}

// ---------- the planet they share ----------
const progress=(p=home,light=shards)=>checkSky(enc.encode(JSON.stringify([p.id,p.name,light,p.spent,p.used,p.arm,p.trips||0,p.grown])));
const keepLink=()=>saveLocal('link',JSON.stringify(link));
function skyMark(){let h=0;for(let[n,a]of skies)h^=Math.imul(checkSky(a)^n,2654435761);for(let n of archive)h^=Math.imul(n+7,1640531527);return h>>>0}
function note(){ // called with every save
 if(!link||link.fresh||resting())return;
 let mark=progress(),grew=mark!==link.mark;
 if(settling&&(grew||now()-settling>8000&&cargo>startLoad))settling=0;
 if(!settling){link.leg=link.turn;let place=home.at+''+mark;if(place!==placeWas)link.when=max(Date.now(),link.when+1);placeWas=place} // hovering is not flying
 if(grew){count();link.mark=mark}
 keepLink();if(grew)tell()
}
const count=()=>link.vec[link.id]=link.n=max(link.n||0,link.vec[link.id]||0)+1; // never the same number twice
function stir(n){if(link)queue.add(n)}
function tell(more){ // what this device knows: whose turn it is, and the planet unless it is still to be chosen
 if(!link||gone)return;
 lastState=now();
 let o={d:link.id,n:deviceName(),...more};
 if(!link.fresh)Object.assign(o,{t:link.turn,h:link.holder,v:link.vec,l:link.leg,w:link.when,u:link.over,b:+untouched(),s:skyMark(),p:{...home,shards}});
 told=JSON.stringify([o.p,o.t]);
 return seal(link.code,o)
}
function hail(){if(!link||gone)return;tell({ask:1})}
function takeTurn(){
 if(!link||link.fresh||gone)return;
 link.turn=max(Date.now(),link.turn+1);link.holder=link.id;settling=now();startLoad=cargo;keepLink();showRest();hail()
}
function giveUp(){ // someone else flies now
 clearInput();target=null;homing=0;if(connected())announce(1);closeTalk();showRest()
}
function become(planet){ // the planet of a file, the shelf or another device takes the place of this one
 let n=home.n;
 cargo=rare=warm=hotAt=0;vital=1;wokeAt=age;shots=[];
 shards=planet.shards;delete planet.shards;Object.assign(home,planet);if(home.n!==n)belts.clear();
 wake()
}
const shelved=(list,bare=untouched())=>bare||saveLocal('shelf',JSON.stringify([pack(),...list].slice(0,12)));
function hearState(S){
 if(!link||gone||typeof S.d!=='string'||S.d===link.id||!/^[a-z0-9]{8}$/.test(S.d))return;
 if(S.bye){delete link.peers[S.d];keepLink();showChain();return}
 if(Object.keys(link.peers).length<16||link.peers[S.d])link.peers[S.d]={name:tidy(String(S.n)).slice(0,12),at:Date.now()};
 if(pair?.guest===S.d)endPair();
 if(!S.p){keepLink();showChain();if(S.ask&&!link.fresh)reply(S);return}
 let was=resting();if(!was&&!link.fresh)saveHome();
 let p=planetOf(S.p),V={},loaded=!was&&!settling&&cargo>0; // a load on the way is worth keeping too
 for(let[k,n]of Object.entries(S.v).slice(0,16))if(/^[a-z0-9]{8}$/.test(k))V[k]=tame(n,1e12);
 if(link.fresh){choose({...S,p,v:V});return}
 let t=tame(S.t,1e14),w=tame(S.w,1e14),l=tame(S.l,1e14);
 if(t>link.turn||t===link.turn&&S.h>link.holder){link.turn=t;link.holder=String(S.h);settling=0}
 let ids=new Set([...Object.keys(V),...Object.keys(link.vec)]),more=false,less=false;
 for(let k of ids){let a=V[k]||0,b=link.vec[k]||0;if(a>b)more=true;if(a<b)less=true}
 let apart=more&&less,take=apart?w>link.when||w===link.when&&S.d>link.id:more||!less&&(l>link.leg||l===link.leg&&w>link.when)&&(link.holder!==link.id||settling);
 // The later flight remembers which counts it overruled, so that their device
 // knows its own flight is not in here, even if it never hears of the argument.
 let u=S.u?.[link.id],own=link.vec[link.id]||0,overruled=u&&own>u[0]&&own<=u[1]&&own>(link.safe??-1);
 if(take){link.vec=V;link.over=S.u||{};link.safe=V[link.id]||0}
 else if(apart)for(let k of ids)if(V[k]>(link.vec[k]||0)){link.over[k]=[link.vec[k]||0,V[k]];link.vec[k]=V[k]}
 if(take){
  let other=(apart||overruled||loaded||p.id!==home.id)&&progress(p,p.shards)!==progress();
  if(other&&!shelved(shelf())){leave('There is no room here to keep your present planet, so this device has left.');return}
  become(p);
  link.leg=l;link.when=w;link.mark=progress();settling=0;
  saveHome();saveLocal('shards',String(shards));
  if(other)alertMe('Your other flight was later · this planet is on the shelf',5);
  else if(!resting())alertMe('Caught up with '+link.peers[S.d].name,2.4)
 }
 if(resting()&&!was)giveUp();
 keepLink();showRest();showChain();
 if(S.ask||less&&!take)reply(S);
 if(S.full&&S.s!==skyMark())shareSky()
}
let answered=-1e5;
function reply(S){
 if(now()-answered<400)return;answered=now();
 let differ=S.s!==skyMark();tell({full:+differ});if(differ)shareSky()
}
function shareSky(){for(let n of [...skies.keys(),...archive])queue.add(n)}
function hearSquare(b){ // 1 byte kind, 2 bytes square, 1 byte relic, 512 bytes of stars
 if(!link||link.fresh)return;
 let n=b[1]*256+b[2];if(n<1||n>cols*rows)return;
 absorb(n,b.slice(4));if(b[3]===1&&remember(n))saveLocal('relics',JSON.stringify([...archive]))
}
function keepUp(){ // ten times a second or so
 if(pair&&now()>pair.until)endPair();
 if(gone||!link||!connected())return;
 if(queue.size&&!link.fresh){let n=queue.values().next().value;queue.delete(n);seal(link.code,concat([2,n>>8,n&255,archive.has(n)?1:0],skies.get(n)||new Uint8Array(512)))}
 if(link.fresh?now()-lastState>2500:!resting()&&!document.hidden&&now()-lastState>1e4){
  if(link.fresh)return void hail();
  lastState=now();saveHome();if(told!==JSON.stringify([{...home,shards},link.turn]))tell()
 }
}

// ---------- linking ----------
function choose(S){ // the first meeting: two planets, and one of them goes on
 if(untouched())return settleWith(S,true);
 if(S.b)return settleWith(S,false);
 choice=S;
 if(offer?.chain)offer.planet=S.p;
 else{panel('carry');offer={chain:1,planet:S.p};carry()}
}
function settleWith(S,theirs){
 choice=null;offer=0;
 if(theirs&&!shelved(shelf())){leave('There is no room here to keep your present planet, so nothing has changed.');return}
 let other=!untouched();
 delete link.fresh;link.vec=S.v;link.turn=tame(S.t,1e14);link.holder=String(S.h);
 if(theirs){become(S.p);saveLocal('shards',String(shards))}else{link.over={};for(let k in S.v)link.over[k]=[-1,S.v[k]];count()}
 if(theirs)link.over=S.u||{};
 link.mark=progress();link.leg=tame(S.l,1e14);link.when=theirs?tame(S.w,1e14):Date.now();
 link.turn=max(Date.now(),link.turn+1);link.holder=link.id;link.safe=link.vec[link.id]||0;keepLink();saveHome();
 panel();shareSky();tell({ask:1});light=.7;
 alertMe('Linked · '+home.name+(theirs&&other?' · the other planet is on the shelf':''),4);bell(523,.8);bell(784,1.2,.12)
}
const canLink=()=>!!crypto.subtle;
async function startPair(){ // show a code that works once and is not the secret itself
 if(!canLink())return carry('Linking needs a secure https address.');
 if(!link){
  link={code:newCode(),id:token(8),turn:0,holder:'',vec:{},leg:0,when:Date.now(),mark:0,over:{},peers:{}};
  await openLane(link.code,hearState);link.mark=progress();takeTurn()
 }
 endPair();
 let code=newCode();pair={code,until:now()+6e5};
 await openLane(code,m=>{
  if(!pair||pair.code!==code||typeof m.hi!=='string'||m.hi===link.id)return;
  pair.guest||=m.hi;if(pair.guest===m.hi)seal(code,{go:link.code})
 });
 showChain()
}
function endPair(){if(pair){closeLane(pair.code);pair=null;showChain()}}
async function join(code){
 if(!canLink())return carry('Linking needs a secure https address.');
 if(pair?.code===code)return;
 if(link)await leave();
 let id=token(8);
 clearInterval(join.timer);let knock=()=>seal(code,{hi:id});
 pair={code,until:now()+6e5,guestSide:true};panel('carry');
 await openLane(code,async m=>{
  let real=typeof m.go==='string'&&readCode(m.go);if(!real||pair?.code!==code)return;
  clearInterval(join.timer);endPair();
  link={code:real,id,fresh:1,turn:0,holder:'',vec:{},leg:0,when:0,mark:0,over:{},peers:{}};keepLink();
  await openLane(real,hearState);showChain();hail()
 });
 join.timer=setInterval(()=>{if(pair?.code===code&&now()<pair.until)knock();else clearInterval(join.timer)},1500);knock();showChain()
}
async function leave(why=''){
 endPair();
 if(link){let old=link.code;await tell({bye:1});link=null;closeLane(old);saveLocal('link','')}
 queue.clear();settling=0;choice=null;offer=0;showRest();if(visible==='carry')carry(why);else if(why)alertMe(why,5)
}
const pageLink=code=>{ // the address of the page the player sees, or the public one
 let base='https://theaspirational.github.io/umbra/';
 try{let u=new URL(parent.location.href);if(/^https?:$/.test(u.protocol))base=u.origin+u.pathname}catch{}
 return base+'#'+code
};
function takeHash(){ // a scanned code opens the game with the code after #. It leaves the address at once.
 let code='';
 for(let w of [window,window.parent])try{let c=readCode(w.location.hash);if(c){code=c;w.history.replaceState(null,'',w.location.pathname+w.location.search)}}catch{}
 if(!code)return;
 if(!link&&untouched())join(code);
 else if(link){panel('carry');carry('This device is linked already. Leave first, then open the code again.')}
 else{panel('carry');$('joinCode').value=code;carry('A code to link this device was opened. Tap Link if it is yours.')}
}
const ago=t=>{let m=round((Date.now()-t)/6e4);return m<2?'just now':m<90?m+' min ago':m<2880?round(m/60)+' h ago':round(m/1440)+' days ago'};
function showChain(){
 if(visible!=='carry')return;
 $('chain').hidden=!link||!!link.fresh||!!pair;$('unlinked').hidden=!!link;$('leave').hidden=!link&&!pair;$('leave').textContent=pair?'Cancel':'Leave';
 $('members').replaceChildren(...!link?[]:[[link.id,{name:deviceName()+' (this one)'}],...Object.entries(link.peers)].map(([id,p])=>{
  let row=document.createElement('div'),b=document.createElement('b'),s=document.createElement('span');
  b.textContent=p.name;s.textContent=id===link.holder?'flying':p.at?ago(p.at):'resting';row.append(b,s);return row
 }));
 let show=pair&&!pair.guestSide;
 $('pairing').hidden=!pair&&!link?.fresh;$('qr').hidden=$('spoken').hidden=!show;$('addDevice').hidden=!!pair||!!link?.fresh;
 $('codeForm').hidden=!!pair||!!link;
 $('pairNote').textContent=!connected()?'Looking for the servers…':show?'Point the camera of your other device at this, or choose I have a code there. It works once, for ten minutes.':'Looking for your other device. Keep the game open on both.';
 if(show&&$('spoken')._code!==pair.code){$('spoken')._code=pair.code;$('spoken').textContent=pair.code.match(/.{4}/g).join(' ');drawCode(pageLink(pair.code),$('qr'))}
}
function showRest(){
 let r=resting();$('rest').hidden=!r;$('restMore').hidden=gone;$('buttons').inert=r||!!visible;
 if(r)$('restNote').textContent=gone?'Umbra is open in another window':'Flying on your '+(link.peers[link.holder]?.name||'other device')
}
$('flyHere').onclick=()=>{if(gone)location.reload();else takeTurn()};
$('restMore').onclick=()=>panel('carry');
$('addDevice').onclick=()=>startPair().catch(()=>carry('Linking does not work in this browser.'));
$('leave').onclick=()=>pair&&link&&Object.keys(link.peers).length?endPair():leave(pair?'':'This device has left. Its planet stays here.');
$('codeForm').onsubmit=e=>{e.preventDefault();let code=readCode($('joinCode').value);$('joinCode').value='';if(code)join(code);else carry('That code has a typing mistake.')};
$('spoken').onclick=async()=>{try{await navigator.clipboard.writeText(pageLink(pair.code));$('pairNote').textContent='Copied.'}catch{}};
// The same game open twice on one device: the newer window goes on, the older one stops saving.
const stepAside=()=>{if(gone)return;gone=true;endPair();if(connected())announce(1);panel();showRest()};
addEventListener('storage',e=>{if(e.key===root+'open'&&e.newValue!==nonce)stepAside()});
async function wakeLink(){
 saveLocal('open',nonce);
 try{let v=JSON.parse(readLocal('link')||'null');if(v&&readCode(v.code)&&v.vec&&v.peers)link=v}catch{}
 if(link&&canLink()){
  if(!link.fresh){if(link.mark!==progress())count();link.mark=progress();link.turn=max(Date.now(),link.turn+1);link.holder=link.id;settling=now();startLoad=cargo;keepLink()}
  await openLane(link.code,hearState)
 }
 takeHash();try{parent.addEventListener('hashchange',takeHash)}catch{}
}
document.addEventListener('visibilitychange',()=>{
 if(document.hidden){if(link&&!resting()){saveHome();tell()}return}
 if(readLocal('open')&&readLocal('open')!==nonce)stepAside();else takeTurn()
});
