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
        for _ in range(40):
            if not any(hub.subscribers for hub in edges):
                break
            await asyncio.sleep(.1)
        assert all(not hub.subscribers and not hub.links and not hub.seen for hub in edges)
        print('PASS ephemeral topic cleanup')


asyncio.run(run())
