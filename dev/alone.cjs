// SPDX-License-Identifier: MPL-2.0
// One order for the workbench without a browser. Run by dev.py on your own code.
const load=require('../tests/compat.cjs'),{readFileSync}=require('node:fs');
const order=JSON.parse(readFileSync(0,'utf8')),shelf=new Map;
const game=load(process.argv[2],null,'https://workbench.example/',{ORDER:order,localStorage:{getItem:k=>shelf.get(k)??null,setItem:(k,v)=>shelf.set(k,v),key(){},length:0}});
(async()=>{
 game('W=800;H=600;centX=400;centY=339;scale=viewScale=1;online=false;settle()');
 let r=await game("(async()=>{let r=await perform({do:'rules',files:ORDER.files});return r.ok&&ORDER.do!=='rules'?perform(ORDER):r})()");
 process.stdout.write(JSON.stringify(r))
})();
