// SPDX-License-Identifier: MPL-2.0
// X-Wing against the three vectors of draft-connolly-cfrg-xwing-kem-11 and against another implementation,
// ml_kem768_x25519 of @noble/post-quantum 0.8.1. The seeds of the second list follow from a text.
const load=require('./compat.cjs'),assert=require('node:assert/strict'),crypto=require('node:crypto'),fs=require('node:fs');
const g=load(process.argv[2]),{draft,noble}=JSON.parse(fs.readFileSync(__dirname+'/x-wing.json'));
const sha=b=>crypto.createHash('sha256').update(b).digest('hex'),hex=b=>Buffer.from(b).toString('hex'),here=b=>g('a=>Uint8Array.from(a)')([...b]);
const seed=(text,n)=>here(crypto.createHash('shake256',{outputLength:n}).update('umbra wing '+text).digest()),un=s=>here(Buffer.from(s,'hex'));
(async()=>{
 const check=async(s,e,pk,box,secret)=>{const k=await g('wingPair')(s),r=await g('wingEnclose')(k.pk,e);assert.equal(sha(k.pk),pk);assert.equal(sha(r.box),box);assert.equal(hex(r.secret),secret);assert.equal(hex(await g('wingDisclose')(k,r.box)),secret);return[k,r]};
 for(const[s,e,...rest]of draft)await check(un(s),un(e),...rest);
 for(const[i,[pk,box,secret,other]]of noble.entries()){const[k,r]=await check(seed('key '+i,32),seed('secret '+i,64),pk,box,secret),bad=r.box.slice();bad[i*56]^=1<<i%8;
  assert.equal(hex(await g('wingDisclose')(k,bad)),other,'a changed answer gives another secret')}
 const k=await g('wingPair')(),r=await g('wingEnclose')(k.pk);assert.equal(k.pk.length,1216);assert.equal(r.box.length,1120);
 assert.notEqual(hex(r.secret),hex((await g('wingEnclose')(k.pk)).secret));
 for(const at of [1088,1119]){const bad=r.box.slice();bad[at]^=1;assert.notEqual(hex(await g('wingDisclose')(k,bad)),hex(r.secret),'both locks count')}
 assert(!await g('wingEnclose')(k.pk.slice(1)));assert(!await g('wingDisclose')(k,r.box.slice(1)));
 const zero=k.pk.slice();zero.fill(0,1184);await assert.rejects(g('wingEnclose')(zero));
 console.log('PASS X-Wing: '+draft.length+' vectors of the draft and '+noble.length+' keys, answers and secrets of another implementation')
})().catch(e=>{console.error(e);process.exit(1)});
