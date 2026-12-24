# SPDX-License-Identifier: MPL-2.0
"""Rebuild clips.wasm from the original CLIPS source and compare it byte for byte.

The game itself needs none of this: clips.wasm is in the repository. This script
downloads two archives, checks their hashes, compiles and compares. Linux x86-64.
"""
import argparse
import hashlib
import subprocess
import tarfile
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
CLIPS = ('https://sourceforge.net/projects/clipsrules/files/CLIPS/6.4.2/clips_core_source_642.tar.gz/download',
         '608a1eb2fc6e9caff30d63d684095f0bca7108f2294d21ee6f5617427c10455a')
SDK = ('https://github.com/WebAssembly/wasi-sdk/releases/download/wasi-sdk-25/wasi-sdk-25.0-x86_64-linux.tar.gz',
       '52640dde13599bf127a95499e61d6d640256119456d1af8897ab6725bcf3d89c')
# Left out: objects, generic functions, binary files, the C exporter and the profiler. The rules use none of them.
OFF = ['OBJECT_SYSTEM', 'DEFGENERIC_CONSTRUCT', 'BLOAD_AND_BSAVE', 'BLOAD_INSTANCES', 'BSAVE_INSTANCES',
       'CONSTRUCT_COMPILER', 'PROFILING_FUNCTIONS']
FLAGS = ['--target=wasm32-wasip1', '-Oz', '-std=c17', '-DGENERIC=1', *(f'-D{x}=0' for x in OFF),
         '-ffunction-sections', '-fdata-sections', '-fno-builtin-printf', '-isystem', 'include']
LINK = ['--target=wasm32-wasip1', '-Oz', '-mexec-model=reactor',
        '-Wl,--gc-sections,--strip-all,--stack-first,-z,stack-size=262144,--export=__stack_pointer']


def fetch(url, digest, work):
    archive = work/(digest[:12]+'.tar.gz')
    if not archive.is_file():
        with urllib.request.urlopen(url, timeout=120) as r:
            archive.write_bytes(r.read())
    if hashlib.sha256(archive.read_bytes()).hexdigest() != digest:
        archive.unlink()
        raise SystemExit('Unexpected contents: '+url)
    out = work/digest[:12]
    if not out.is_dir():
        with tarfile.open(archive) as t:
            t.extractall(out)
    root, = out.iterdir()
    return root


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('work', type=Path, help='Folder for the downloads and object files')
    p.add_argument('--write', action='store_true', help='Replace clips.wasm instead of comparing')
    o = p.parse_args()
    o.work = o.work.resolve()
    o.work.mkdir(parents=True, exist_ok=True)
    source, sdk = fetch(*CLIPS, o.work)/'core', fetch(*SDK, o.work)
    objects = o.work/'objects'
    objects.mkdir(exist_ok=True)

    def compile(f):
        # clips.c is ours: it stands in for main.c, and for factfile.c, which only reads and writes files.
        extra = ['-Wall', '-Wextra', '-I', source] if f.parent == HERE else ['-w']
        subprocess.run([sdk/'bin/clang', *FLAGS, *extra, '-c', f, '-o', objects/(f.stem+'.o')], check=True, cwd=HERE)
    files = sorted(f for f in source.glob('*.c') if f.name not in ('main.c', 'factfile.c'))+[HERE/'clips.c']
    with ThreadPoolExecutor() as pool:
        list(pool.map(compile, files))
    made = o.work/'clips.wasm'
    subprocess.run([sdk/'bin/clang', *LINK, *(objects/(f.stem+'.o') for f in files), '-o', made], check=True)
    new, old = made.read_bytes(), HERE/'clips.wasm'
    print(len(new), 'bytes, SHA-256', hashlib.sha256(new).hexdigest())
    if o.write:
        old.write_bytes(new)
    elif old.read_bytes() != new:
        raise SystemExit('clips.wasm in the repository differs from this build')
    else:
        print('Identical to clips.wasm in the repository')


if __name__ == '__main__':
    main()
