# SPDX-License-Identifier: MPL-2.0
"""The workbench in a copy of the repository: rules, code, the REPL, undo, mistakes, closed doors."""
import http.client
import json
import re
import shutil
import socket
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def editor(port, heard):
    """What Calva and CIDER do: a Clojure session, a copy of it, and that one turned into the game's."""
    from dev import bencode, bdecode
    line = socket.create_connection(('127.0.0.1', port))
    answers = line.makefile('rb')

    def ask(op, **more):
        line.sendall(bencode({'op': op, 'id': 'x', **more}))
        got = [bdecode(answers)]
        while 'done' not in got[-1].get('status', []):
            got.append(bdecode(answers))
        assert all(m['id'] == 'x' for m in got)
        return {k: v for m in got for k, v in m.items()}
    assert {'eval', 'load-file', 'clone', 'completions'} <= set(ask('describe')['ops'])
    java = ask('clone')['new-session']
    assert ask('eval', session=java, code='(+ 1 2) (def x 20) (str *ns* x)')['value'] == '"user20"'
    game = ask('clone', session=java)['new-session']
    assert 'To quit, type: :cljs/quit' in ask('eval', session=game, code='(umbra.dev/cljs)')['out']
    assert ask('eval', session=game, ns='umbra.flight', code='(defn flight [dt] dt)', file='src/umbra/flight.cljs', line=9, column=1)['value'] == '300'
    assert 'umbra.flight.flight = ' in heard[-1]['text']
    assert ask('eval', session=java, code='(inc 1)')['value'] == '2', 'the other session stays in Clojure'
    assert {'flight', 'flight-law'} & {c['candidate'] for c in ask('completions', session=game, ns='umbra.flight', prefix='fli')['completions']}
    found = ask('lookup', session=game, ns='umbra.main', sym='flight')['info']
    assert found['file'].endswith('src/umbra/flight.cljs') and found['line'] > 1, found
    assert 'unknown-op' in ask('nonsense')['status']
    rude = socket.create_connection(('127.0.0.1', port))
    rude.sendall(b'POST / HTTP/1.1\r\nHost: x\r\n\r\nd2:op4:eval4:code7:(+ 1 1)e')
    assert rude.recv(100) == b'', 'a web page cannot talk to it'


def main():
    with tempfile.TemporaryDirectory() as d:
        copy = Path(d)/'umbra'
        shutil.copytree(ROOT, copy, ignore=shutil.ignore_patterns('.git', '.dev', 'dist', '*.webp', '__pycache__'))
        if (ROOT/'.dev/lib').is_dir():      # the compiler need not be fetched again
            shutil.copytree(ROOT/'.dev/lib', copy/'.dev/lib')
        raiders = copy/'rules/raiders.clp'
        first = raiders.read_text()

        def cli(*words, fine=True):
            r = subprocess.run([sys.executable, 'dev.py', *words], cwd=copy, capture_output=True, text=True, timeout=120)
            assert (r.returncode == 0) == fine, r.stdout+r.stderr
            return r.stdout if fine else r.stderr

        # Without a workbench: Node takes the place of the page.
        assert 'raiders' in cli('set', 'raiders', 'theft', 'share', '0.5') and '(share 0.5)' in raiders.read_text()
        assert '"share": 0.605' in cli('ask', '(square (depth 0.5) (own 0))\n(skill (job gardener))')
        now = raiders.read_text()
        assert 'rules/raiders.clp' in cli('rule', '(defrule raider-steals (touch (strong 1)) => (assert (say (text 1))))', fine=False)
        assert raiders.read_text() == now, 'a wrong rule is not written'
        raiders.write_text(first)

        server = subprocess.Popen([sys.executable, 'dev.py', '--quiet', '--port', '0'], cwd=copy, stdout=subprocess.PIPE, text=True)
        try:
            printed = []

            def says(text, seconds=90):
                """Reads what dev.py prints until this appears."""
                end = time.time()+seconds
                while time.time() < end:
                    line = server.stdout.readline()
                    assert line, 'dev.py stopped:\n'+''.join(printed)
                    printed.append(line)
                    if text in line:
                        return line
                raise AssertionError(text+' did not appear in\n'+''.join(printed))
            port, token = re.search(r'http://127\.0\.0\.1:(\d+)/\?t=(\S+)', says('Play here')).groups()
            says('compiled')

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
            first_file = re.search(r'<script src="([^"]+base\.js)"', page)[1]
            assert call('GET', first_file)[0] == 200
            for path in (first_file.replace(token, 'x'), first_file.replace('goog/base.js', '../session.json'), '/live/'+token+'/../session.json'):
                assert call('GET', path)[0] in (403, 404), path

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
                        value = {'value': '300', 'out': 'printed\n'} if o['do'] == 'eval' else {'changed': ['x']}
                        answer = {'ok': False, 'error': 'oops'} if bad else {'ok': True, 'value': value}
                        call('POST', '/answer', json.dumps({'id': o.get('id'), **answer}), X_Umbra=token)
            threading.Thread(target=listen, daemon=True).start()

            def until(check, what):
                for _ in range(500):    # a busy computer compiles slowly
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

            # Code: a saved file goes into the page, a wrong one does not.
            flight = copy/'src/umbra/flight.cljs'
            code = flight.read_text()
            flight.write_text(code.replace('(-! notice dt)', '(-! notice (* 2 dt))'))
            until(lambda: heard[-1].get('changed') == ['umbra/flight.js'], 'a saved file is compiled')
            assert '(2) * dt' in (copy/'.dev/live/umbra/flight.js').read_text()
            flight.write_text(code.replace('(-! notice dt)', '(-! notice nothing)'))
            until(lambda: heard[-1]['do'] == 'trouble', 'a mistake is shown')
            assert 'flight.cljs:' in heard[-1]['text'] and 'nothing' in heard[-1]['text'], heard[-1]
            flight.write_text(code)
            until(lambda: heard[-1].get('changed') == ['umbra/flight.js'], 'and forgotten once it is gone')

            # The REPL: forms are compiled in their namespace and run in the page.
            assert cli('eval', '(set! cargo 300)') == 'printed\n300\n'
            assert 'umbra.state.cargo = (300)' in heard[-1]['text'], heard[-1]
            assert 'nowhere' in subprocess.run([sys.executable, 'dev.py', 'eval', '(nowhere)'], cwd=copy, capture_output=True, text=True).stderr
            sys.path.insert(0, str(copy))
            editor(int((copy/'.nrepl-port').read_text()), heard)
            assert ((copy/'.dev/session.json').stat().st_mode & 0o77) == 0
        finally:
            server.terminate()
            server.wait(20)
        assert not (copy/'.nrepl-port').exists()
    print('PASS workbench: numbers, rules, code, REPL, editor, undo, named sets, mistakes, closed to other pages')


if __name__ == '__main__':
    main()
