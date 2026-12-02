"""Loopback-only HTTPS routing fixture for Android co-op tests."""
import asyncio
import sys
import threading
from contextlib import asynccontextmanager
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "lobbies"))
from service import Directory, Handler


@asynccontextmanager
async def https_lobbies(gateway, tls):
    # The unmodified game's WebSocket backend and the directory share the same TLS origin.
    with ThreadingHTTPServer(("127.0.0.1", 0), Handler) as directory:
        directory.directory = Directory()
        thread = threading.Thread(target=directory.serve_forever, daemon=True)
        thread.start()
        try:
            async with await asyncio.start_server(gateway.handle, "127.0.0.1", 0, limit=8192) as relay:
                async def forward(reader, writer):
                    upstream = None
                    tasks = []
                    try:
                        line = await asyncio.wait_for(reader.readline(), 3)
                        port = directory.server_port if line.startswith(b"POST /tessel/lobbies/") else relay.sockets[0].getsockname()[1]
                        other, upstream = await asyncio.open_connection("127.0.0.1", port)
                        upstream.write(line)
                        async def copy(source, dest):
                            while data := await source.read(65536):
                                dest.write(data)
                                await dest.drain()
                        tasks = [asyncio.create_task(copy(reader, upstream)), asyncio.create_task(copy(other, writer))]
                        await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
                    except (TimeoutError, OSError):
                        pass
                    finally:
                        for task in tasks:
                            task.cancel()
                        await asyncio.gather(*tasks, return_exceptions=True)
                        if upstream:
                            upstream.close()
                        writer.close()
                async with await asyncio.start_server(forward, "127.0.0.1", 0, ssl=tls) as server:
                    yield server
        finally:
            await asyncio.to_thread(directory.shutdown)
            thread.join()
