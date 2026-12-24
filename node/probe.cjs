// SPDX-License-Identifier: MPL-2.0
// VM pilots use real WebSocket connections, no shared storage or tab channel.
const load=require('../tests/compat.cjs'),assert=require('node:assert/strict');
const urls=process.argv.slice(2),clients=[];
function client(index,url=urls[index]){
 const game=load('tests/v3.html.in',null,'https://pilot'+index+'.example/',{WebSocket,ArrayBuffer});
 game('custom='+JSON.stringify(url)+';arrival();startPublic()');clients.push(game);
 return game
}
const a=client(0),b=client(1),c=client(2,urls[1]);
const interval=setInterval(()=>clients.forEach(g=>g('airTick();syncSky(now())')),80);
async function wait(test,title){
 for(let i=0;i<120;i++){
  if(test()){console.log('PASS '+title);return}
  await new Promise(ok=>setTimeout(ok,90))
 }
 throw Error(title+' timed out '+clients.map(g=>g('JSON.stringify([publicStatus(),roster.size,stage])')))
}
(async()=>{
 await wait(()=>clients.every(g=>g('nearby.size===2')),'three pilots through two edge nodes');
 a('absorb(1,new Uint8Array(512).fill(128))');
 b('absorb(1,new Uint8Array(512).fill(1))');
 await wait(()=>clients.every(g=>g('litCount.get(1)===1024')),'M1 sector union across independent edges');
 assert(c('bits===0&&experience===0'));
 a('me.x=176;airTick(true)');
 await wait(()=>b('[...nearby.values()].some(p=>p.tx===176)'),'movement across nodes');
 a('chip(belt(1)[0],2,true);airTick(true)');
 await wait(()=>c('belt(1)[0].hp===2'),'shared asteroid hit across nodes');
 const dial=game=>game(`
  let p=waygate(stage);resetFlight(p.x,p.y);openGate();
  $('gateDest').value='0312';$('gateForm').onsubmit({preventDefault(){}})
 `);
 dial(b);await wait(()=>a('[...roster.values()].some(p=>p.at===312)&&nearby.size===1'),'map presence across sectors');
 assert(b('nearby.size===0&&stage===312&&!skies.has(312)'));
 dial(c);
 await wait(()=>b('nearby.size===1')&&c('nearby.size===1'),'rendezvous at gate 0312');
 assert(b('atGate()')&&c('atGate()'));
 b('switchPublic(false)');await wait(()=>c('nearby.size===0'),'departing pilot removed');
})().catch(e=>{console.error(e);process.exitCode=1}).finally(()=>{
 clearInterval(interval);clients.forEach(g=>g('stopPublic()'))
})
