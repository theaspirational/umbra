// SPDX-License-Identifier: MPL-2.0
// ML-KEM-768 against another implementation, @noble/post-quantum 0.8.1. The seeds follow from a text.
const load=require('./compat.cjs'),assert=require('node:assert/strict'),crypto=require('node:crypto'),fs=require('node:fs');
const g=load(process.argv[2]),rows=JSON.parse(fs.readFileSync(__dirname+'/ml-kem.json'));
const sha=b=>crypto.createHash('sha256').update(b).digest('hex'),hex=b=>Buffer.from(b).toString('hex'),here=b=>g('a=>Uint8Array.from(a)')([...b]);
const seed=(text,n)=>here(crypto.createHash('shake256',{outputLength:n}).update('umbra kem '+text).digest());
rows.forEach(([key,box,secret,other],i)=>{const k=g('kemPair')(seed('key '+i,64)),e=g('enclose')(k.ek,seed('secret '+i,32));
 assert.equal(sha(k.ek),key);assert.equal(sha(e.box),box);assert.equal(hex(e.secret),secret);assert.equal(hex(g('disclose')(k,e.box)),secret);
 const bad=e.box.slice();bad[i*54]^=1<<i%8;assert.equal(hex(g('disclose')(k,bad)),other,'a changed answer gives another secret')});
const k=g('kemPair')(here(crypto.randomBytes(64)));assert(!g('enclose')(k.ek.slice(1))&&!g('disclose')(k,here(crypto.randomBytes(1087))));
const high=k.ek.slice();high[0]=255;high[1]|=15;assert(!g('enclose')(high),'numbers out of range are no key');
assert.notEqual(hex(g('enclose')(k.ek).secret),hex(g('enclose')(k.ek).secret));
console.log('PASS ML-KEM-768: '+rows.length+' keys, answers and secrets of another implementation');
