"""TESSEL staging account service. Run behind TLS with the loopback-only launcher."""
import purchases
import subscriptions
import hashlib
import hmac
import json
import os
import re
import secrets
import sqlite3
import time
from contextlib import closing
from http import HTTPStatus

CODE = re.compile(r"[A-Z0-9][A-Z0-9_-]{3,19}\Z")
SESSION_TTL = 12 * 3600
SCHEMA = """
CREATE TABLE IF NOT EXISTS account(id TEXT PRIMARY KEY, sub TEXT UNIQUE NOT NULL,
 code TEXT NOT NULL UNIQUE, visible INTEGER NOT NULL DEFAULT 0, last_seen INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS session(token TEXT PRIMARY KEY, account TEXT REFERENCES account ON DELETE CASCADE, expires INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS session_owner ON session(account);
CREATE TABLE IF NOT EXISTS challenge(nonce TEXT PRIMARY KEY, expires INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS public_room(code TEXT PRIMARY KEY, lease TEXT NOT NULL, seats INTEGER NOT NULL, expires INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS budget(bucket TEXT PRIMARY KEY, count INTEGER NOT NULL, minute INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS relation(a TEXT REFERENCES account ON DELETE CASCADE,b TEXT REFERENCES account ON DELETE CASCADE,
 sender TEXT NOT NULL, accepted INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(a,b),CHECK(a<b));
CREATE TABLE IF NOT EXISTS block(owner TEXT REFERENCES account ON DELETE CASCADE,peer TEXT REFERENCES account ON DELETE CASCADE,PRIMARY KEY(owner,peer));
"""

def digest(value):
    return hashlib.sha256(value.encode()).hexdigest()

class Problem(Exception):
    def __init__(self,status,message):
        self.status=status
        super().__init__(message)

def google_claims(token,audience):
    from google.oauth2.id_token import verify_oauth2_token
    from google.auth.transport.requests import Request
    try:
        return verify_oauth2_token(token,Request(),audience)
    except ValueError as exc:
        raise Problem(401,"Google verification failed") from exc
    except Exception as exc:
        raise Problem(503,"Google verification unavailable") from exc

