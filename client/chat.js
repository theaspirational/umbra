// SPDX-License-Identifier: MPL-2.0
// A short line above the spirit, shown only to pilots close by. It crosses open
// servers unencrypted, and strangers write too: plain text, short, few, mutable.
const plain=new TextDecoder('utf-8',{fatal:true}),mutes=new Set,EAR=1500;
let chatOn=readLocal('chat')!=='0',mine=null,quota=5,listed='';
const audible=()=>[...pilots.values()].filter(p=>!p.away&&apart(p)<EAR).sort((a,b)=>apart(a)-apart(b)).slice(0,6);
const tidy=s=>[...s.normalize('NFC').replace(/[\p{C}\p{Zl}\p{Zp}]/gu,' ').replace(/(\p{M}{2})\p{M}+/gu,'$1').replace(/\s+/g,' ').trim()].slice(0,80).join('');
function listenTo(p,a){
 let t=now();quota=min(5,quota+(t-(listenTo.at||0))/1200);listenTo.at=t;
 if(!chatOn||mutes.has(p.id)||apart(p)>EAR||a.length>330||t-(p.line?.t||-1e5)<900||quota<1)return;
 let s;try{s=tidy(plain.decode(a))}catch{return}
 if(!s)return;
 quota--;p.line={s,t};bell(587,.4);bell(784,.5,.08)
}
function say(s){
 s=tidy(s);if(!s||now()-(mine?.t||-1e5)<1500)return false;
 mine={s,t:now()};
 let head=new Uint8Array(10),d=new DataView(head.buffer);head[0]=7;d.setUint32(2,pilotID);d.setUint32(6,++serial);
 broadcast(concat(head,enc.encode(s)));
 if(!audible().length)alertMe('Nobody is close enough to hear',2.4);return true
}
function wrapLine(s,w){ // three rows at most, long words are cut
 let rows=[''];
 for(let word of s.split(' '))for(let i=0,k=0;k<word.length||!i;i++){
  let part=word.slice(k),r=rows.at(-1),lead=r&&!i?r+' ':'';
  if(c.measureText(lead+part).width<=w){rows[rows.length-1]=lead+part;break}
  if(r&&!i){rows.push('');i=-1;continue}
  let n=part.length;while(n>1&&c.measureText(part.slice(0,n)).width>w)n--;
  rows[rows.length-1]=part.slice(0,n);rows.push('');k+=n
 }
 rows=rows.filter(Boolean);if(rows.length>3){rows.length=3;rows[2]=rows[2].slice(0,-1)+'…'}
 return rows
}
function bubble(p,line,col){
 let t=(now()-line.t)/1000,life=4+line.s.length*.07;if(t>life)return;
 let x=sx(p.x),y=sy(p.y);if(edge(x,y,-20))return;
 c.save();c.globalAlpha=min(1,t*6,(life-t)*2);c.font='500 13px -apple-system,"Segoe UI",sans-serif';
 let rows=line.rows||=wrapLine(line.s,min(210,W-60)),w=max(...rows.map(r=>c.measureText(r).width))+22,h=rows.length*17+13;
 let u=cl(x,w/2+8,W-w/2-8),v=max(118+h,y-34*max(1,viewScale/scale));
 box(u-w/2,v-h,w,h,13,'#0a1626f2',col+'aa');path([x-5,v-.5,x,v+6,x+5,v-.5],'#0a1626',col+'aa');
 rows.forEach((r,i)=>label(r,u,v-h+15+i*17,13,white,'center',500));c.restore()
}
function bubbles(){
 if(!chatOn||visible)return;
 for(let p of pilots.values())if(p.line&&!mutes.has(p.id))bubble(here(p),p.line,p.col);
 if(mine)bubble(me,mine,ice)
}
function chatHud(x,y,r){
 $('chat').hidden=!chatOn||!online||!!visible||!$('talk').hidden||!pilots.size||!audible().length;
 if($('chat').hidden)return;
 frame('chat',x,y,r);
 local(x,y);c.beginPath();c.moveTo(-4,4);c.lineTo(-5,9);c.lineTo(1,5);c.ellipse(0,-1,9,6.5,0,1.4,1.4+T*.93);c.closePath();c.strokeStyle=white;c.lineWidth=1.7;c.stroke();done()
}
function openTalk(){
 if(!chatOn||visible||!online||resting())return;
 clearInput();$('talk').hidden=false;listed='';nearby();$('say').focus()
}
function closeTalk(){$('talk').hidden=true;$('say').blur()}
function nearby(){ // who can hear, each with a mute button
 if($('talk').hidden!==false)return;
 let list=audible(),key=list.map(p=>p.id+(mutes.has(p.id)?'m':'')).join();
 if(key===listed)return;listed=key;
 $('ears').replaceChildren(...list.map(p=>{
  let b=document.createElement('button'),m=mutes.has(p.id);b.type='button';b.style.color=p.col;
  b.textContent=(m?'Unmute ':'Mute ')+p.call;b.onclick=()=>{m?mutes.delete(p.id):mutes.add(p.id);nearby()};return b
 }))
}
$('talk').onsubmit=e=>{e.preventDefault();if(!$('say').value.trim())return closeTalk();if(say($('say').value)){$('say').value='';closeTalk()}};
$('hush').onclick=closeTalk;
addEventListener('pointerdown',e=>{if($('talk').hidden===false&&e.target===canvas){closeTalk();e.stopPropagation()}},true);
