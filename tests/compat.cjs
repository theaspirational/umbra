// SPDX-License-Identifier: MPL-2.0
// Functional tests for the client packet handlers. Run only on reviewed code.
const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const {webcrypto}=require('node:crypto');
// As much of a browser as the game needs without a screen.
function page(html,url,extras){
 const nodes={};
 return vm.createContext({
  location:new URL(url),performance,crypto:webcrypto,atob,btoa,TextEncoder,TextDecoder,console,URL,
  matchMedia:()=>({matches:false}),clearTimeout(){},setTimeout(){},
  document:{documentElement:{outerHTML:html.slice(html.indexOf("<html"))},hidden:false,getElementById:id=>nodes[id]||=({getContext:()=>({}),textContent:"",value:"",style:{},focus(){},blur(){},replaceChildren(){}}),createElement:()=>({append(){},replaceChildren(){},style:{}}),addEventListener(){}},
  addEventListener(){},setInterval(){},window:{},...extras
 });
}
function load(file,copy=null,url='file:///universe.html',extras={}){
 const html=copy||fs.readFileSync(file,'utf8');
 const boot=html.split('<script>')[1].split('</script>')[0];
 new vm.Script(boot);
 const payload=boot.match(/const packed='([^']+)'/),engine=boot.match(/const engine='([^']+)'/);
 const CLIPS=engine&&extras.CLIPS!==null?new WebAssembly.Instance(new WebAssembly.Module(require('node:zlib').inflateSync(Buffer.from(engine[1],'base64')))).exports:null;
 const body=payload?boot.slice(0,boot.indexOf('const packed='))+require('node:zlib').inflateSync(Buffer.from(payload[1],'base64')).toString():boot;
 const src=body.replace('(()=>{','').replace(/\}\)\(\);\s*$/,'');
 const env=page(html,url,{...extras,CLIPS});
 let run=s=>vm.runInContext(s,env);
 new vm.Script(body);
 // The ClojureScript game: everything but the start. Its names are behind a door (tests/umbra).
 const start='umbra.main.start()';
 if(src.includes(start)){
  run('var self=globalThis');run(src.slice(0,src.lastIndexOf(start)));
  assert(run('typeof umbraDoor')==='object','The tests need the build from cljs.py tests');
  const inside=run;
  return run=s=>inside('with(Math)with(umbraDoor){'+s+'}')
 }
 assert(src.includes('space();resize();viewScale=scale;'));
 run(src.slice(0,src.lastIndexOf('space();resize();viewScale=scale;')));
 return run
}
module.exports=load;load.page=page;
if(require.main===module){
const files=process.argv.slice(2);
let a=load(files[0]),b=load(files[1]);
const layout='(()=>{let all=[];for(let i=1;i<=9999;i++){sector(i);all.push(mission)}return JSON.stringify(all)})()';
assert(a(layout)===b(layout),'Sector layouts changed');
for(let prev of files.slice(0,2))assert(load(prev)(layout)===load(files[2])(layout),'v3 layout');
for(let file of files.slice(3)){
 let other=load(file);
 assert(!other("valid('"+b('pass')+"')"),'Fork must reject the main invitation');
 const clone=load(file,other('roomFile()'));
 assert.equal(other('route'),clone('route'));
 assert.equal(clone('enabled'),true)
}
for(const [i,j] of [0,1,2].flatMap(i=>[0,1,2].map(j=>[i,j]))){
 const host=i?'https://a.example/universe.html':'file:///universe.html';
 let u=load(files[i],null,host),v=load(files[j],null,'https://b.example/index.html');
 assert.notEqual(u('location.origin'),v('location.origin'));
 assert.notEqual(u('route'),v('route'));
 assert(!u('enabled')&&!v('enabled'));
 const invitation=u('roomFile()');
 assert.equal((invitation.match(/,invite='[^']+'/g)||[]).length,1);
 u=load(files[i],invitation,host);
 const code=u('pass');
 assert.equal(u('enabled'),true);
 v("$('ticket').value='"+code+"';$('joinRoom').onclick()");
 assert.equal(v('enabled'),true);
 assert(u('route')===v('route')&&u('raw')===v('raw'),'Room mismatch');
 function send(from,to,quit=false){
  const msg=from('pack('+quit+')');assert.equal(msg.byteLength,26);assert.equal(msg[0],2);
  to("receive(Uint8Array.from(["+[...msg]+"]),'tab')")
 }
 u('me.x=53;moved=true');send(u,v);send(v,u);assert.equal(v('teammate().tx'),53);
 // Old editions still send a pulse. The new client accepts the packet
 // but has no scan input. Simulate an older peer on its p1 channel.
 const legacySignal=(game,k)=>game(k===2?'mine=performance.now();me.signal++;resonate()':'pulse()');
 legacySignal(u,i);send(u,v);assert.equal(v('teammate().signal'),1);
 assert.equal(v('typeof manta==="function"&&wakeSector===1'),!!j);
 legacySignal(v,j);send(v,u);assert(u('resonance>0')&&v('resonance>0'));
 u('newBits(0b10101)');v('newBits(0b01010)');send(v,u);send(u,v);
 assert(u('gate')&&v('gate'));v('advance(2)');send(v,u);
 assert(u('stage===2&&bits===0'));send(u,v,true);assert.equal(v('team.size'),0);
 console.log('PASS v'+(i+1)+' / v'+(j+1))
}
console.log('PASS layouts for 9999 sectors. Isolated forks checked:',files.length-3)
}
