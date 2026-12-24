// SPDX-License-Identifier: MPL-2.0
// A second engine for the same rule files, in plain JavaScript. It takes over
// where a browser has WebAssembly switched off, and the tests hold it against
// CLIPS. It knows templates with single slots, facts, and rules that only assert.
function smallEngine(text){
 const fail=(p,s)=>{throw Error((p.name?p.name+': ':'')+s)};
 const read=s=>{ // text to nested arrays; strings become {s}
  let out=[[]];
  for(let m of s.matchAll(/;[^\n]*|"((?:\\[^]|[^"\\])*)"|[()&|~]|:(?=\()|[^\s()&|~";]+/g)){
   let t=m[0];
   if(t[0]===';')continue;
   if(t==='(')out.push([]);
   else if(t===')'){let a=out.pop();out.at(-1).push(a)}
   else out.at(-1).push(t[0]==='"'?{s:m[1].replace(/\\([^])/g,'$1')}:/^[-+]?(\d+\.?\d*|\.\d+)(e[-+]?\d+)?$/i.test(t)?+t:t)
  }
  return out[0]
 };
 const num=f=>(...a)=>{if(a.some(v=>typeof v!=='number'))throw Error('Expected a number, got '+a.find(v=>typeof v!=='number'));return f(...a)};
 const chain=f=>num((...a)=>a.every((v,i)=>!i||f(a[i-1],v))),fold=f=>num((...a)=>a.reduce(f));
 const calls={'+':fold((a,b)=>a+b),'-':fold((a,b)=>a-b),'*':fold((a,b)=>a*b),'/':fold((a,b)=>a/b),'**':num((a,b)=>a**b),
  min:num(min),max:num(max),abs:num(abs),sqrt:num(sqrt),integer:num(Math.trunc),mod:num((a,b)=>a-b*Math.trunc(a/b)),
  '<':chain((a,b)=>a<b),'>':chain((a,b)=>a>b),'<=':chain((a,b)=>a<=b),'>=':chain((a,b)=>a>=b),'=':chain((a,b)=>a===b),'<>':num((a,...r)=>r.every(b=>a!==b)),
  eq:(a,...r)=>r.every(b=>a===b),neq:(a,...r)=>r.every(b=>a!==b),not:a=>!a,'str-cat':(...a)=>a.join('')};
 const word=t=>t?.s??(t==='TRUE'||t!=='FALSE'&&t);
 function work(t,p){ // an expression becomes a function of the variables
  if(!Array.isArray(t)){
   if(t[0]==='?')return v=>{if(!(t in v))fail(p,t+' has no value');return v[t]};
   let k=word(t);return()=>k
  }
  let[f,...a]=t;
  if(f==='if'){let k=a.indexOf('else');if(a[1]!=='then'||a.length!==(k<0?3:5))fail(p,'if needs then and else');let[q,,y,,n='FALSE']=a,[c,d,e]=[q,y,n].map(u=>work(u,p));return v=>c(v)?d(v):e(v)}
  let g=a.map(u=>work(u,p));
  if(f==='and')return v=>g.every(h=>h(v));
  if(f==='or')return v=>g.some(h=>h(v));
  let c=calls[f];if(!Object.hasOwn(calls,f))fail(p,'the small engine has no ('+f+' ...)');
  return v=>c(...g.map(h=>h(v)))
 }
 const kinds={},tables=[],rules=[],derived=new Set;
 function fact(t,p){
  let[name,...slots]=t,k=kinds[name];if(!k)fail(p,'there is no template '+name);
  let set=Object.fromEntries(slots.map(([s,e])=>{if(!(s in k))fail(p,name+' has no slot '+s);return[s,work(e,p)]}));
  return v=>[name,Object.fromEntries(Object.keys(k).map(s=>[s,set[s]?set[s](v):k[s]]))]
 }
 function test(c,p){ // ?x&:(> ?x 0), ~light, a|b
  let any=[[]],no=false;
  for(let i=0;i<c.length;i++){
   let t=c[i],flip=no;no=false;
   if(t==='&')continue;if(t==='~'){no=true;continue}if(t==='|'){any.push([]);continue}
   let g;
   if(t===':'){let e=work(c[++i],p);g=(x,v)=>e(v)}
   else if(t==='?')g=()=>true;
   else if(t[0]==='?')g=(x,v)=>t in v?v[t]===x:(v[t]=x,true);
   else{let k=word(t);g=x=>x===k}
   any.at(-1).push(flip?(x,v)=>!g(x,v):g)
  }
  return(x,v)=>any.some(all=>all.every(g=>g(x,v)))
 }
 function pattern(t,p){
  let[name,...slots]=t,k=kinds[name];if(!k)fail(p,'there is no template '+name);
  let tests=slots.map(([s,...c])=>{if(!(s in k))fail(p,name+' has no slot '+s);return[s,test(c,p)]});
  return{name,fits:(f,v)=>tests.every(([s,g])=>g(f[s],v))}
 }
 let all=pieces(text).map(p=>({p,t:read(p.code)[0]}));
 for(let{p,t}of all)if(p.kind==='deftemplate')
  kinds[p.name]=Object.fromEntries(t.slice(2).filter(Array.isArray).map(([,s,...more])=>{let d=more.find(m=>m[0]==='default');return[s,d?word(d[1]):more.some(m=>m[1]==='NUMBER')?0:'nil']}));
 for(let{p,t}of all)if(p.kind==='deffacts')for(let f of t.slice(2))if(Array.isArray(f))tables.push(fact(f,p)({}));
 for(let{p,t}of all){
  if(/^def(template|facts)$/.test(p.kind))continue;
  if(p.kind!=='defrule')fail(p,'the small engine does not know '+p.kind);
  let arrow=t.indexOf('=>');if(arrow<0)fail(p,'a rule needs =>');
  let when=t.slice(2,arrow).filter(Array.isArray).map(c=>c[0]==='test'?{when:work(c[1],p)}:c[0]==='not'?{...pattern(c[1],p),not:true}:pattern(c,p));
  let then=t.slice(arrow+1).flatMap(a=>{if(a[0]!=='assert')fail(p,'the small engine can only assert');return a.slice(1).map(f=>{derived.add(f[0]);return fact(f,p)})});
  rules.push({p,when,then})
 }
 for(let{p,when}of rules)for(let c of when)if(c.not&&derived.has(c.name))fail(p,'(not ('+c.name+')) would depend on the order of rules');
 const base={};for(let[n,s]of tables)(base[n]||=[]).push(s);
 return{tables:tables.map(([n,s])=>[n,{...s}]),close(){},ask(asked,most=patience){
  let store=Object.fromEntries(Object.entries(base).map(([n,a])=>[n,[...a]])),seen=new Set,facts=[],fired=0,spent=false,done=new Set;
  for(let f of read(asked)){let[n,s]=fact(f,{name:''})({});(store[n]||=[]).push(s)}
  for(let[n,a]of Object.entries(store))for(let s of a)seen.add(n+JSON.stringify(s));
  let news=null;
  do{
   let fresh=[];
   for(let r of rules){
    if(news&&!r.when.some(c=>news.has(c.name)))continue;
    (function go(i,v,key){
     if(spent)return;
     let c=r.when[i];
     if(!c){
      key=r.p.name+key;if(done.has(key))return;done.add(key);
      if(++fired>most){spent=true;return}
      for(let t of r.then){let f=t(v),k=f[0]+JSON.stringify(f[1]);if(!seen.has(k)){seen.add(k);fresh.push(f)}}
      return
     }
     let list=store[c.name]||[];
     if(c.when){if(c.when(v))go(i+1,v,key)}
     else if(c.not){if(!list.some(f=>c.fits(f,{...v})))go(i+1,v,key)}
     else for(let j=0;j<list.length;j++){let w={...v};if(c.fits(list[j],w))go(i+1,w,key+' '+j)}
    })(0,{},'')
   }
   for(let f of fresh){(store[f[0]]||=[]).push(f[1]);facts.push(f)}
   news=new Set(fresh.map(f=>f[0]))
  }while(news.size&&!spent);
  return{facts:facts.map(([n,s])=>[n,{...s}]),fired,spent,said:''}
 }}
}
