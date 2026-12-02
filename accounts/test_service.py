import io
import json
import tempfile
import threading
import unittest
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from unittest.mock import patch
from service import Accounts, Problem

class AccountsTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.file=str(Path(self.tmp.name)/"test.db")
        self.now=1800000000
        self.claims={}
        self.api=Accounts(self.file,"web-test",lambda token,aud:self.claims.copy(),lambda:self.now)
    def test_public_rooms_expire_and_only_the_host_can_change_the_listing(self):
        host={"code":"ABC345","lease":"a"*32,"seats":2}
        self.assertEqual([],self.api.process("rooms",{})["rooms"])
        self.api.process("publish",host)
        self.assertEqual([{"code":"ABC345","seats":2}],self.api.process("rooms",{})["rooms"])
        with self.assertRaises(Problem):self.api.process("withdraw",dict(host,lease="b"*32))
        self.api.process("publish",dict(host,seats=8))
        self.assertEqual([],self.api.process("rooms",{})["rooms"])
        self.api.process("publish",host)
        self.now+=61
        self.assertEqual([],self.api.process("rooms",{})["rooms"])
        self.api.process("publish",host)
        self.api.process("withdraw",host)
        self.assertEqual([],self.api.process("rooms",{})["rooms"])

    def login(self,who):
        nonce=self.api.process("challenge",{})["nonce"]
        self.claims={"iss":"https://accounts.google.com","sub":who,"aud":"web-test","exp":self.now+150,"nonce":nonce}
        return self.api.process("exchange",{"nonce":nonce,"token":"test-verifier"})
    def test_privacy_relationships_and_restart(self):
        a,b=self.login("one"),self.login("two")
        call=lambda action,me,body={}:self.api.process(action,body,me["session"])
        call("code",b,{"code":"GREEN-OWL"})
        self.assertEqual(call("lookup",a,{"code":"green-owl"}),{"code":"GREEN-OWL"})
        call("presence",b,{"visible":True})
        target={"code":"GREEN-OWL"}
        for _ in range(2):call("request",a,target)
        self.assertEqual(call("list",a)["contacts"],[{"code":"GREEN-OWL","state":"outgoing","online":False}])
        with self.assertRaises(Problem):call("accept",a,target)
        with ThreadPoolExecutor(2) as pool:
            list(pool.map(lambda _:call("accept",b,{"code":a["code"]}),range(2)))
        self.api=Accounts(self.file,"web-test",clock=lambda:self.now)
        self.assertTrue(call("list",a)["contacts"][0]["online"])
        call("block",a,target)
        self.assertEqual(call("list",b)["contacts"],[])
        for action in ("lookup","request"):
            with self.assertRaises(Problem):call(action,b,{"code":a["code"]})
        call("delete",b,{"confirm":"DELETE"})
        with self.assertRaises(Problem):call("list",b)
        call("logout",a)
        with self.assertRaises(Problem):call("list",a)
    def test_requests_cancel_decline_remove_and_session_expiry(self):
        a,b=self.login("a"),self.login("b")
        def op(action,me,other):return self.api.process(action,{"code":other["code"]},me["session"])
        for end,who,peer in (("decline",b,a),("cancel",a,b)):
            op("request",a,b);op(end,who,peer)
            self.assertFalse(self.api.process("list",{},a["session"])["contacts"])
        op("request",a,b);op("accept",b,a);op("remove",a,b)
        self.now+=12*3600
        with self.assertRaises(Problem):op("request",a,b)
    def test_nonce_and_claims(self):
        user=self.login("one")
        with self.assertRaises(Problem):self.api.process("exchange",{"nonce":self.claims["nonce"],"token":"x"})
        for key,bad in (("iss","other"),("aud","other"),("exp",self.now),("nonce","superseded")):
            nonce=self.api.process("challenge",{})["nonce"]
            self.claims.update(iss="accounts.google.com",aud="web-test",exp=self.now+10,nonce=nonce)
            self.claims[key]=bad
            with self.assertRaises(Problem):self.api.process("exchange",{"nonce":nonce,"token":"x"})
        for _ in range(12):
            with self.assertRaises(Problem):self.api.process("lookup",{"code":"UNKNOWN"},user["session"])
        with self.assertRaises(Problem) as err:self.api.process("lookup",{"code":"UNKNOWN"},user["session"])
        self.assertEqual(err.exception.status,429)
    def test_http_envelope(self):
        status=[]
        data=b"{}"
        env={"REQUEST_METHOD":"POST","PATH_INFO":"/v1/challenge","CONTENT_LENGTH":"2","CONTENT_TYPE":"application/json","wsgi.input":io.BytesIO(data)}
        response=self.api(env,lambda code,headers:status.append(code))
        self.assertIn("nonce",json.loads(response[0]));self.assertEqual(status,["200 OK"])
    def test_official_google_verifier_with_test_certificate(self):
        from datetime import datetime,timezone,timedelta
        from google.auth import crypt,jwt
        from google.oauth2 import id_token
        from cryptography import x509
        from cryptography.hazmat.primitives import hashes,serialization
        from cryptography.hazmat.primitives.asymmetric import rsa
        from cryptography.x509.oid import NameOID
        from service import google_claims
        import time
        key=rsa.generate_private_key(public_exponent=65537,key_size=2048)
        name=x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,"TESSEL test")])
        today=datetime.now(timezone.utc)
        cert=(x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key())
              .serial_number(1).not_valid_before(today-timedelta(days=1)).not_valid_after(today+timedelta(days=1)).sign(key,hashes.SHA256()))
        pem=key.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption())
        signer=crypt.RSASigner.from_string(pem,key_id="test")
        now=int(time.time())
        claims={"iss":"accounts.google.com","aud":"web-test","sub":"test","iat":now-2,"exp":now+120,"nonce":"example"}
        def signed(payload):return jwt.encode(signer,payload,key_id="test").decode()
        with patch.object(id_token,"_fetch_certs",return_value={"test":cert.public_bytes(serialization.Encoding.PEM).decode()}):
            token=signed(claims)
            self.assertEqual(google_claims(token,"web-test")["sub"],"test")
            parts=token.split(".");parts[2]=("A" if parts[2][0]!="A" else "B")+parts[2][1:]
            for invalid in (".".join(parts),signed(dict(claims,aud="wrong")),signed(dict(claims,exp=now-1))):
                with self.assertRaises(Problem):google_claims(invalid,"web-test")