class Accounts:
    def __init__(self,path,audience,verify=google_claims,clock=time.time,play_package="",play_lookup=purchases.lookup,premium=False):
        if not audience: raise ValueError("Server OAuth audience is required")
        self.premium=premium
        self.play_package,self.play_lookup=play_package,play_lookup
        self.path,self.audience,self.verify,self.clock=path,audience,verify,clock
        with closing(self.connect()) as db:
            db.execute("PRAGMA journal_mode=WAL")
            version=db.execute("PRAGMA user_version").fetchone()[0]
            if version not in (0,1): raise ValueError("Unknown accounts schema")
            db.executescript("BEGIN IMMEDIATE;"+SCHEMA+purchases.SCHEMA+"PRAGMA user_version=1;COMMIT;")

    def connect(self):
        db=sqlite3.connect(self.path,timeout=5,isolation_level=None)
        db.execute("PRAGMA foreign_keys=ON")
        return db

    def throttle(self,key,limit):
        now=int(self.clock())//60
        with closing(self.connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            db.execute("DELETE FROM budget WHERE minute<?",(now-1,))
            bucket=digest(key)
            db.execute("""INSERT INTO budget VALUES(?,1,?) ON CONFLICT(bucket) DO UPDATE SET
                count=CASE WHEN minute=excluded.minute THEN count+1 ELSE 1 END,minute=excluded.minute""",(bucket,now))
            count=db.execute("SELECT count FROM budget WHERE bucket=?",(bucket,)).fetchone()[0]
            db.commit()
        if count>limit: raise Problem(429,"Try again in a minute")

    def process(self,action,body,bearer="",address="local"):
        now=int(self.clock())
        if action in ("rooms","publish","withdraw"):
            self.throttle("directory:"+address,120)
            with closing(self.connect()) as db:
                db.execute("BEGIN IMMEDIATE")
                db.execute("DELETE FROM public_room WHERE expires<=?",(now,))
                if action=="rooms":
                    rooms=[{"code":code,"seats":seats} for code,seats in
                           db.execute("SELECT code,seats FROM public_room WHERE seats<8 ORDER BY expires DESC,code LIMIT 100")]
                    db.commit()
                    return {"rooms":rooms}
                code,lease=body.get("code"),body.get("lease")
                if not isinstance(code,str) or not re.fullmatch(r"[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}",code):
                    raise Problem(400,"Invalid room")
                if not isinstance(lease,str) or not re.fullmatch(r"[a-f0-9]{32}",lease):
                    raise Problem(400,"Invalid lease")
                row=db.execute("SELECT lease FROM public_room WHERE code=?",(code,)).fetchone()
                if row and not hmac.compare_digest(row[0],digest(lease)):
                    raise Problem(409,"Room already listed")
                if action=="withdraw":
                    db.execute("DELETE FROM public_room WHERE code=?",(code,))
                else:
                    seats=body.get("seats")
                    if type(seats) is not int or not 1<=seats<=8:raise Problem(400,"Invalid party size")
                    if not row and db.execute("SELECT COUNT(*) FROM public_room").fetchone()[0]>=512:
                        raise Problem(503,"Directory full")
                    db.execute("INSERT OR REPLACE INTO public_room VALUES(?,?,?,?)",(code,digest(lease),seats,now+60))
                db.commit()
                return {"ok":True}
        if action=="subscription":
            self.throttle("subscription:"+address,60)
            return subscriptions.verify(body,self.play_package,self.premium,self.clock(),Problem)
        if action=="purchase":
            self.throttle("purchase:"+address,90)
            return purchases.process(self.connect,body,self.play_package,self.play_lookup,Problem)
        if action in ("challenge","exchange"):
            self.throttle("auth:"+address,25)
        claims=None
        if action=="exchange":
            token=body.get("token","");nonce=body.get("nonce","")
            if not isinstance(token,str) or not isinstance(nonce,str) or not 16<=len(nonce)<=90 or len(token)>10000:
                raise Problem(400,"Invalid exchange")
            claims=self.verify(token,self.audience)
            if (claims.get("iss") not in ("accounts.google.com","https://accounts.google.com")
                or claims.get("aud")!=self.audience or not isinstance(claims.get("exp"),(int,float))
                or claims["exp"]<=now or not isinstance(claims.get("sub"),str) or not 1<=len(claims["sub"])<=255
                or not isinstance(claims.get("nonce"),str) or not hmac.compare_digest(claims["nonce"],nonce)):
                raise Problem(401,"Invalid Google claims")
        with closing(self.connect()) as db:
            if action not in ("challenge","exchange"):
                row=db.execute("SELECT account FROM session WHERE token=? AND expires>?",(digest(bearer),now)).fetchone()
                if not row: raise Problem(401,"Sign in again")
                self.throttle("user:"+row[0],90)
                if action in ("lookup","request"):self.throttle("search:"+row[0],12)
            db.execute("BEGIN IMMEDIATE")
            db.execute("DELETE FROM challenge WHERE expires<=?",(now,))
            db.execute("DELETE FROM session WHERE expires<=?",(now,))
            if action=="challenge":
                nonce=secrets.token_urlsafe(32)
                db.execute("INSERT INTO challenge VALUES(?,?)",(digest(nonce),now+300))
                result={"nonce":nonce}
            elif action=="exchange":
                if not db.execute("DELETE FROM challenge WHERE nonce=? AND expires>?",(digest(nonce),now)).rowcount:
                    raise Problem(401,"Challenge expired or used")
                row=db.execute("SELECT id,code FROM account WHERE sub=?",(claims["sub"],)).fetchone()
                if not row:
                    row=(secrets.token_hex(16),"T-"+secrets.token_hex(8).upper())
                    db.execute("INSERT INTO account(id,sub,code) VALUES(?,?,?)",(row[0],claims["sub"],row[1]))
                session=secrets.token_urlsafe(32)
                db.execute("DELETE FROM session WHERE account=? AND token NOT IN (SELECT token FROM session WHERE account=? ORDER BY expires DESC LIMIT 4)",(row[0],row[0]))
                db.execute("INSERT INTO session VALUES(?,?,?)",(digest(session),row[0],now+SESSION_TTL))
                result={"session":session,"code":row[1],"expires":now+SESSION_TTL}
            else:
                row=db.execute("SELECT account FROM session WHERE token=? AND expires>?",(digest(bearer),now)).fetchone()
                if not row: raise Problem(401,"Sign in again")
                me=row[0]
                result=self.social(db,me,action,body,now,bearer)
            db.commit()
            return result

    def social(self,db,me,action,body,now,bearer):
        if action=="logout":
            db.execute("DELETE FROM session WHERE token=?",(digest(bearer),))
        elif action=="delete":
            if body.get("confirm")!="DELETE":raise Problem(400,"Confirm account deletion")
            db.execute("DELETE FROM account WHERE id=?",(me,))
        elif action=="presence":
            visible=body.get("visible")
            if type(visible) is not bool:raise Problem(400,"Choose presence visibility")
            db.execute("UPDATE account SET visible=?,last_seen=? WHERE id=?",(visible,now,me))
        elif action=="list":
            db.execute("UPDATE account SET last_seen=? WHERE id=?",(now,me))
            code,visible=db.execute("SELECT code,visible FROM account WHERE id=?",(me,)).fetchone()
            contacts=[]
            for peer,sender,accepted,online,last in db.execute("""SELECT u.code,r.sender,r.accepted,u.visible,u.last_seen FROM relation r
                    JOIN account u ON u.id=CASE WHEN r.a=? THEN r.b ELSE r.a END WHERE r.a=? OR r.b=? ORDER BY u.code""",(me,me,me)):
                contacts.append({"code":peer,"state":"friend" if accepted else "outgoing" if sender==me else "incoming",
                    "online":bool(accepted and online and last>now-90)})
            return {"code":code,"visible":bool(visible),"contacts":contacts}
        else:
            code=body.get("code")
            if not isinstance(code,str) or not CODE.fullmatch(code.upper()):raise Problem(400,"Use a 4–20 character friend code")
            code=code.upper()
            if action=="code":
                try:db.execute("UPDATE account SET code=? WHERE id=?",(code,me))
                except sqlite3.IntegrityError:raise Problem(409,"Code unavailable")
                return {"code":code}
            row=db.execute("SELECT id FROM account WHERE code=?",(code,)).fetchone()
            if not row or row[0]==me:raise Problem(404,"Player unavailable")
            peer=row[0];pair=tuple(sorted((me,peer)))
            blocked=db.execute("SELECT 1 FROM block WHERE (owner=? AND peer=?) OR (owner=? AND peer=?)",(me,peer,peer,me)).fetchone()
            if blocked and action!="block":raise Problem(404,"Player unavailable")
            relation=db.execute("SELECT sender,accepted FROM relation WHERE a=? AND b=?",pair).fetchone()
            if action=="lookup":return {"code":code}
            if action=="block":
                if not blocked and db.execute("SELECT COUNT(*) FROM block WHERE owner=?",(me,)).fetchone()[0]>=256:raise Problem(409,"Block list full")
                db.execute("INSERT OR IGNORE INTO block VALUES(?,?)",(me,peer))
                db.execute("DELETE FROM relation WHERE a=? AND b=?",pair)
            elif action=="request":
                if not relation:
                    for owner in pair:
                        if db.execute("SELECT COUNT(*) FROM relation WHERE a=? OR b=?",(owner,owner)).fetchone()[0]>=100:raise Problem(409,"Contact limit reached")
                    db.execute("INSERT INTO relation VALUES(?,?,?,0)",(*pair,me))
            elif action=="accept" and relation and relation[0]==peer:
                db.execute("UPDATE relation SET accepted=1 WHERE a=? AND b=?",pair)
            elif relation and ((action=="decline" and relation==(peer,0)) or (action=="cancel" and relation==(me,0)) or (action=="remove" and relation[1])):
                db.execute("DELETE FROM relation WHERE a=? AND b=?",pair)
            else:raise Problem(409,"Request is no longer available")
        return {"ok":True}

    def __call__(self,env,start):
        status=200
        try:
            if env["REQUEST_METHOD"]!="POST":raise Problem(405,"POST required")
            length=int(env.get("CONTENT_LENGTH") or "0")
            if not 0<length<=16384:raise Problem(413,"Invalid request size")
            if env.get("CONTENT_TYPE","").split(";")[0]!="application/json":raise Problem(415,"JSON required")
            entry=env.get("PATH_INFO","")
            if not re.fullmatch(r"/v1/[a-z]+",entry):raise Problem(404,"Unknown route")
            payload=json.loads(env["wsgi.input"].read(length))
            if not isinstance(payload,dict):raise Problem(400,"Expected object")
            auth=env.get("HTTP_AUTHORIZATION","")
            response=self.process(entry[4:],payload,auth[7:] if auth.startswith("Bearer ") else "",env.get("REMOTE_ADDR","local"))
        except Problem as e:status=e.status;response={"error":str(e)}
        except (ValueError,UnicodeError):status=400;response={"error":"Invalid request"}
        except sqlite3.Error:status=503;response={"error":"Storage unavailable"}
        data=json.dumps(response,separators=(",",":")).encode()
        start(f"{status} {HTTPStatus(status).phrase}",[("Content-Type","application/json"),("Cache-Control","no-store"),("Content-Length",str(len(data)))])
        return [data]

def create_app():
    return Accounts(os.environ["TESSEL_ACCOUNT_DB"],os.environ["TESSEL_GOOGLE_AUDIENCE"],play_package=os.getenv("TESSEL_PLAY_PACKAGE",""),premium=os.getenv("TESSEL_PLAY_PREMIUM_ENABLED")=="1")

