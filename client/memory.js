// SPDX-License-Identifier: MPL-2.0
// M1. Bit i belongs to cell i forever. Public art never changes private progress.
const skies=new Map,litCount=new Map,memKey='umbra/m1/'+WORLD+'/',magic=enc.encode(memKey+'\n');
let totalStars=0,memoryDB,storageKind='Opening…';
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
 $('pack').disabled=storageKind==='Opening…';
 $('memoryCount').textContent='✦ '+totalStars.toLocaleString('en')+' stars · '+skies.size+' sectors';
 $('memoryMode').textContent=storageKind
}
function absorb(n,data,write=true){
 if(!(n>=1&&n<=9999&&Number.isInteger(n)&&data?.length===512))return 0;
 let a=skies.get(n)||new Uint8Array(512),added=unite(a,data);
 if(!added)return 0;
 totalStars+=added;skies.set(n,a);litCount.set(n,(litCount.get(n)||0)+added);
 if(write)persistSky(n);
 if(visible==='journey')memoryNote();
 return added
}
function fallbackSky(n){
 if(!saveLocal('m1/'+n,btoa(String.fromCharCode(...skies.get(n)))))storageKind='Save failed · Save a copy now';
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
// FNV-1a detects damage only.
function checkSky(a){
 let h=2166136261;
 for(let x of a)h=Math.imul(h^x,16777619);
 return h>>>0
}
// Sky files of 4.1 and earlier: magic, sorted (big endian sector, 512 bytes), checksum.
function mergeSnapshot(a){
 let v=new DataView(a.buffer,a.byteOffset,a.length),end=a.length-4,seen=0;
 if(end<magic.length||end>magic.length+514*9999||(end-magic.length)%514||
  !magic.every((x,i)=>x===a[i])||checkSky(a.subarray(0,end))!==v.getUint32(end))throw Error();
 for(let p=magic.length;p<end;p+=514){
  let n=v.getUint16(p);if(n<=seen||n>9999)throw Error();seen=n
 }
 let added=0;
 for(let p=magic.length;p<end;p+=514)added+=absorb(v.getUint16(p),a.subarray(p+2,p+514));
 return added
}
