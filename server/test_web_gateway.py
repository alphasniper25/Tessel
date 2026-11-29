import asyncio
import base64
import os
import struct
import unittest
from web_gateway import Gateway, accept_key, ws_frame, ws_read
from relay import *


class WebGatewayTest(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        self.g = Gateway()
        await self.g.start_backend()
        self.server = await asyncio.start_server(self.g.handle, "127.0.0.1", 0, limit=8192)
        self.port = self.server.sockets[0].getsockname()[1]
        self.writers = []

    async def asyncTearDown(self):
        for w in self.writers:
            w.close()
        await asyncio.gather(*(w.wait_closed() for w in self.writers), return_exceptions=True)
        self.server.close()
        await self.server.wait_closed()
        await self.g.stop()

    async def connect(self, path="/tessel"):
        r,w = await asyncio.open_connection("127.0.0.1",self.port)
        self.writers.append(w)
        key = base64.b64encode(os.urandom(16)).decode()
        w.write(("GET "+path+" HTTP/1.1\r\nHost: localhost\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: "+key+"\r\nSec-WebSocket-Version: 13\r\n\r\n").encode())
        await w.drain()
        reply = await asyncio.wait_for(r.readuntil(b"\r\n\r\n"),2)
        if path=="/tessel":
            self.assertIn(b"101 Switching Protocols",reply)
            self.assertIn(accept_key(key).encode(),reply)
        else:
            self.assertIn(b"404 Not Found",reply)
        return r,w

    async def send(self,w,data,opcode=2):
        w.write(ws_frame(data,opcode,os.urandom(4)))
        await w.drain()

    async def receive(self,r):
        op,data=await asyncio.wait_for(ws_read(r,False),2)
        self.assertEqual(2,op)
        return data

    async def test_probe_and_route(self):
        r,w=await self.connect()
        await self.send(w,bytes([PROBE,RELAY,WIRE]))
        self.assertEqual(bytes([OK,RELAY,WIRE]),await self.receive(r))
        await self.connect("/wrong")

    async def test_create_join_binary_relay_and_receipts(self):
        hr,hw=await self.connect()
        await self.send(hw,bytes([CREATE,RELAY,WIRE])+string("Host")+struct.pack("!q",1))
        reply=await self.receive(hr)
        self.assertEqual(CREATED,reply[0])
        code,_=take_string(reply,1)
        gr,gw=await self.connect()
        await self.send(gw,bytes([JOIN,RELAY,WIRE])+string("Guest")+struct.pack("!q",2)+string(code))
        self.assertEqual(JOINED,(await self.receive(gr))[0])
        peer=await self.receive(hr)
        seat=struct.unpack_from("!I",peer,1)[0]
        await self.send(hw,bytes([LOCK]))
        self.assertEqual(LOCKED,(await self.receive(hr))[0])
        data=b"TS"+bytes([WIRE,15])+b"x"*4096
        await self.send(hw,bytes([SEND])+number(seat)+number(1)+data)
        self.assertEqual(bytes([DATA])+number(0)+number(1)+data,await self.receive(gr))
        await self.send(gw,bytes([RECEIPT])+number(0)+number(1))
        self.assertEqual(bytes([DELIVERED])+number(seat)+number(1),await self.receive(hr))
        await self.send(gw,b"ping",9)
        self.assertEqual((10,b"ping"),await asyncio.wait_for(ws_read(gr,False),2))

    async def test_unmasked_client_rejected(self):
        r,w=await self.connect()
        w.write(ws_frame(bytes([PROBE,RELAY,WIRE])))
        await w.drain()
        self.assertEqual(b"",await asyncio.wait_for(r.read(),2))


if __name__=="__main__":
    unittest.main()
