import asyncio
import hashlib
import pathlib
import ssl
import subprocess
import tempfile
import unittest
from probe_web import probe
from web_gateway import Gateway

class SelfSignedTlsTest(unittest.IsolatedAsyncioTestCase):
    async def test_real_https_websocket_with_selfsigned_ip(self):
        with tempfile.TemporaryDirectory() as path:
            cert=pathlib.Path(path)/"server.crt"
            key=pathlib.Path(path)/"server.key"
            subprocess.run(["openssl","req","-x509","-newkey","rsa:2048","-nodes","-days","2","-sha256",
                            "-subj","/CN=127.0.0.1","-addext","subjectAltName=IP:127.0.0.1",
                            "-keyout",str(key),"-out",str(cert)],check=True,capture_output=True)
            ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
            ctx.minimum_version=ssl.TLSVersion.TLSv1_2
            ctx.load_cert_chain(cert,key)
            g=Gateway()
            await g.start_backend()
            server=await asyncio.start_server(g.handle,"127.0.0.1",0,ssl=ctx,limit=8192)
            port=server.sockets[0].getsockname()[1]
            url=f"https://127.0.0.1:{port}/tessel"
            pin=hashlib.sha256(ssl.PEM_cert_to_DER_cert(cert.read_text())).hexdigest()
            try:
                await probe(url,ca_file=str(cert),fingerprint=pin)
                with self.assertRaisesRegex(ValueError,"fingerprint mismatch"):
                    await probe(url,ca_file=str(cert),fingerprint="00"*32)
                with self.assertRaises(ssl.SSLCertVerificationError):
                    await probe(url)
                with self.assertRaises(ssl.SSLCertVerificationError):
                    await probe(f"https://localhost:{port}/tessel",ca_file=str(cert),fingerprint=pin)
            finally:
                server.close()
                await server.wait_closed()
                await g.stop()
