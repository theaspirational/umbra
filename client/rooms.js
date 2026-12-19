// SPDX-License-Identifier: MPL-2.0
// Room invitations are generated on players' devices. No shared room in Git.
const WORLD='__WORLD__',EDITION='__VERSION__',invite='';
const original='<!doctype html>\n'+document.documentElement.outerHTML;
const valid=s=>s.startsWith(WORLD+'.')&&/^[\w-]{32}$/.test(s.slice(WORLD.length+1));
const code=()=>WORLD+'.'+btoa(String.fromCharCode(...rndBytes(24))).replaceAll('/','_').replaceAll('+','-');
let pass=valid(invite)?invite:code(),route,raw,topic;
function identify(){
 let bytes=atob(pass.split('.')[1].replaceAll('_','/').replaceAll('-','+'));
 route='umbra/p1/'+WORLD+'/'+Array.from(bytes.slice(0,8),s=>digitsHex(s.charCodeAt(0))).join('');
 raw=btoa(bytes.slice(8));topic=utf(route)
}
function digitsHex(x){return x.toString(16).padStart(2,'0')}
identify();enabled=valid(invite);
function roomFile(){
 return original.replace(/invite='[\w.-]*'/,"invite='"+pass+"'")
}
function enablePlay(){
 if(!enabled){enabled=true;start=now();connect()}
 info()
}
$('saveRoom').onclick=()=>{
 enablePlay();
 let a=document.createElement('a'),url=URL.createObjectURL(new Blob([roomFile()],{type:'text/html'}));
 a.href=url;a.download=WORLD+'-'+route.slice(-6)+'.html';a.click();setTimeout(()=>URL.revokeObjectURL(url),30000)
};
$('copyRoom').onclick=async()=>{
 enablePlay();let field=$('ticket');field.value=pass;field.focus();field.select();
 try{await navigator.clipboard.writeText(pass);$('roomNote').textContent='Скопійовано'}catch{$('roomNote').textContent='Скопіюйте виділений код'}
};
$('joinRoom').onclick=()=>{
 const s=$('ticket').value.trim();
 if(!valid(s)){$('roomNote').textContent='Потрібен код світу '+WORLD;return}
 if(s!==pass){
  disconnect();group=null;pass=s;identify();quitIDs.clear();mine=theirs=-1e5;
  $('incode').value=$('outcode').value=$('directstate').textContent='';$('codebox').hidden=true;
  sector(1);resetFlight(0,0);moved=false;shots=[];updateSky()
 }
 $('ticket').value='';$('roomNote').textContent='Кімнату вибрано';enablePlay()
};
