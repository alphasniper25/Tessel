import concurrent.futures
import json
import threading
import unittest
from http.client import HTTPConnection
from http.server import ThreadingHTTPServer
from service import Directory, Handler, Problem


class RoomsTest(unittest.TestCase):
    def setUp(self):
        self.now = 100
        self.rooms = Directory(lambda: self.now)
        self.private = dict(id="1"*32, lease="2"*32, invite="WXYZ34", private=True,
                            pin="001927", name="Stage 41", host="Grega", seats=1, limit=8)
        self.public = dict(self.private, id="3"*32, lease="4"*32, invite="ABC234",
                           name="Weekend", private=False, pin="")

    def request(self, action, body, client="beta"):
        return self.rooms.handle(action, body, client)

    def rejected(self, status, action, body, client="beta"):
        with self.assertRaises(Problem) as e:
            self.request(action, body, client)
        self.assertEqual(status, e.exception.status)

    def test_both_listed_without_admission_credentials(self):
        for row in (self.private,self.public):
            self.request("publish", row)
        listings = self.request("browse",{})["rooms"]
        self.assertEqual({"Stage 41","Weekend"},{r["name"] for r in listings})
        for row in listings:
            self.assertEqual({"id","name","host","seats","limit","private"},set(row))
        encoded = json.dumps(listings)
        for value in (self.private["invite"], self.private["pin"], self.private["lease"], self.public["invite"]):
            self.assertNotIn(value, encoded)
        self.assertEqual("ABC234",self.request("enter",{"id":self.public["id"]})["invite"])
        for pin in ("","123456","01927",1927,"００１９２７"):
            self.rejected(403,"enter",dict(id=self.private["id"],pin=pin),client=str(pin))
        self.assertEqual("WXYZ34",self.request("enter",dict(id=self.private["id"],pin="001927"))["invite"])

    def test_pin_rate_limit_is_per_room_and_client_and_expires(self):
        self.request("publish",self.private)
        wrong=dict(id=self.private["id"],pin="001928")
        for _ in range(5): self.rejected(403,"enter",wrong)
        self.rejected(429,"enter",self.private)
        self.assertEqual("WXYZ34",self.request("enter",self.private,"another")["invite"])
        self.now+=32
        self.request("publish",self.private)
        self.now+=29
        self.assertEqual("WXYZ34",self.request("enter",self.private)["invite"])

    def test_renew_full_leave_expire(self):
        self.request("publish",self.private)
        self.now+=34
        self.request("publish",dict(self.private,seats=8))
        self.assertEqual([],self.request("browse",{})["rooms"])
        self.rejected(404,"enter",self.private)
        self.now+=30
        self.request("publish",dict(self.private,seats=4))
        self.assertEqual(4,self.request("browse",{})["rooms"][0]["seats"])
        self.request("withdraw",self.private)
        self.assertEqual([],self.request("browse",{})["rooms"])
        self.request("publish",self.public)
        self.now+=46
        self.rejected(404,"enter",self.public)

    def test_wrong_owner_cannot_update_or_withdraw(self):
        self.request("publish",self.private)
        other=dict(self.private,lease=self.public["lease"],private=False,pin="")
        for action in ("publish","withdraw"): self.rejected(403,action,other)
        self.rejected(403,"enter",dict(id=self.private["id"]))
        self.assertEqual(1,len(self.request("browse",{})["rooms"]))

    def test_simultaneous_updates_remain_atomic(self):
        with concurrent.futures.ThreadPoolExecutor(8) as pool:
            list(pool.map(lambda n:self.request("publish",dict(self.public,seats=n%7+1)),range(50)))
        self.assertEqual(1,len(self.request("browse",{})["rooms"]))
        self.assertEqual("ABC234",self.request("enter",self.public)["invite"])

    def test_rejects_malformed_listings(self):
        for changes in (dict(seats=True),dict(limit=9),dict(id=""),dict(pin="abc123"),dict(name="broken\nrow"),
                        dict(private=False),dict(invite="001927")):
            self.rejected(400,"publish",dict(self.private,**changes))

    def test_http_routes_match_proxy_contract(self):
        with ThreadingHTTPServer(("127.0.0.1",0),Handler) as server:
            server.directory=self.rooms
            thread=threading.Thread(target=server.serve_forever,daemon=True)
            thread.start()
            try:
                def post(path,body):
                    conn=HTTPConnection("127.0.0.1",server.server_port,timeout=2)
                    try:
                        conn.request("POST",path,body=json.dumps(body),headers={"Content-Type":"application/json"})
                        reply=conn.getresponse()
                        return reply.status,json.loads(reply.read())
                    finally: conn.close()
                prefix="/tessel/lobbies/"
                self.assertEqual(200,post(prefix+"publish",self.private)[0])
                self.assertEqual(self.private["name"],post(prefix+"browse",{})[1]["rooms"][0]["name"])
                self.assertEqual(403,post(prefix+"enter",dict(id=self.private["id"]))[0])
                self.assertEqual(self.private["invite"],post(prefix+"enter",self.private)[1]["invite"])
                self.assertEqual(404,post("/tessel/health",{})[0])
                self.assertEqual(400,post(prefix+"enter",[])[0])
            finally:
                server.shutdown()
                thread.join()


if __name__=="__main__":
    unittest.main()
