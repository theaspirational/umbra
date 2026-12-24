# SPDX-License-Identifier: MPL-2.0
"""Open the published page in two Chrome sessions and see whom each of them meets."""
import hashlib
import subprocess
import sys
import time
import urllib.request

sys.path[:0] = ['tests', 'pwa']
from meet import command, running, until  # noqa: E402

URL = 'https://theaspirational.github.io/umbra/'
game = urllib.request.urlopen(URL+'universe.html').read()
same = game == open('universe.html', 'rb').read()
print('PASS' if same else 'NOTE', 'live file', len(game), 'bytes', hashlib.sha256(game).hexdigest()[:12],
      'same as this branch' if same else 'DIFFERENT', flush=True)
driver = subprocess.Popen(['chromedriver', '--port=9515'])
paths = []
try:
    until(running, 'ChromeDriver')
    for size in ('412,915', '1280,800'):
        s = command('POST', 'session', {'capabilities': {'alwaysMatch': {'browserName': 'chrome', 'goog:chromeOptions': {
            'args': ['--headless=new', '--window-size='+size, '--no-sandbox', '--disable-dev-shm-usage']}}}})
        paths.append('session/'+s['sessionId'])
        command('POST', paths[-1]+'/url', {'url': URL})
    js = lambda p, code: command('POST', p+'/execute/sync', {'script': "const d=document.querySelector('iframe').contentDocument;"+code, 'args': []})
    for p in paths:
        until(lambda: js(p, "return d.getElementById('issue')?.hidden"), 'the game')
        print('PASS started', js(p, 'return d.title'), flush=True)
        js(p, "d.getElementById('help').click()")
    who = lambda p: js(p, "return d.getElementById('who').textContent")
    until(lambda: all('You are' in who(p) for p in paths), 'a connection', 40)
    names = [who(p).split('.')[0].replace('You are ', '') for p in paths]
    t = time.monotonic()
    try:
        until(lambda: names[1] in who(paths[0]) and names[0] in who(paths[1]), 'meeting on the live page', 40)
        print(f'PASS the two sessions see each other after {time.monotonic()-t:.1f} s:', names, flush=True)
    except RuntimeError as error:
        print('NOTE', error, names, flush=True)
    print('SEEN by the second:', who(paths[1]), flush=True)
    for _ in range(4):
        print('SEEN', who(paths[0]), flush=True)
        time.sleep(10)
finally:
    for p in paths:
        command('DELETE', p)
    driver.terminate()
