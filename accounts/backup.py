"""Online SQLite backup to a new owner-only file. Run as the service user."""
import os
import sqlite3
import sys
from contextlib import closing
from pathlib import Path
source,target=map(Path,sys.argv[1:])
if not source.is_file():raise SystemExit("Source database missing")
fd=os.open(target,os.O_CREAT|os.O_EXCL|os.O_WRONLY,0o600)
os.close(fd)
try:
    with closing(sqlite3.connect(source.resolve().as_uri()+"?mode=ro",uri=True)) as src, closing(sqlite3.connect(target)) as dst:
        src.backup(dst)
        if dst.execute("PRAGMA integrity_check").fetchone()!=("ok",):raise RuntimeError("Integrity check failed")
except BaseException:
    target.unlink(missing_ok=True)
    raise
