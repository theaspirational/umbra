# SPDX-License-Identifier: MPL-2.0
import asyncio
import contextlib
from pathlib import Path
from relay import Hub, route


async def run():
    async with contextlib.AsyncExitStack() as stack:
        async def start(hub):
            listener = await stack.enter_async_context(hub.serve(port=0))
            return 'ws://127.0.0.1:%d/mqtt' % listener.sockets[0].getsockname()[1]
        parents = [await start(Hub()) for i in range(2)]
        assert route(b'umbra/p3/umbra/1', parents) == route(b'umbra/p3/umbra/1', parents[::-1])
        edges = [Hub(parents), Hub(parents[::-1])]
        urls = [await start(edge) for edge in edges]
        proc = await asyncio.create_subprocess_exec('node', 'node/probe.cjs', *urls,
                                                     cwd=Path(__file__).resolve().parents[1])
        assert await asyncio.wait_for(proc.wait(), 45) == 0
        proc = await asyncio.create_subprocess_exec('node', 'node/friends.cjs', *urls,
                                                     cwd=Path(__file__).resolve().parents[1])
        assert await asyncio.wait_for(proc.wait(), 45) == 0
        for _ in range(40):
            if not any(hub.subscribers for hub in edges):
                break
            await asyncio.sleep(.1)
        assert all(not hub.subscribers and not hub.links and not hub.seen for hub in edges)
        print('PASS ephemeral topic cleanup')


async def recovery():
    from keeper import Keeper
    from tempfile import TemporaryDirectory
    from relay import packet, field, publication
    with TemporaryDirectory() as folder:
        root = Path(folder)
        snapshot = root/'client.memory'
        topic = b'umbra/m1/umbra/1'
        for mode in ('write', 'restore'):
            keeper = Keeper(root/'live.db')
            hub = Hub(keeper=keeper)
            async with hub.serve(port=0) as server:
                addr = 'ws://127.0.0.1:%d/mqtt' % server.sockets[0].getsockname()[1]
                proc = await asyncio.create_subprocess_exec('node', 'node/restore.cjs', addr,
                                                           mode, str(snapshot),
                                                           cwd=Path(__file__).resolve().parents[1])
                assert await asyncio.wait_for(proc.wait(), 15) == 0
            assert not hub.subscribers and not hub.clients
            assert keeper.get(topic) == bytes([5])*512
            assert keeper.export() == snapshot.read_bytes()
            keeper.save(root/'keeper.memory')
            keeper.db.close()
        other = Keeper(root/'copy.db')
        other.load((root/'keeper.memory').read_bytes())
        other.merge(topic, bytes([2])*512)
        other.load(snapshot.read_bytes())
        assert other.get(topic) == bytes([7])*512
        assert other.get(b'umbra/m1/pelagos/1') is None
        other.db.close()
        for blob in [bytes(524), bytes([5,0,1,0,0,0,1,0,0,0,0,2])+bytes(512)]:
            try:
                publication(packet(48, field(topic)+blob))
            except ValueError:
                continue
            raise AssertionError('invalid memory accepted')
        print('PASS cold restart into a new client, SQLite, JS/Python snapshots, isolation')


def mirrors():
    from tempfile import TemporaryDirectory
    from sky import decode, encode, magic, publish, pull
    h = magic('umbra')
    local = {1: bytes([1])*512, 9999: bytes([8])*512}
    remote = {1: bytes([2])*512, 9999: bytes([8])*512}
    with TemporaryDirectory() as folder:
        root = Path(folder)
        digest = publish(h, remote, root)
        merged, count = pull(h, local, root)
        assert count == 5 and merged[1] == bytes([3])*512 and merged[9999] == local[9999]
        assert pull(h, remote, root) == (remote, 0)
        assert decode(h, encode(h, merged)) == merged
        assert pull(h, {}, root)[0] == remote
        (root/digest).write_bytes(bytes(512))
        for header in [magic('pelagos'), h]:
            try:
                pull(header, local, root)
            except ValueError:
                continue
            raise AssertionError('Invalid mirror accepted')
        assert local[1] == bytes([1])*512
        print('PASS Merkle union, matching subtrees, cold mirror, world and corruption checks')


async def vault():
    """The vault as people start it: a program of its own, stopped and started again."""
    import sys
    from tempfile import TemporaryDirectory
    root = Path(__file__).resolve().parents[1]
    game = root/'.dev/tests.html'
    if not game.is_file():
        raise ValueError('Run python3 cljs.py tests first: the vault is tested with the game')
    with TemporaryDirectory() as folder:
        for step in ([], ['again']):
            server = await asyncio.create_subprocess_exec(
                sys.executable, '-B', '-u', str(root/'node/vault.py'), '--port', '8799', '--file', folder+'/vault.db',
                stdout=asyncio.subprocess.PIPE)
            try:
                await asyncio.wait_for(server.stdout.readline(), 10)
                proc = await asyncio.create_subprocess_exec('node', 'node/vault.cjs', 'ws://127.0.0.1:8799/umbra', str(game), *step, cwd=root)
                assert await asyncio.wait_for(proc.wait(), 90) == 0
            finally:
                server.terminate()
                await server.wait()
        print('PASS a vault keeps its copies when it is started again')


if __name__ == '__main__':
    asyncio.run(vault())
    asyncio.run(run())
    asyncio.run(recovery())
    mirrors()
