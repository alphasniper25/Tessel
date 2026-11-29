import asyncio
import struct
import unittest
from relay import *


class RelayTests(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        self.relay = Relay()
        self.server = await asyncio.start_server(self.relay.handle, "127.0.0.1", 0)
        self.port = self.server.sockets[0].getsockname()[1]
        self.writers = []

    async def asyncTearDown(self):
        for w in self.writers:
            w.close()
        await asyncio.gather(*(w.wait_closed() for w in self.writers), return_exceptions=True)
        self.server.close()
        await self.server.wait_closed()

    async def connection(self, data):
        r,w = await asyncio.open_connection("127.0.0.1", self.port)
        self.writers.append(w)
        await write_frame(w,data)
        return r,w

    def hello(self, op, name="Player", code=None, version=WIRE):
        data = bytes([op,RELAY,version])
        if op != PROBE:
            data += string(name) + struct.pack("!q", sum(name.encode()))
            if code is not None: data += string(code)
        return data

    async def room(self):
        hr,hw = await self.connection(self.hello(CREATE,"Host"))
        response = await read_frame(hr, 2)
        self.assertEqual(CREATED,response[0])
        code,_ = take_string(response,1)
        gr,gw = await self.connection(self.hello(JOIN,"Guest",code))
        response=await read_frame(gr,2)
        self.assertEqual(JOINED,response[0])
        peer=await read_frame(hr,2)
        self.assertEqual(PEER,peer[0])
        seat=struct.unpack_from("!I",peer,1)[0]
        return hr,hw,gr,gw,code,seat

    async def test_probe_and_version(self):
        r,w=await self.connection(self.hello(PROBE))
        self.assertEqual(bytes([OK,RELAY,WIRE]),await read_frame(r,2))
        r,w=await self.connection(self.hello(PROBE,version=35))
        self.assertEqual(ERROR,(await read_frame(r,2))[0])

    async def test_room_routes_both_directions_and_locks(self):
        hr,hw,gr,gw,code,seat=await self.room()
        await write_frame(gw,bytes([SEND])+number(0)+number(0)+b"TS"+bytes([WIRE,14]))
        self.assertEqual(bytes([DATA])+number(seat)+number(0)+b"TS"+bytes([WIRE,14]),await read_frame(hr,2))
        await write_frame(hw,bytes([LOCK]))
        self.assertEqual(bytes([LOCKED]),await read_frame(hr,2))
        await write_frame(hw,bytes([SEND])+number(seat)+number(0)+b"TS"+bytes([WIRE,2]))
        self.assertEqual(bytes([DATA])+number(0)+number(0)+b"TS"+bytes([WIRE,2]),await read_frame(gr,2))
        r,w=await self.connection(self.hello(JOIN,"Late",code))
        self.assertEqual(ERROR,(await read_frame(r,2))[0])
        await write_frame(gw,bytes([PING]))
        self.assertEqual(bytes([PONG]),await read_frame(gr,2))
        gw.close()
        self.assertEqual(ENDED,(await read_frame(hr,2))[0])

    async def test_guest_cannot_send_host_frame_or_other_target(self):
        hr,hw,gr,gw,code,seat=await self.room()
        await write_frame(gw,bytes([SEND])+number(0)+number(0)+b"TS"+bytes([WIRE,3]))
        self.assertEqual(bytes([GONE])+number(seat),await read_frame(hr,2))
        self.assertEqual(b"",await asyncio.wait_for(gr.read(),2))

    async def test_room_isolation(self):
        hr,hw,gr,gw,code,seat=await self.room()
        h2,w2=await self.connection(self.hello(CREATE,"Other"))
        self.assertEqual(CREATED,(await read_frame(h2,2))[0])
        await write_frame(gw,bytes([SEND])+number(0)+number(0)+b"TS"+bytes([WIRE,14]))
        self.assertEqual(DATA,(await read_frame(hr,2))[0])
        with self.assertRaises(asyncio.TimeoutError):
            await read_frame(h2,.1)

    async def test_acknowledgements_are_per_recipient_and_ordered(self):
        hr,hw,gr,gw,code,seat=await self.room()
        await write_frame(hw,bytes([LOCK]))
        self.assertEqual(LOCKED,(await read_frame(hr,2))[0])
        for seq in range(1,5):
            await write_frame(hw,bytes([SEND])+number(seat)+number(seq)+b"TS"+bytes([WIRE,15])+number(seq))
        for seq in range(1,5):
            self.assertEqual(bytes([DATA])+number(0)+number(seq)+b"TS"+bytes([WIRE,15])+number(seq),await read_frame(gr,2))
            await write_frame(gw,bytes([RECEIPT])+number(0)+number(seq))
            self.assertEqual(bytes([DELIVERED])+number(seat)+number(seq),await read_frame(hr,2))
        await write_frame(gw,bytes([SEND])+number(0)+number(77)+b"TS"+bytes([WIRE,4]))
        self.assertEqual(DATA,(await read_frame(hr,2))[0])
        await write_frame(hw,bytes([RECEIPT])+number(seat)+number(77))
        self.assertEqual(bytes([DELIVERED])+number(0)+number(77),await read_frame(gr,2))

    async def test_graceful_save_message_precedes_room_end(self):
        hr,hw,gr,gw,code,seat=await self.room()
        await write_frame(hw,bytes([LOCK]))
        self.assertEqual(LOCKED,(await read_frame(hr,2))[0])
        note=b"TS"+bytes([WIRE,11])+bytes([5])
        await write_frame(hw,bytes([SEND])+number(seat)+number(0)+note)
        await write_frame(hw,bytes([LEAVE]))
        self.assertEqual(bytes([DATA])+number(0)+number(0)+note,await read_frame(gr,2))
        self.assertEqual(ENDED,(await read_frame(gr,2))[0])

    async def test_duplicate_install_rejected(self):
        hr,hw,gr,gw,code,seat=await self.room()
        r,w=await self.connection(self.hello(JOIN,"Guest",code))
        msg=await read_frame(r,2)
        self.assertEqual(ERROR,msg[0])
        self.assertIn("already",take_string(msg,1)[0])

    async def test_excess_unacked_window_ends_locked_room(self):
        hr,hw,gr,gw,code,seat=await self.room()
        await write_frame(hw,bytes([LOCK]))
        self.assertEqual(LOCKED,(await read_frame(hr,2))[0])
        for seq in range(1,6):
            await write_frame(hw,bytes([SEND])+number(seat)+number(seq)+b"TS"+bytes([WIRE,15]))
        for seq in range(1,5):
            self.assertEqual(DATA,(await read_frame(gr,2))[0])
        self.assertEqual(ENDED,(await read_frame(gr,2))[0])

    async def test_missing_room_and_oversize(self):
        r,w=await self.connection(self.hello(JOIN,"Guest","AAAAAA"))
        self.assertEqual(ERROR,(await read_frame(r,2))[0])
        r,w=await asyncio.open_connection("127.0.0.1",self.port)
        self.writers.append(w)
        w.write(number(MAX_FRAME+1));await w.drain()
        self.assertEqual(ERROR,(await read_frame(r,2))[0])


if __name__ == "__main__":
    unittest.main()
