# SPDX-License-Identifier: MPL-2.0
"""The workbench in a copy of the repository: changes, undo, mistakes, closed doors."""
import http.client
import json
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def main():
    with tempfile.TemporaryDirectory() as d:
        copy = Path(d)/'umbra'
        shutil.copytree(ROOT, copy, ignore=shutil.ignore_patterns('.git', '.dev', 'dist', '*.webp', '__pycache__'))
        raiders = copy/'rules/raiders.clp'
        first = raiders.read_text()

        def cli(*words, fine=True):
            r = subprocess.run([sys.executable, 'dev.py', *words], cwd=copy, capture_output=True, text=True, timeout=60)
            assert (r.returncode == 0) == fine, r.stdout+r.stderr
            return r.stdout if fine else r.stderr

        # Without a workbench: Node takes the place of the page.
        assert 'raiders' in cli('set', 'raiders', 'theft', 'share', '0.5') and '(share 0.5)' in raiders.read_text()
        assert '"share": 0.605' in cli('ask', '(square (depth 0.5) (own 0))')
        now = raiders.read_text()
        assert 'rules/raiders.clp' in cli('rule', '(defrule raider-steals (touch (strong 1)) => (assert (say (text 1))))', fine=False)
        assert raiders.read_text() == now, 'a wrong rule is not written'
        raiders.write_text(first)

        server = subprocess.Popen([sys.executable, 'dev.py', '--quiet', '--port', '0'], cwd=copy, stdout=subprocess.PIPE, text=True)
        try:
            port, token = re.search(r'http://127\.0\.0\.1:(\d+)/\?t=(\S+)', server.stdout.readline()).groups()

            def call(method, path, body=None, **headers):
                c = http.client.HTTPConnection('127.0.0.1', int(port), timeout=30)
                c.request(method, path, body, {k.replace('_', '-'): v for k, v in headers.items()})
                r = c.getresponse()
                return r.status, r.read().decode()
            own = f'http://127.0.0.1:{port}'
            state = json.dumps({'do': 'sets'})
            assert call('POST', '/do', state, X_Umbra=token, Origin=own)[0] == 200
            for headers in ({}, {'X_Umbra': 'x'+token}, {'X_Umbra': token, 'Origin': 'https://example.com'},
                            {'X_Umbra': token, 'Origin': 'null'}, {'X_Umbra': token, 'Host': 'example.com:'+port}):
                assert call('POST', '/do', state, **headers)[0] == 403, headers
            assert call('GET', '/')[0] == 403 and call('GET', '/events')[0] == 403
            status, page = call('GET', '/?t='+token)
            assert status == 200 and "WORLD='rings-dev'" in page

            # A page that answers as the game would.
            heard, c = [], http.client.HTTPConnection('127.0.0.1', int(port), timeout=60)
            c.request('GET', f'/events?t={token}&p=page1')
            line = c.getresponse()

            def listen():
                while True:
                    try:
                        text = line.readline().decode()
                    except (OSError, ValueError, AttributeError):
                        return
                    if not text:
                        return
                    if text.startswith('data: '):
                        o = json.loads(text[6:])
                        heard.append(o)
                        bad = o['do'] == 'rules' and '(oops' in o['files']['raiders']
                        answer = {'ok': False, 'error': 'oops'} if bad else {'ok': True, 'value': {'changed': ['x']}}
                        call('POST', '/answer', json.dumps({'id': o.get('id'), **answer}), X_Umbra=token)
            threading.Thread(target=listen, daemon=True).start()

            def until(check, what):
                for _ in range(100):
                    if check():
                        return
                    time.sleep(.05)
                raise AssertionError(what)
            until(lambda: heard, 'the page gets the files first')
            cli('set', 'sun', 'armour', 'level=1', 'costs', '99')
            assert '(costs 99)' in heard[-1]['files']['sun'] and '(costs 99)' in (copy/'rules/sun.clp').read_text()
            raiders.write_text(first.replace('(share 0.35)', '(share 0.4)'))
            until(lambda: '(share 0.4)' in heard[-1]['files']['raiders'], 'an editor saves a file')
            raiders.write_text(first+'(oops')
            until(lambda: '(oops' in heard[-1]['files']['raiders'], 'and breaks it')
            time.sleep(.3)
            cli('undo')
            assert '(share 0.4)' in raiders.read_text(), 'undo leaves the broken text behind'
            cli('undo')
            assert raiders.read_text() == first
            cli('undo')
            assert '(costs 260)' in (copy/'rules/sun.clp').read_text()
            assert 'Nothing to undo' in cli('undo', fine=False)
            cli('rule', '(defrule mine (road) => (assert (say (text "Hello"))))')
            assert (copy/'rules/mine.clp').is_file()
            cli('undo')
            assert not (copy/'rules/mine.clp').exists()
            cli('save', 'calm')
            cli('set', 'raiders', 'theft', 'share', '0.9')
            cli('use', 'calm')
            assert raiders.read_text() == first
            assert ((copy/'.dev/session.json').stat().st_mode & 0o77) == 0
        finally:
            server.kill()
    print('PASS workbench: numbers, rules, editor, undo, named sets, mistakes, closed to other pages')


if __name__ == '__main__':
    main()
