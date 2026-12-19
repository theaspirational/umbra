// SPDX-License-Identifier: MPL-2.0
'use strict';
const root=new URL(self.registration.scope);
const build='__BUILD__';
const prefix='umbra:'+root.pathname+':';
const key=prefix+build;
const paths=['./','./universe.html?'+build,'./manifest.webmanifest','./icon-180.png','./icon-192.png','./icon-512.png'];
const url=path=>new URL(path,root).href;
self.addEventListener('install',event=>event.waitUntil((async()=>{
  const cache=await caches.open(key);
  try{
    await cache.addAll(paths.map(path=>new Request(url(path),{cache:'reload'})));
    const shell=await cache.match(url('./'));
    if(!(await shell.text()).includes('universe.html?'+build))throw Error('Inconsistent Pages deployment');
    const game=await cache.match(url(paths[1]));
    const digest=await crypto.subtle.digest('SHA-256',await game.arrayBuffer());
    const hash=Array.from(new Uint8Array(digest),b=>b.toString(16).padStart(2,'0')).join('');
    if(hash!=='__SHA__')throw Error('The stored game differs from the release');
    await self.skipWaiting();
  }catch(error){
    await caches.delete(key);
    throw error;
  }
})()));
self.addEventListener('activate',event=>event.waitUntil((async()=>{
  await self.clients.claim();
  const windows=await self.clients.matchAll({type:'window'});
  for(const w of windows)if(w.url.startsWith(root.href))w.postMessage({type:'umbra-ready',build});
  for(const k of await caches.keys())if(k.startsWith(prefix)&&k!==key)await caches.delete(k);
})()));
self.addEventListener('fetch',event=>{
  const request=event.request,u=new URL(request.url);
  if(request.method!=='GET'||u.origin!==root.origin||!u.pathname.startsWith(root.pathname))return;
  const file=u.pathname.slice(root.pathname.length);
  const home=file===''||file==='index.html';
  const game=file==='universe.html';
  if(!home&&!game&&!paths.includes('./'+file))return;
  event.respondWith((async()=>{
    const cache=await caches.open(key);
    const local=home?'./':game?paths[1]:'./'+file;
    // A new navigation fetches the latest release. Never reload an active flight.
    if(home||(game&&u.search!=='?'+build)){
      const controller=new AbortController();
      const timeout=setTimeout(()=>controller.abort(),4500);
      try {
        const fresh=await fetch(request,{cache:'no-store',signal:controller.signal});
        if(fresh.ok)return fresh;
      }catch{}finally{clearTimeout(timeout)}
    }
    return await cache.match(url(local))||fetch(request);
  })());
});
