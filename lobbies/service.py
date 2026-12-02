"""Ephemeral beta room directory, behind the existing TESSEL HTTPS origin."""
import hashlib
import hmac
import json
import re
import secrets
import time
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from threading import Lock


class Problem(Exception):
    def __init__(self, status, message):
        super().__init__(message)
        self.status = status


class Directory:
    def __init__(self, clock=time.monotonic):
        self.clock = clock
        self.rooms = {}
        self.attempts = {}
        self.lock = Lock()
        self.key = secrets.token_bytes(32)

    def proof(self, room_id, value):
        return hmac.digest(self.key, (room_id + ":" + value).encode(), hashlib.sha256)

    def handle(self, action, body, client):
        with self.lock:
            now = self.clock()
            self.rooms = {k:v for k,v in self.rooms.items() if v["expires"] > now}
            self.attempts = {k:v for k,v in self.attempts.items() if v[1] > now}
            if action == "browse":
                return {"rooms":[{k:r[k] for k in ("id","name","host","private","seats","limit")}
                                 for r in self.rooms.values() if r["seats"] < r["limit"]]}
            room_id = body.get("id")
            if not isinstance(room_id,str) or not re.fullmatch("[a-f0-9]{32}",room_id):
                raise Problem(400,"Invalid lobby ID")
            room = self.rooms.get(room_id)
            if action == "enter":
                if not room or room["seats"] >= room["limit"]:
                    raise Problem(404,"Room closed or full")
                if room["private"]:
                    bucket = (client,room_id)
                    count,until = self.attempts.get(bucket,(0,now+60))
                    if count >= 5:
                        raise Problem(429,"Too many attempts. Try again in a minute.")
                    pin = body.get("pin","")
                    if not isinstance(pin,str) or not re.fullmatch("[0-9]{6}",pin) or not hmac.compare_digest(self.proof(room_id,pin),room["proof"]):
                        self.attempts[bucket] = (count+1,until)
                        raise Problem(403,"Incorrect six-digit code")
                    self.attempts.pop(bucket,None)
                return {"invite":room["invite"]}
            if action not in ("publish","withdraw"):
                raise Problem(404,"Unknown route")
            lease = body.get("lease")
            if not isinstance(lease,str) or not re.fullmatch("[a-f0-9]{32}",lease):
                raise Problem(400,"Invalid host lease")
            token = self.proof(room_id,lease)
            if room and not hmac.compare_digest(room["token"],token):
                raise Problem(403,"Invalid host lease")
            if action == "withdraw":
                self.rooms.pop(room_id,None)
                return {"ok":True}
            invite,lock_room = body.get("invite"),body.get("private")
            pin = body.get("pin","")
            seats,limit = body.get("seats"),body.get("limit")
            name,host = body.get("name"),body.get("host")
            if (not isinstance(invite,str) or not re.fullmatch("[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}",invite)
                    or type(lock_room) is not bool or not isinstance(pin,str)
                    or (lock_room and not re.fullmatch("[0-9]{6}",pin)) or (not lock_room and pin)
                    or not all(isinstance(s,str) and 0 < len(s) <= 48 and s.isprintable() for s in (name,host))
                    or type(seats) is not int or type(limit) is not int or not 1<=seats<=limit<=8):
                raise Problem(400,"Invalid listing")
            if len(self.rooms)>=128 and not room:
                raise Problem(503,"Directory full")
            self.rooms[room_id] = dict(id=room_id, name=name, host=host, seats=seats, limit=limit, private=lock_room,
                                       invite=invite, token=token, proof=self.proof(room_id,pin), expires=now+45)
            return {"ok":True}


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        try:
            prefix="/tessel/lobbies/"
            if self.path not in {prefix+name for name in ("browse","publish","enter","withdraw")}:
                raise Problem(404,"Unknown route")
            n=int(self.headers.get("Content-Length","0"))
            if not 0<n<=2048:
                raise Problem(413,"Invalid request size")
            body=json.loads(self.rfile.read(n))
            if not isinstance(body,dict):
                raise Problem(400,"Expected an object")
            # This listener is loopback-only. The proxy replaces this header with the peer IP.
            client=self.headers.get("X-Real-IP",self.client_address[0])
            result=self.server.directory.handle(self.path.rsplit("/",1)[1],body,client)
            status=200
        except Problem as exc:
            status,result=exc.status,{"error":str(exc)}
        except (ValueError,UnicodeError):
            status,result=400,{"error":"Invalid request"}
        data=json.dumps(result).encode()
        self.send_response(status,HTTPStatus(status).phrase)
        self.send_header("Content-Type","application/json")
        self.send_header("Cache-Control","no-store")
        self.send_header("Content-Length",str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, fmt, *args):
        pass


if __name__=="__main__":
    server=ThreadingHTTPServer(("127.0.0.1",8873),Handler)
    server.directory=Directory()
    server.serve_forever()
