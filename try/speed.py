import json,subprocess,sys,time
from pathlib import Path
sys.path[:0]=[str(Path(__file__).resolve().parents[1]/'tests')]
from first import Phone, until, running
HOOK="""(()=>{const raf=window.requestAnimationFrame.bind(window);window.T={f:[],g:[],start:0};let last=0;
window.requestAnimationFrame=f=>raf(t=>{const a=performance.now();f(t);T.f.push(performance.now()-a);T.g.push(t-last);last=t});
const w=setInterval(()=>{const i=document.getElementById('issue');if(i&&i.hidden){T.start=performance.now();clearInterval(w)}},4)})();"""
def save(at,crew):
    h={"id":"abcdefgh0249","n":249,"name":"Lab","shards":900,"spent":1040,"shown":1940,"grown":[{"k":k,"l":5} for k in (0,23,34,1,3,14,4,24,44,2,22,33)],"used":40,"arm":3,"trips":30,"met":1,"flew":2,"at":at,"suns":14}
    if crew:h["crew"]={"guard":9,"courier":8,"lamplighter":8,"gardener":8,"weaver":8}
    return "try{if(!localStorage.getItem('done')){localStorage.setItem('umbra/p3/rings/home',"+json.dumps(json.dumps(h))+");localStorage.setItem('umbra/p3/rings/shards','900');localStorage.setItem('done','1')}}catch{};"
driver=subprocess.Popen(['chromedriver','--port=9515'])
try:
    until(running,'driver')
    print('file scene slow | start ms | frame work median p95 | gap median p95')
    for slow in (int(sys.argv[1]),):
        for scene,at,keys in [q for q in (('home',0,''),('flight',[300,4*19+10-9,0,0,40,1],'fly'),('map',0,'map')) if q[0]==sys.argv[2]]:
            for file in sys.argv[3:]:
                rows=[]
                for again in range(4):
                    p=Phone(Path(file),before=HOOK+save(at,True))
                    p.cdp('Emulation.setCPUThrottlingRate',rate=slow)
                    p.js("localStorage.removeItem('done')")
                    p.go(Path(file));time.sleep(2 if slow==1 else 4)
                    if keys=='map': p.js("(dispatchEvent(new KeyboardEvent('keydown',{code:'KeyM'})),dispatchEvent(new KeyboardEvent('keyup',{code:'KeyM'})),1)")
                    if keys=='fly': p.js("(dispatchEvent(new KeyboardEvent('keydown',{code:'KeyD'})),1)")
                    time.sleep(1.5);p.js("(T.f.length=0,T.g.length=0,1)");time.sleep(4)
                    rows.append(p.js("(q=>[T.start,q(T.f,.5),q(T.f,.95),q(T.g,.5),q(T.g,.95)])((a,k)=>[...a].sort((x,y)=>x-y)[Math.floor(a.length*k)])"));p.close()
                rows.sort(key=lambda r:r[1]);r=rows[len(rows)//2];s=sorted(x[0] for x in rows)[len(rows)//2]
                print(f'{Path(file).stem:14} {scene:7} x{slow} | {s:6.0f} | {r[1]:6.2f} {r[2]:6.2f} | {r[3]:6.1f} {r[4]:6.1f}',flush=True)
finally:
    driver.terminate()
