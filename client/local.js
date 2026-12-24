// SPDX-License-Identifier: MPL-2.0
// Everything a player owns stays in this browser, filed under the world's name.
const root='umbra/p3/'+WORLD+'/',enc=new TextEncoder(),now=()=>performance.now();
const readLocal=key=>{try{return localStorage.getItem(root+key)}catch{}};
const saveLocal=(key,v)=>{try{localStorage.setItem(root+key,v);return true}catch{return false}};
const pilotID=crypto.getRandomValues(new Uint32Array(1))[0]||1;
