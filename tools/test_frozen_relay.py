"""Run Android co-op tests on an isolated pinned-TLS gateway from the 18.6 server tree."""
import asyncio
import hashlib
import os
from pathlib import Path
import ssl
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
FROZEN_SERVER = "35a52c62c5f0e286441f59f40205856e9185f7b2"


async def run(command):
    tree = subprocess.check_output(["git", "rev-parse", "HEAD:server"], cwd=ROOT, text=True).strip()
    if tree != FROZEN_SERVER:
        raise RuntimeError("Server files differ from alpha 18.6 build 54")
    subprocess.run(["git", "diff", "--quiet", "HEAD", "--", "server"], cwd=ROOT, check=True)
    sys.path.insert(0, str(ROOT / "server"))
    from web_gateway import Gateway

    with tempfile.TemporaryDirectory() as temp:
        cert, key = Path(temp) / "cert.pem", Path(temp) / "key.pem"
        subprocess.run(["openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "1",
                        "-sha256", "-subj", "/CN=127.0.0.1", "-addext", "subjectAltName=IP:127.0.0.1",
                        "-keyout", str(key), "-out", str(cert)], check=True, capture_output=True)
        ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ctx.load_cert_chain(cert, key)
        pin = hashlib.sha256(ssl.PEM_cert_to_DER_cert(cert.read_text())).hexdigest()
        gateway = Gateway()
        await gateway.start_backend()
        try:
            async with await asyncio.start_server(gateway.handle, "127.0.0.1", 0, ssl=ctx, limit=8192) as server:
                port = server.sockets[0].getsockname()[1]
                env = dict(os.environ, TESSEL_TEST_RELAY=f"https://127.0.0.1:{port}/tessel", TESSEL_TEST_PIN=pin)
                process = await asyncio.create_subprocess_exec(*command, cwd=ROOT, env=env)
                return await process.wait()
        finally:
            await gateway.stop()


if __name__ == "__main__":
    if len(sys.argv) < 2:
        raise SystemExit("Pass the Gradle executable and its test arguments")
    raise SystemExit(asyncio.run(run(sys.argv[1:])))
