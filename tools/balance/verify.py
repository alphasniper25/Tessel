#!/usr/bin/env python3
"""Compile production core, compare baseline outputs, then prove edited JSON reaches live callers."""
import argparse
import difflib
import shutil
import subprocess
import tempfile
from pathlib import Path

from generate import ASSET, OUTPUT, ROOT, SCHEMA, generate, load

CORE = ROOT / "app/src/main/kotlin/dev/david/tessel/core"
GOLD = ROOT / "development/balance"


def compile_probe(compiler, core, probes, jar):
    subprocess.run([compiler, str(core), *map(str,probes), "-include-runtime", "-d", str(jar)], check=True)


def execute(jar, name, *args):
    return subprocess.check_output(["java", "-cp", str(jar), "dev.david.tessel.core.sim." + name + "Kt", *args], text=True)


def check_baseline(compiler, tmp):
    jar = tmp / "baseline-comparison.jar"
    checks = [("BalanceGolden", "golden.sha256"), ("CompatibilityGolden", "compatibility.sha256"),
              ("ShopQuoteGolden", "shop-quotes.txt")]
    audits = sorted((ROOT / "development/organic").glob("*Audit.kt"))
    compile_probe(compiler, CORE, [GOLD / (name + ".kt") for name, _ in checks] + audits, jar)
    for name, filename in checks:
        result = execute(jar, name)
        expected = (GOLD / filename).read_text()
        if name == "BalanceGolden":
            # Build 88 deliberately changes only the boss-hull field in this historical probe.
            # Compare the exact old digest with that one input restored; all other fields remain strict.
            legacy = execute(jar, name, "--legacy-boss-hull")
            old_rows = [line for line in expected.splitlines() if not line.startswith("campaign ")]
            new_rows = [line for line in result.splitlines() if not line.startswith("campaign ")]
            if old_rows != new_rows:
                raise ValueError("Non-campaign balance fingerprint changed")
            print("Build 88 current fingerprints:\n" + result, end="")
            result = legacy
        if result != expected:
            raise ValueError("".join(difflib.unified_diff(expected.splitlines(True), result.splitlines(True), filename, "candidate")))
        print(result, end="")
    for audit in audits:
        subprocess.run(["java", "-Xmx2g", "-cp", str(jar), "dev.david.tessel.core.content." + audit.stem + "Kt"], check=True)


def check_edited_config(compiler, tmp):
    asset = load(ASSET)
    asset["global"]["base"]["stageSeconds"] = 27
    asset["tanks"]["frames"]["BASIC"]["damage"] = 2.0
    asset["abilities"]["frames"]["BASIC"]["cooldownOverride"] = 47
    asset["permanent"]["repeatGold"]["base"] = 122
    asset["permanent"]["mastery"]["gateBase"] = 7
    asset["shop"]["upgrades"]["DAMAGE"]["basePrice"] = 19
    asset["enemies"]["types"]["DOT"]["hp"] = 9.0
    asset["economy"]["daily"]["DAY_1"]["gold"] = 303
    asset["organic"]["coreGems"] = 7
    asset["organic"]["firstPrestigeCounts"] = 1
    asset["playtest"]["xp"]["level10"] = 167
    asset["playtest"]["xp"]["gemsPerMissingXp"] = 3
    asset["playtest"]["cosmetics"]["baseGold"] = 122
    asset["global"]["campaign"]["impossibleMaxHitHullShare"] = .375
    asset["global"]["campaign"]["impossibleHitCap"] = 31
    asset["abilities"]["specialists"]["broadsideRail"]["seconds"] = 7
    asset["shop"]["rankBase"] = 17
    asset["abilities"]["unlocks"]["REPAIR"]["gems"] = 11
    staged = tmp / "core"
    shutil.copytree(CORE, staged)
    (staged / OUTPUT.relative_to(CORE)).write_text(generate(asset, load(SCHEMA)))
    jar = tmp / "edit-probe.jar"
    compile_probe(compiler, staged, [GOLD / "EditedConfigProbe.kt"], jar)
    print(execute(jar, "EditedConfigProbe"), end="")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--kotlinc", default="kotlinc")
    parser.add_argument("--mutations", action="store_true", help="also compile a deliberately altered asset in an isolated temporary directory")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory() as directory:
        tmp = Path(directory)
        check_baseline(args.kotlinc, tmp)
        if args.mutations:
            check_edited_config(args.kotlinc, tmp)
