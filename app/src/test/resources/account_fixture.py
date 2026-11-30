"""Loopback-only HTTPS fixture for the Android staging HTTP client test."""
import json
import pathlib
import ssl
import sys
import time
from wsgiref.simple_server import make_server,WSGIRequestHandler
sys.path.insert(0,sys.argv[1])
from service import Accounts
root=pathlib.Path(sys.argv[2])
def verify(test_token,audience):
    user,nonce=test_token.split("/",1)
    assert user in ("alice","bob")
    return dict(sub=user,nonce=nonce,iss="accounts.google.com",aud=audience,exp=int(time.time())+30)
class Quiet(WSGIRequestHandler):
    def log_message(self,*_):pass
app=Accounts(root/"test.sqlite","test-web",verify=verify)
server=make_server("127.0.0.1",0,app,handler_class=Quiet)
ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
ctx.load_cert_chain(root/"cert.pem",root/"key.pem")
server.socket=ctx.wrap_socket(server.socket,server_side=True)
print(server.server_port,flush=True)
server.serve_forever()
