# SPDX-License-Identifier: MPL-2.0
"""Compiles the game from src/ into client/umbra.js and universe.html.

  python3 cljs.py           after a change in src/
  python3 cljs.py tests     the build that the tests look into, .dev/tests.html

It needs Java 11 or newer, and the network once.

The seven libraries below come from Maven Central and are checked by hash. They
are tools: nothing of the REPL or the compiler gets into the game.
"""
import concurrent.futures
import hashlib
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

import build

ROOT = build.ROOT
WORK = ROOT/'.dev'
CENTRAL = 'https://repo1.maven.org/maven2/'
JARS = {
    'org/clojure/clojure/1.12.8/clojure-1.12.8.jar':
        '7fbd2337e34ac57cb501d1b2238ca2544535e2cd62de271d3800f8d2afcfffb7',
    'org/clojure/clojurescript/1.12.145/clojurescript-1.12.145.jar':
        'cc8795a3f7a0238d4a7b69413b969cb12ed8ccb7a9991e9e06d107743f8d55e7',
    'com/google/javascript/closure-compiler/v20250820/closure-compiler-v20250820.jar':
        '171d24354ffe7dcd378fe4dfb30e4673859391f4da11a70ba04fdac0dd4d82d2',
    'org/clojure/core.specs.alpha/0.4.74/core.specs.alpha-0.4.74.jar':
        'eb73ac08cf49ba840c88ba67beef11336ca554333d9408808d78946e0feb9ddb',
    'org/clojure/google-closure-library/0.0-20250515-f04e4c0e/google-closure-library-0.0-20250515-f04e4c0e.jar':
        '451cc32a6897448c925a9c72338a7a573a874bd3da0b385eda87e81c060d7e1a',
    'org/clojure/google-closure-library-third-party/0.0-20250515-f04e4c0e/google-closure-library-third-party-0.0-20250515-f04e4c0e.jar':
        '499a8b5ee6ffc63632bde745a98023967a7a66ccb6ad76411121fb2745d8d3a3',
    'org/clojure/spec.alpha/0.5.238/spec.alpha-0.5.238.jar':
        '94cd99b6ea639641f37af4860a643b6ed399ee5a8be5d717cff0b663c8d75077',
}


def fetch(path, digest):
    """One library, from this computer or from Maven Central."""
    target = WORK/'lib'/path.rpartition('/')[2]
    own = Path.home()/'.m2/repository'/path
    for known in (target, own):
        if known.is_file() and hashlib.sha256(known.read_bytes()).hexdigest() == digest:
            return known
    for wait in (2, 5, 10, 20, 40, None):
        try:
            with urllib.request.urlopen(CENTRAL+path, timeout=60) as answer:
                data = answer.read()
            break
        except urllib.error.HTTPError as error:
            if error.code not in (429, 503) or wait is None:
                raise ValueError(f'{path}: {error}') from None
        except OSError as error:
            if wait is None:
                raise ValueError(f'{path}: {error}') from None
        time.sleep(wait)
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(path+' is not the expected file')
    target.parent.mkdir(parents=True, exist_ok=True)
    part = target.with_suffix(f'.{os.getpid()}')
    part.write_bytes(data)
    part.replace(target)
    return target


def libraries():
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        return [str(jar) for jar in pool.map(fetch, JARS, JARS.values())]


def java():
    """The start of a command that runs Java."""
    places = [os.environ.get('JAVA_HOME'), '/opt/homebrew/opt/openjdk', '/usr/local/opt/openjdk']
    for name in [str(Path(home)/'bin/java') for home in places if home]+['java']:
        # macOS has a java command that only says where to get one.
        if shutil.which(name):
            told = subprocess.run([name, '-version'], capture_output=True, text=True)
            version = re.search(r'version "(\d+)', told.stderr)
            if version and int(version[1]) >= 11:
                # A library in the compiler does what newer versions complain about.
                quiet = ['--sun-misc-unsafe-memory-access=allow'] if int(version[1]) > 22 else []
                return [name, *quiet]
    raise ValueError('The game is compiled with Java 11 or newer. On a Mac: brew install openjdk')


def command(*args, dirs=('src', 'dev')):
    """The command line of a Clojure program with these source folders."""
    return [*java(), '-XX:+UseSerialGC', '-Xss4m', '-cp', os.pathsep.join([*dirs, *libraries()]), 'clojure.main', *args]


def compiled(target, fresh=True):
    """The compiled game ('game') or the build the tests look into ('tests')."""
    out = WORK/'compiled'/target
    if fresh:
        shutil.rmtree(out, ignore_errors=True)  # so that every build starts the same
    result = WORK/(target+'.js')
    run = subprocess.run(command('-m', 'umbra.build', target, str(out), str(result),
                                 dirs=('src', 'dev', 'tests')), cwd=ROOT, capture_output=True, text=True)
    noise = [line for line in run.stderr.splitlines() if line and not line.startswith('Picked up JAVA')]
    if run.returncode or any(line.startswith('WARNING - ') for line in noise):
        raise ValueError('\n'.join(noise[:60]))
    return result.read_text(encoding='utf-8')


def live():
    """The game as many small files, for the workbench. Only what changed is compiled."""
    done = WORK/'live.done'
    newest = max(f.stat().st_mtime for d in ('src', 'dev') for f in (ROOT/d).rglob('*.clj*'))
    if done.is_file() and done.stat().st_mtime > newest:
        return
    run = subprocess.run(command('-m', 'umbra.build', 'live', str(WORK/'live'), '-'), cwd=ROOT, capture_output=True, text=True)
    if run.returncode:
        raise ValueError(run.stderr[-3000:])
    done.touch()


if __name__ == '__main__':
    if sys.argv[1:] == ['tests']:
        code = compiled('tests')
        (WORK/'tests.html').write_text(build.render(code=code), encoding='utf-8')
    else:
        (ROOT/'client/umbra.js').write_text(compiled('game'), encoding='utf-8')
        build.main()
