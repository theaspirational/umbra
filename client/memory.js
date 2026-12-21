// SPDX-License-Identifier: MPL-2.0
// M1. Bit i belongs to cell i forever. Public art never changes private progress.
const skies=new Map,litCount=new Map,memKey='umbra/m1/'+WORLD+'/',magic=enc.encode(memKey+'\n');
let totalStars=0,memoryDB,storageKind='Opening…',dirtySky=false,memRadio,sendAt=0,memSeq=0,lastSync=0;
const lit=(a,i)=>a&&(a[i>>3]&(1<<(i&7)));
function unite(a,b){
 let count=0;
 for(let i=0;i<512;i++){
  let add=b[i]&~a[i];
  if(add){a[i]|=add;while(add){count++;add&=add-1}}
 }
 return count
}
function memoryNote(){
 $('saveSky').disabled=$('loadSky').disabled=storageKind==='Opening…';
 $('memoryCount').textContent='✦ '+totalStars.toLocaleString('en')+' stars · '+skies.size+' sectors';
 $('memoryMode').textContent=storageKind+' · '+(!isPublic()?'Offline':lastSync?'Sky received':memRadio?.open?'Listening':'Local sky');
}
function absorb(n,data,write=true){
 if(!(n>=1&&n<=9999&&Number.isInteger(n)&&data?.length===512))return 0;
 let a=skies.get(n)||new Uint8Array(512),added=unite(a,data);
 if(!added)return 0;
 totalStars+=added;skies.set(n,a);litCount.set(n,(litCount.get(n)||0)+added);
 if(write)persistSky(n);
 if(stage===n)dirtySky=true;
 if(visible==='journey')memoryNote();
 return added
}
function fallbackSky(n){
 if(!saveLocal('m1/'+n,btoa(String.fromCharCode(...skies.get(n)))))storageKind='Save failed · Export now';
}
function persistSky(n){
 if(!memoryDB){fallbackSky(n);return}
 // Read + union + write in one transaction, including edits from another tab.
 try{
  let tx=memoryDB.transaction('skies','readwrite'),db=tx.objectStore('skies'),r=db.get(n);
  r.onsuccess=()=>{absorb(n,r.result,false);db.put(skies.get(n),n)};
  tx.onabort=()=>{storageKind='Backup storage';fallbackSky(n);memoryNote()}
 }catch{storageKind='Backup storage';fallbackSky(n)}
}
function readBackup(key,value){
 if(key?.startsWith(root+'m1/')&&value?.length===684){
  try{absorb(Number(key.slice((root+'m1/').length)),Uint8Array.from(atob(value),c=>c.charCodeAt(0)),false)}catch{}
 }
}
addEventListener('storage',e=>readBackup(e.key,e.newValue));
function openMemory(){
 try{
  for(let i=0;i<localStorage.length;i++){
   let k=localStorage.key(i);
   if(k?.startsWith(root+'m1/'))readBackup(k,localStorage.getItem(k))
  }
 }catch{}
 const fallback=()=>{if(!storageKind.startsWith('Save failed'))storageKind='Browser storage';memoryNote()};
 try{
  let req=indexedDB.open(memKey,1);
  req.onupgradeneeded=()=>req.result.createObjectStore('skies');
  req.onerror=fallback;
  req.onsuccess=()=>{
   memoryDB=req.result;
   memoryDB.onversionchange=()=>{memoryDB.close();memoryDB=null;fallback()};
   let loaded=memoryDB.transaction('skies').objectStore('skies').openCursor();
   loaded.onerror=fallback;
   loaded.onsuccess=()=>{
    let cursor=loaded.result;
    if(cursor){absorb(cursor.key,cursor.value,false);cursor.continue()}
    else{storageKind='IndexedDB';memoryNote()}
   };
   for(let n of skies.keys())persistSky(n)
  }
 }catch{fallback()}
}
// Snapshot body = sorted (big endian sector, 512 bytes). FNV-1a detects file damage only.
function checkSky(a){
 let h=2166136261;
 for(let i=0;i<a.length-4;i++)h=Math.imul(h^a[i],16777619);
 return h>>>0
}
function snapshot(){
 let a=new Uint8Array(magic.length+514*skies.size+4),v=new DataView(a.buffer),p=magic.length;
 a.set(magic);
 for(let n of [...skies.keys()].sort((a,b)=>a-b)){
  v.setUint16(p,n);a.set(skies.get(n),p+2);p+=514
 }
 v.setUint32(p,checkSky(a));return a
}
function mergeSnapshot(a){
 let v=new DataView(a.buffer,a.byteOffset,a.length),end=a.length-4,seen=0;
 if(end<magic.length||end>magic.length+514*9999||(end-magic.length)%514||
  !magic.every((x,i)=>x===a[i])||checkSky(a)!==v.getUint32(end))throw Error();
 for(let p=magic.length;p<end;p+=514){
  let n=v.getUint16(p);if(n<=seen||n>9999)throw Error();seen=n
 }
 let added=0;
 for(let p=magic.length;p<end;p+=514)added+=absorb(v.getUint16(p),a.subarray(p+2,p+514));
 return added
}
$('saveSky').onclick=()=>{
 let link=document.createElement('a'),url=URL.createObjectURL(new Blob([snapshot()],{type:'application/octet-stream'}));
 link.download=WORLD+'.memory';link.href=url;link.click();setTimeout(()=>URL.revokeObjectURL(url),30000)
};
$('loadSky').onclick=()=>$('skyFile').click();
$('skyFile').onchange=async e=>{
 let file=e.target.files[0];if(!file)return;
 try{
  if(file.size>magic.length+514*9999+4)throw Error();
  let a=new Uint8Array(await file.arrayBuffer());
  $('memoryResult').textContent='Merged · +'+mergeSnapshot(a)+' stars'
 }catch{$('memoryResult').textContent='Invalid file or different world.'}
 e.target.value=''
};
// A separate socket keeps old relays and p3 movement independent.
function startMemory(){
 let b=memRadio={air:true,memory:true,url:(radios.find(r=>r.open)||radios[0]).url,topic:utf(memKey+airStage)};
 lastSync=0;sendAt=0;
 dialBroker(b);sendSky(true,true)
}
function stopMemory(){
 let b=memRadio;memRadio=null;
 if(b){let ws=b.ws;b.ws=null;try{ws?.close()}catch{}}
 lastSync=0
}
function sendSky(ask=false,tabOnly=false){
 if(!isPublic()||stage!==airStage||!memRadio)return;
 let a=new Uint8Array(524),d=new DataView(a.buffer);
 a[0]=5;a[1]=+ask;d.setUint32(2,airID);d.setUint32(6,++memSeq);d.setUint16(10,stage);
 if(skies.has(stage))a.set(skies.get(stage),12);
 try{channel?.postMessage(a)}catch{}
 if(!tabOnly&&memRadio.open)emit(memRadio,packet(48,memRadio.topic,a))
}
function hearSky(a){
 if(!isPublic()||a.length!==524||a[0]!==5||a[1]>1)return;
 let d=new DataView(a.buffer,a.byteOffset,a.length),id=d.getUint32(2);
 if(!id||id===airID||!d.getUint32(6)||d.getUint16(10)!==stage||stage!==airStage)return;
 let data=a.subarray(12),fresh=absorb(stage,data);
 lastSync=now();
 let own=skies.get(stage);
 if(own&&(a[1]||!fresh&&own.some((v,i)=>v&~data[i])))dirtySky=true
}
function syncSky(t){
 let b=memRadio;
 if(!b)return;
 let flightRadio=radios.find(r=>r.open);
 if(flightRadio&&flightRadio.url!==b.url){stopMemory();startMemory();return}
 if(!b.ws){if(t>(b.retry||0))dialBroker(b)}
 else if(!b.open&&t-b.since>12000||t-b.read>42000){try{b.ws.close()}catch{}}
 else if(b.open&&t-(b.probe||0)>15000){b.probe=t;emit(b,new Uint8Array([192,0]))}
 if(t>=sendAt&&(dirtySky||t>=sendAt+12000)){
  sendSky();dirtySky=false;sendAt=t+1200
 }
}
