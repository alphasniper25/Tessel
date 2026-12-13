"""Check the protected files against the frozen baseline and reviewed Android pins. No network, Gradle or device use."""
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

# Owner-approved Wire 40 pins from Build 102, with the two Android session fixes reviewed for Build 106.
ANDROID_WIRE_40 = {
    KT + "core/net/CampaignMessages.kt": "62a4d6126d8bbb448714b67e857884651ba067388dbfe8c4d657381399aed370",
    KT + "core/net/ClientSession.kt": "2a413def2e2658447b7aef92f80d37228b5e23e075191e7ace4278a6ed7dbd76",
    KT + "core/net/HostSession.kt": "8756063b3843a818d828a1be2ba927be293eb0a623bf128dae8586ee16f3504d",
    KT + "core/net/LobbyReady.kt": "7bc53ac65bf79f83f954479ac20e68980a41a74483fc75e7a522a09ae3b715c1",
    KT + "core/net/Protocol.kt": "d25ed74dac0c4ec941c60b1cc5801d5adc3434fab5b65f80a0666e7633d8f6a9",
    KT + "core/net/Wire.kt": "1448ee68190bbf16f2872d202bf774bce03b35d0a162adc38c62b82267484872",
    KT + "platform/net/CoopLobby.kt": "489478f5cd40dee59ad494721d85996a71d5290228e07e3e7fbf2944c80249ea",
}


# Exact Android sources shipped in signed Experimental Build 116 (044f03b).
# This branch retains Wire 42 verbatim; server and relay checks keep the original pins.
ANDROID_BUILD_116 = {
    KT + "core/net/ClientSession.kt": "e57ca79359d90010178f4c22d82cbeb6d08fd224c84017f3ea4532ff0e0f4482",
    KT + "core/net/HostSession.kt": "3976b6aa17b6283307ee15c9607de4b4412b4322c4a3a5d864875130ff14d240",
    KT + "core/net/Protocol.kt": "d7496d006d61c1b8eff10bf6d4f11d8a1507cdbbc700b22322b91801ca0cec10",
    KT + "core/net/Snapshot.kt": "37e12f5aca19efa848f66cee8f7fa287df95d64a26124c1a886e1bd66f194833",
    KT + "core/net/Wire.kt": "585f8590fdb6503b9db972793a25ad6ece4cb2ccfe0376901ffa45af307af2d8",
    KT + "platform/net/CoopLobby.kt": "d8b42d4d0f0861950b345c3d9c0f10f8c3fb19eda7fa7f6274aeba7893ce34fb",
}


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
    if not (ANDROID_WIRE_40.keys() | ANDROID_BUILD_116.keys()) <= expected.keys():
        print("FAIL  Android pin override is outside the protected manifest.")
        return 1
    expected.update(ANDROID_WIRE_40)
    expected.update(ANDROID_BUILD_116)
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
        print("FAIL  Preserve the pinned files. Investigate these differences before continuing.")
        print("\n".join(problems))
        return 1
    print(f"PASS  {len(expected)} protected files match their pinned hashes. Ledger 16 and checkpoint 8 constants present.")
    print("Static check only. The live service and phone behavior were not tested.")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(check())
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        print("FAIL  Verification could not complete.", error, file=sys.stderr)
        sys.exit(2)
