#!/usr/bin/env python3
import asyncio
import ssl
import sys
from urllib.parse import urlparse
from relay import read_frame, write_frame, PROBE, OK, RELAY, WIRE

async def main():
    u=urlparse(sys.argv[1])
    if u.scheme != "tls" or not u.hostname or u.username or u.password or u.path not in ("","/"):
        raise SystemExit("Usage: python3 probe.py tls://HOSTNAME:8765")
    r,w=await asyncio.wait_for(asyncio.open_connection(u.hostname,u.port or 8765,ssl=ssl.create_default_context()),8)
    try:
        await write_frame(w,bytes([PROBE,RELAY,WIRE]))
        data=await read_frame(r,5)
        if data != bytes([OK,RELAY,WIRE]): raise SystemExit("Version/relay check failed")
        print("TLS verified; relay 2 / game wire 36 reachable")
    finally:
        w.close(); await w.wait_closed()

if __name__=="__main__":
    asyncio.run(main())
