#!/usr/bin/env python3
"""Verify the exact HTTP(S) URL TESSEL Build 51 uses, not just /health."""
import argparse
import asyncio
import base64
import os
import ssl
from urllib.parse import urlparse
from web_gateway import ws_frame, ws_read, accept_key
from relay import PROBE, OK, RELAY, WIRE

async def probe(url, allow_http=False):
    u=urlparse(url)
    if (u.scheme not in ("https","http") or not u.hostname or u.username or u.password or u.query or u.fragment):
        raise ValueError("Use https://HOST/tessel (or explicit private HTTP test)")
    if u.scheme=="http" and not allow_http:
        raise ValueError("Unencrypted HTTP requires --allow-http and approved private test network")
    port=u.port or (443 if u.scheme=="https" else 80)
    path=u.path or "/tessel"
    if any(c.isspace() for c in path):
        raise ValueError("Invalid path")
    host=u.hostname
    if ":" in host:
        host="["+host+"]"
    ctx=ssl.create_default_context() if u.scheme=="https" else None
    r,w=await asyncio.wait_for(asyncio.open_connection(u.hostname,port,ssl=ctx),8)
    try:
        key=base64.b64encode(os.urandom(16)).decode("ascii")
        w.write(("GET "+path+" HTTP/1.1\r\nHost: "+host+":"+str(port)+"\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: "+key+"\r\nSec-WebSocket-Version: 13\r\n\r\n").encode("ascii"))
        await w.drain()
        reply=await asyncio.wait_for(r.readuntil(b"\r\n\r\n"),8)
        lines=reply.decode("ascii").split("\r\n")
        headers={a.split(":",1)[0].strip().lower():a.split(":",1)[1].strip() for a in lines[1:] if ":" in a}
        if not lines[0].startswith("HTTP/1.1 101 ") or headers.get("sec-websocket-accept")!=accept_key(key):
            raise ValueError("WebSocket upgrade rejected: "+lines[0])
        w.write(ws_frame(bytes([PROBE,RELAY,WIRE]),mask=os.urandom(4)))
        await w.drain()
        op,body=await asyncio.wait_for(ws_read(r,False),8)
        if op!=2 or body!=bytes([OK,RELAY,WIRE]):
            raise ValueError("Relay handshake mismatch")
        print(("TLS verified" if ctx else "Unencrypted private test")+"; WebSocket; relay %d / game wire %d reachable"%(RELAY,WIRE))
    finally:
        w.close()
        await w.wait_closed()

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("url")
    p.add_argument("--allow-http",action="store_true")
    args=p.parse_args()
    asyncio.run(probe(args.url,args.allow_http))
