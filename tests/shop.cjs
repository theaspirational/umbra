// SPDX-License-Identifier: MPL-2.0
// Familiars are bought with light, on every linked device and beside an older game.
const net=require('./net.cjs'),assert=require('node:assert/strict'),{far}=require('./letters.cjs');
// Another edition may take the place of one side: OTHER is the test build of an older game.
const file=process.argv[2],other=process.env.OTHER||file;
const state=g=>JSON.parse(g('JSON.stringify([home.used,shards,home.spent,crewTotal()])')),same=(a,b)=>JSON.stringify(state(a))===JSON.stringify(state(b));
const quiet=async why=>{await net.pass(30000);const mark=net.wire.length;await net.pass(60000);const n=net.wire.slice(mark).filter(m=>m.t.startsWith('umbra/s1/')&&m.url.includes('emqx')).length;assert(n<8,why+': '+n)};
const link=async(P,L)=>{P('startPair()');await net.until(5000,()=>P('!!pair'),'a code');L(`join(readCode(${JSON.stringify(P('pageLink(pair.code)'))}))`);await net.until(12000,()=>L('!!link&&!link.fresh'),'linked');await net.pass(3000)};
const turn=async(to,from)=>{to('takeTurn()');await net.until(20000,()=>from('resting()')&&!to('resting()'),'the other one flies');to("homeView();enterHome();belts.set(home.n,Object.assign([],{h:habitat(home.n)}));drops.length=0")};
(async()=>{
 {// Two devices with this version, and nobody comes by themselves on either.
  const P=await net.open(file,{}),L=await net.open(file,{kind:'laptop'});P('shards=home.shown=60;home.trips=3;saveHome()');await link(P,L);await turn(P,L);
  P('recruit()&&recruit()');assert.deepEqual(state(P),[2,41,19,3]);await net.until(20000,()=>same(P,L),'the laptop has both');
  await turn(L,P);L('recruit();employ("weaver",1)');assert.deepEqual(state(L),[3,29,31,4]);await net.until(20000,()=>same(P,L)&&P('home.crew.weaver===1'),'and back');await quiet('two that agree');
  assert.deepEqual(state(P),[3,29,31,4],'and none came for nothing');for(const g of [P,L])net.close(g);
  console.log('PASS linked devices share what was bought')}
 {// An older one goes on as it always did. What it brings counts, and both settle.
  const P=await net.open(file,{}),L=await net.open(other,{kind:'laptop'});P('shards=home.shown=60;home.trips=3;saveHome()');await link(P,L);await turn(P,L);
  const had=state(P)[0],cost=P('nextPrice()');assert(had===0||other!==file&&had===5,'by the old rule it brought five, not '+had);P('recruit()');assert.deepEqual(state(P),[had+1,60-cost,cost,had+2]);await net.until(20000,()=>same(P,L),'it is there');await quiet('beside an older one');
  await turn(L,P);L('for(let i=0;i<300;i++)flight(1/30)');await net.pass(9000);const came=L('home.used');assert(came===had+1,'and it brings no more than the light had earned: '+came);
  await net.until(20000,()=>same(P,L),'the newer one has the same');await turn(P,L);const [used,light]=state(P),price=P('nextPrice()');assert(P('recruit()'));
  await net.until(20000,()=>same(P,L),'bought on top');assert.deepEqual(state(P).slice(0,2),[used+1,light-price]);await quiet('and then silence');
  P('saveHome()');const x=await net.open(file,{disk:net.disk(Object.fromEntries(P.disk.m)),online:false});assert.deepEqual(state(x),state(P),'also after a restart');for(const g of [P,L,x])net.close(g);
  console.log('PASS beside a linked device with an older game nothing is lost and nothing goes round in circles')}
 process.exit()
})().catch(e=>{console.error(e);process.exit(1)});
