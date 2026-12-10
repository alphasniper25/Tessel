"""Check the protected Build 90 files locally. No network, Gradle or device use."""
import hashlib
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
KT = "app/src/main/kotlin/dev/david/tessel/"
AREAS = ("server", "accounts", "lobbies", ".github/workflows",
         KT + "platform/net", KT + "core/net")
FILES = ("tools/test_frozen_relay.py", "tools/test_lobby_proxy.py")
TREES = {"server": "35a52c62c5f0e286441f59f40205856e9185f7b2",
         "accounts": "10f1dd237eba68e9e6ce6a3bc358a77d81afea5e",
         "lobbies": "6fe66d596d2a41f42520b09f683f675e95b0edc6"}
MANIFEST = ROOT / "development" / "build90-protected.json"
MANIFEST_SHA = "749546abde32400d57b35efa59b5ce5043cf7bee8f1b008b52550122ff5f23bb"


def digest(file):
    return hashlib.sha256(file.read_bytes()).hexdigest()


def run_git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True).strip()


def check():
    problems = []
    if digest(MANIFEST) != MANIFEST_SHA:
        print("FAIL  Protected manifest differs from the workspace copy.")
        return 1
    expected = json.loads(MANIFEST.read_text(encoding="utf-8"))
    found = set(FILES)
    for name in AREAS:
        folder = ROOT / name
        if not folder.is_dir() or folder.is_symlink():
            problems.append("Missing or redirected area " + name)
            continue
        for file in folder.rglob("*"):
            if file.is_symlink():
                problems.append("Unexpected link " + str(file.relative_to(ROOT)))
            elif file.is_file() and not ("__pycache__" in file.parts and file.suffix == ".pyc"):
                found.add(file.relative_to(ROOT).as_posix())
    for name in sorted(found | set(expected)):
        file = ROOT / name
        if name not in expected:
            problems.append("Added " + name)
        elif name not in found or file.is_symlink() or not file.is_file():
            problems.append("Missing or redirected " + name)
        elif digest(file) != expected[name]:
            problems.append("Changed " + name)
    for name, key, number in (("core/stats/Ledger.kt", "FORMAT", 16),
                              ("core/sim/Checkpoint.kt", "FORMAT", 8)):
        source = (ROOT / KT / name).read_text(encoding="utf-8")
        if not re.search(r"\bconst\s+val\s+" + key + r"\s*=\s*" + str(number) + r"\b", source):
            problems.append("Check serialized format in " + name)
    if (ROOT / ".git").exists():
        if not shutil.which("git"):
            problems.append("Git required to verify this checkout")
        else:
            for path, tree in TREES.items():
                if run_git("rev-parse", "HEAD:" + path) != tree:
                    problems.append("Different committed tree " + path)
            for opt in ([], ["--cached"]):
                changes = run_git("diff", *opt, "--name-only", "--", *AREAS, *FILES)
                if changes:
                    problems.append("Working tree or staged changes in protected paths\n" + changes)
            if run_git("branch", "--show-current") != "feature/arsenal-mvp":
                print("NOTE  Check the intended branch before editing.")
    else:
        print("NOTE  Snapshot only. Git history and index checks unavailable.")
    if problems:
        print("FAIL  Preserve Build 90. Investigate these differences before continuing.")
        print("\n".join(problems))
        return 1
    print(f"PASS  {len(expected)} protected files match Build 90. Ledger 16 and checkpoint 8 constants present.")
    print("Static check only. The live service and phone behavior were not tested.")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(check())
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        print("FAIL  Verification could not complete.", error, file=sys.stderr)
        sys.exit(2)
