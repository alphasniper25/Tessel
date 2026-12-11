#!/usr/bin/env python3
"""Report APK ZIP sizes. Output is suitable for archiving with a build or CI run."""
import argparse
from collections import defaultdict
import json
from pathlib import Path
import re
import zipfile


def report(path):
    groups = defaultdict(lambda: {"entries": 0, "compressed_bytes": 0, "uncompressed_bytes": 0})
    with zipfile.ZipFile(path) as apk:
        for item in apk.infolist():
            if item.is_dir():
                continue
            name = item.filename
            if re.fullmatch(r"classes\d*\.dex", name):
                group = "dex"
            elif name.startswith("lib/"):
                group = "/".join(name.split("/")[:2])
            elif name.startswith(("assets/", "res/", "META-INF/")):
                group = name.split("/", 1)[0]
            else:
                group = name if name in ("AndroidManifest.xml", "resources.arsc") else "other"
            totals = groups[group]
            totals["entries"] += 1
            totals["compressed_bytes"] += item.compress_size
            totals["uncompressed_bytes"] += item.file_size
    size = path.stat().st_size
    return {"apk": path.name, "download_bytes": size,
            "archive_overhead_bytes": size - sum(g["compressed_bytes"] for g in groups.values()),
            "groups": groups}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apks", type=Path, nargs="+")
    args = parser.parse_args()
    print(json.dumps([report(p) for p in args.apks], indent=2, sort_keys=True))
