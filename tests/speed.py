# SPDX-License-Identifier: MPL-2.0
"""Time for a frame in Chrome on a slowed-down processor, two editions taking turns.

  python3 tests/speed.py before.html after.html [slower=6]

Both files are builds from `python3 cljs.py tests`.
"""
import base64
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT), str(ROOT/'pwa')]
from test_site import command, running, until  # noqa: E402

OUT = "home.trips=9;home.arm=1;online=false;port=0;moved=true;wokeAt=-99;ringNow=1;sector(tile(-4,3));resetFlight(0,0);homeView(true);cargo=150;rare=30;hunters=[];"
RAID = "for(let i=0;i<3;i++)raider({strength:99,speed:300});"
RIVALS = "for(let i=0;i<3;i++){gatherer({speed:330});gatherers[i].x=me.x+150-150*i;gatherers[i].y=me.y-200;gatherers[i].load=40}for(let i=0;i<60&&!bounty;i++)ripen({size:6,times:2,buds:1,lasts:900});if(bounty)steerTo(spotHere(bounty));"
SCENES = {
    'flight': (OUT+'steerTo({x:-900,y:900})', OUT+'steerTo({x:-900,y:900})'),
    'three raiders': (OUT+RAID+'steerTo({x:900,y:0})', OUT+RAID+'steerTo({x:900,y:0})'),
    'three gatherers, rich place': (OUT+'steerTo({x:-900,y:900})', OUT+RIVALS),
    'raiders and gatherers': (OUT+RAID+'steerTo({x:900,y:0})', OUT+RIVALS+RAID),
}


class Page:
    def __init__(self, file, size, rate):
        made = command('POST', 'session', {'capabilities': {'alwaysMatch': {'browserName': 'chrome', 'goog:chromeOptions': {
            'args': ['--headless=new', '--window-size='+size, '--no-sandbox', '--disable-dev-shm-usage', '--disable-gpu']}}}})
        self.path = 'session/'+made['sessionId']
        command('POST', self.path+'/url', {'url': Path(file).resolve().as_uri()})
        until(lambda: self.js("document.getElementById('issue').hidden"), 'the game')
        self.js("(window.raf=requestAnimationFrame.bind(window),window.requestAnimationFrame=()=>0,window.play=new Function('code','with(Math)with(umbraDoor){return eval(code)}'),1)")
        command('POST', self.path+'/goog/cdp/execute', {'cmd': 'Emulation.setCPUThrottlingRate', 'params': {'rate': rate}})

    def js(self, code):
        return command('POST', self.path+'/execute/sync', {'script': 'return '+code, 'args': []})

    def frames(self, n):
        return command('POST', self.path+'/execute/async', {'script': '''const [n,ok]=arguments,a=[],go=()=>{
            const t=performance.now();play('flight(1/60);world();hud()');a.push(performance.now()-t);a.length<n?raf(go):ok(a)};raf(go)''', 'args': [n]})


def main(before, after, rate=6):
    driver = subprocess.Popen(['chromedriver', '--port=9515'], stdout=subprocess.DEVNULL)
    try:
        until(running, 'ChromeDriver')
        for size in ('500,900', '1440,900'):
            pages = [Page(before, size, float(rate)), Page(after, size, float(rate))]
            for name, codes in SCENES.items():
                times = [[], []]
                for page, code in zip(pages, codes):
                    page.js(f'(play({code!r}),1)')
                    page.frames(40)
                for i in range(6):
                    for k in ((0, 1) if i % 2 else (1, 0)):
                        times[k] += pages[k].frames(25)
                middle, slow = ([sorted(t)[int(len(t)*q)] for t in times] for q in (.5, .95))
                print(f'{size:9} {name:28} middle {middle[0]:5.1f} -> {middle[1]:5.1f} ms   slowest 5% {slow[0]:5.1f} -> {slow[1]:5.1f} ms', flush=True)
                if 'rich' in name:
                    print('   there:', pages[1].js("play('gatherers.length+\" gatherers, \"+(bounty?bounty.list.length:0)+\" left\"')"))
                    shot = command('GET', pages[1].path+'/screenshot')
                    Path(f'speed-{size[:4].strip(",")}.png').write_bytes(base64.b64decode(shot))
            for page in pages:
                command('DELETE', page.path)
    finally:
        driver.terminate()


if __name__ == '__main__':
    main(*sys.argv[1:])
