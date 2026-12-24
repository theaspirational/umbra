// SPDX-License-Identifier: MPL-2.0
const fs=require('node:fs'),assert=require('node:assert/strict');
const load=require('../tests/compat.cjs');
const [url,mode,path]=process.argv.slice(2);
const g=load('tests/v3.html.in',null,'https://fresh.example/',{WebSocket,ArrayBuffer});
g('custom='+JSON.stringify(url)+';arrival();startPublic()');
const interval=setInterval(()=>g('syncSky(now())'),80);
(async()=>{
 if(mode==='write')g('absorb(1,new Uint8Array(512).fill(5))');
 for(let i=0;i<70;i++){
  await new Promise(ok=>setTimeout(ok,60));
  if(!g('memRadio.open&&litCount.get(1)===1024'))continue;
  if(mode==='write'){
   g('sendSky()');
   fs.writeFileSync(path,g('snapshot()'))
  }else{
   assert.deepEqual([...fs.readFileSync(path)],[...g('snapshot()')]);
   assert.equal(g('experience+archive.size+bits'),0)
  }
  return
 }
 throw Error('No archived sky')
})().catch(e=>{console.error(e);process.exitCode=1}).finally(()=>{
 clearInterval(interval);g('stopPublic()')
})
