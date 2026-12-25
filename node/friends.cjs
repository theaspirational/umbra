// SPDX-License-Identifier: MPL-2.0
// The game of today in two VMs, meeting over real WebSockets through two of our relays. It needs the build from python3 cljs.py tests.
const load=require('../tests/compat.cjs'),assert=require('node:assert/strict');
const urls=process.argv.slice(2),timers=[],games=[];
for(let i=0;i<2;i++){
 const g=load('.dev/tests.html',null,'https://pilot'+i+'.example/',{WebSocket,ArrayBuffer,setInterval:(f,ms)=>timers.push(setInterval(f,ms))});
 g(`brokers[0].url='${urls[0]}';brokers[1].url='${urls[1]}';W=800;H=600;centX=400;centY=339;scale=viewScale=1;settle();maintain()`);games.push(g)
}
const [a,b]=games,wait=async(test,title)=>{
 for(let i=0;i<100;i++){if(test()){console.log('PASS '+title);return}await new Promise(ok=>setTimeout(ok,90))}
 throw Error(title+' timed out')
};
(async()=>{
 await wait(()=>games.every(g=>g('pilots.size===1&&brokers.every(b=>b.open)')),'4.1 pilots on two relays');
 for(const g of games)g('sector(tile(-6,2));resetFlight(0,0)');
 b('me.x=140');await wait(()=>a('Math.abs([...pilots.values()][0].tX-gX()-140)<1'),'4.1 movement');
 // Both cross to another sun, and meet there on a topic of its own.
 for(const g of games)g('arrive(squareAt(-13,12)+2,0,0)');
 b('me.x=90');await wait(()=>a('pilots.size===1&&aloud.endsWith("/sky/1")&&Math.abs([...pilots.values()][0].tX-gX()-90)<1'),'4.9 pilots at another sun');
 b('say("Привіт")');await wait(()=>a('[...pilots.values()][0].line?.s==="Привіт"'),'4.1 chat');
 b('announce(1);online=false');await wait(()=>a('!pilots.size'),'4.1 departure')
})().catch(e=>{console.error(e);process.exitCode=1}).finally(()=>{timers.forEach(clearInterval);for(const g of games)g('for(let b of brokers){let w=b.ws;b.ws=null;w?.close()}')})
