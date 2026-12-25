// SPDX-License-Identifier: MPL-2.0
// One order for the workbench without a browser. Run by dev.py on your own code.
const vm=require('node:vm'),{readFileSync}=require('node:fs'),{page}=require('../tests/compat.cjs');
const order=JSON.parse(readFileSync(0,'utf8')),html=readFileSync(process.argv[2],'utf8'),shelf=new Map;
const env=page(html,'https://workbench.example/',{WebAssembly,fetch:async()=>({}),
 localStorage:{getItem:k=>shelf.get(k)??null,setItem:(k,v)=>shelf.set(k,v),key(){},length:0}});
const run=s=>vm.runInContext(s,env),file=name=>run(readFileSync(name,'utf8'));
run('var self=globalThis');run(html.match(/<script>([^]*?)<\/script>/)[1]);
env.CLOSURE_IMPORT_SCRIPT=(name,text)=>{text?run(text):file(name);return true};
for(const [,name] of html.matchAll(/<script src="([^"]+)">/g))file(name);
run("goog.require('umbra.bench');let s=umbra.state;s.W=800;s.H=600;s.cent_x=400;s.cent_y=339;s.scale=s.view_scale=1;umbra.home.settle()");
(async()=>{
 const perform=run('umbra.bench.perform');
 let r=await perform({do:'rules',files:order.files});
 if(r.ok&&order.do!=='rules')r=await perform(order);
 delete r.stack;
 process.stdout.write(JSON.stringify(r))
})();
