#!/usr/bin/env python3
"""Compile and run the production TESSEL core without Gradle tasks, Android or an APK."""

import argparse
from copy import copy
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
import csv
import hashlib
import json
import math
import os
from pathlib import Path
import random
import re
import shutil
import statistics
import subprocess
import tempfile
import time
import zipfile

from generate import ASSET, ROOT, SCHEMA, config_checksum, generate, load

CORE = ROOT / "app/src/main/kotlin/dev/david/tessel/core"
PALETTE = CORE.parent / "design/Palette.kt"
LAB = (ROOT / "development/HeadlessMonth.kt", ROOT / "development/BalanceLab.kt")
GRADES = ("common", "uncommon", "rare", "epic", "legendary", "mythic")
COUNTS = {
    "equipment": 110_000, "combat": 10_032, "boss": 240,
    "campaign": 16, "calibration": 528, "pickup": 2_000, "loot": 20_000, "forge": 24_000,
    "forge-combat": 1_188, "capacity-combat": 1_584, "role-ai": 1_584, "role-endurance": 48,
    "progression": 792, "ram-combat": 252, "ram-regeneration": 1008,
    "progression-fast": 1000, "progression-validate": 132, "progression-regression": 132,
}
CHUNK = {"equipment": 10_000, "combat": 836, "boss": 40, "campaign": 4,
         "pickup": 500, "loot": 2_000, "calibration": 24, "forge": 2_000, "forge-combat": 24,
         "capacity-combat": 24, "role-ai": 24, "role-endurance": 6, "progression": 66, "ram-combat": 12,
         "ram-regeneration": 21, "progression-fast": 250, "progression-validate": 16,
         "progression-regression": 33}
CALIBRATION_TASKS = ("calibration", "forge-combat", "capacity-combat")
R5_TASKS = ("progression-fast", "progression-validate", "progression-regression")


def atomic_text(path, text):
    with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", newline="\n", dir=path.parent, delete=False) as file:
        temp = Path(file.name)
        file.write(text)
    os.replace(temp, path)


def executable(name):
    home = os.environ.get("JAVA_HOME")
    if home:
        command = Path(home) / "bin" / (name + (".exe" if os.name == "nt" else ""))
        if command.exists():
            return str(command)
    command = shutil.which(name)
    if not command:
        raise SystemExit(f"{name} is required. Set JAVA_HOME to JDK 17+.")
    return command


def kotlin_compiler():
    cli = shutil.which("kotlinc")
    if cli:
        return [cli, "-include-runtime"], ()
    version = re.search(r'^kotlin\s*=\s*"([^"]+)"', (ROOT / "gradle/libs.versions.toml").read_text(), re.M)[1]
    cache = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / "caches/modules-2/files-2.1"

    def jar(group, artifact, revision):
        jars = sorted((cache / group / artifact / revision).glob(f"*/{artifact}-{revision}.jar"))
        if not jars:
            raise SystemExit(f"{artifact} {revision} is not cached. Install Kotlin CLI or populate TESSEL's Gradle dependencies.")
        return str(jars[0])

    compiler = jar("org.jetbrains.kotlin", "kotlin-compiler-embeddable", version)
    stdlib = jar("org.jetbrains.kotlin", "kotlin-stdlib", version)
    classpath = os.pathsep.join([
        compiler, stdlib,
        jar("org.jetbrains.kotlin", "kotlin-script-runtime", version),
        jar("org.jetbrains.kotlin", "kotlin-reflect", "1.6.10"),
        jar("org.jetbrains.kotlin", "kotlin-daemon-embeddable", version),
        jar("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", "1.8.0"),
        jar("org.jetbrains", "annotations", "13.0"),
    ])
    return ([executable("java"), "-Xmx1200m", "-cp", classpath,
             "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-no-stdlib", "-no-reflect", "-classpath", stdlib],
            (stdlib,))


def historical_core(out, reference):
    commit = subprocess.check_output(["git", "rev-parse", "--verify", reference + "^{commit}"],
                                     cwd=ROOT, text=True).strip()
    folder = out / "historical-source" / commit
    relative = CORE.relative_to(ROOT)
    if not (folder / relative).is_dir() or not (folder / PALETTE.relative_to(ROOT)).is_file():
        folder.mkdir(parents=True, exist_ok=True)
        archive = folder / "source.zip"
        subprocess.run(["git", "archive", "--format=zip", "-o", str(archive), commit,
                        relative.as_posix(), PALETTE.relative_to(ROOT).as_posix(), "development/HeadlessMonth.kt"], cwd=ROOT, check=True)
        with zipfile.ZipFile(archive) as source:
            source.extractall(folder)
        archive.unlink()
    return folder, commit


def artifact(out, generated, task=None, reference=None):
    core, lab, palette = CORE, list(LAB), PALETTE
    main = "BalanceLabKt"
    if task == "forge":
        main = "ForgeLabKt"
        lab = [ROOT / "development/ForgeLab.kt"]
        if reference:
            source_root, commit = historical_core(out, reference)
            core = source_root / CORE.relative_to(ROOT)
            palette = source_root / PALETTE.relative_to(ROOT)
            generated = (core / "balance/GameBalance.kt").read_text(encoding="utf-8")
            forge_lab = source_root / "development/ForgeLab.kt"
            if not forge_lab.is_file():
                source = subprocess.check_output(
                    ["git", "show", f"{commit}:development/ForgeLab.kt"], cwd=ROOT, encoding="utf-8"
                )
                atomic_text(forge_lab, source)
            lab = [forge_lab]
    if task in CALIBRATION_TASKS:
        main = "CampaignCalibrationKt"
        lab = [ROOT / "development/CampaignCalibration.kt"]
        source_root = ROOT
        if reference:
            source_root, _ = historical_core(out, reference)
            core = source_root / CORE.relative_to(ROOT)
            palette = source_root / PALETTE.relative_to(ROOT)
            generated = (core / "balance/GameBalance.kt").read_text(encoding="utf-8")
        lab.append(source_root / "development/HeadlessMonth.kt")

        # Compile the same paired pilot against the checkout's actual purchase API.
        if not (core / "equipment/ArsenalCatalog.kt").is_file():
            adapter_body = """import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.rng.Rng

internal fun calibrationEquip(world: World, build: Int, rng: Rng): Int = 0

internal fun calibrationSkill(world: World): Boolean =
    SkillGraph.nodes.any { world.shop.buySkill(world, 0, it.id) }
"""
        else:
            lab.append(ROOT / "development/CalibrationEquipment.kt")
            shop = (core / "sim/Shop.kt").read_text(encoding="utf-8")
            if "fun arsenalRunShop(" in shop:
                adapter_body = """internal fun calibrationSkill(world: World): Boolean {
    val current = world.shop.arsenalRunShop(world, 0) ?: return false
    return current.ranks.any { it.blocked == null && world.shop.buySkill(world, 0, it.action) }
}
"""
            else:
                adapter_body = "internal fun calibrationSkill(world: World): Boolean = false\n"
        adapter_digest = hashlib.sha256(adapter_body.encode()).hexdigest()[:12]
        adapter = out / f"calibration-adapter-{adapter_digest}.kt"
        atomic_text(adapter, '@file:Suppress("UNUSED_PARAMETER")\npackage dev.david.tessel.core.sim\n\n' + adapter_body)
        lab.append(adapter)
        if task == "forge-combat":
            main = "ForgeCombatTuningLabKt"
            lab.append(ROOT / "development/ForgeCombatTuningLab.kt")
        if task == "capacity-combat":
            main = "EquipmentCapacityLabKt"
            lab.append(ROOT / "development/EquipmentCapacityLab.kt")
    if task in ("role-ai", "role-endurance", "progression", "ram-combat"):
        main = "ProgressionLabKt" if task == "progression" else "RoleCampaignLabKt"
        source_root = ROOT
        if reference:
            source_root, _ = historical_core(out, reference)
            core = source_root / CORE.relative_to(ROOT)
            palette = source_root / PALETTE.relative_to(ROOT)
            generated = (core / "balance/GameBalance.kt").read_text(encoding="utf-8")
        lab = [ROOT / "development/RoleCampaignLab.kt", source_root / "development/HeadlessMonth.kt"]
        if task == "progression" or "fun soloBossHull(" in (core / "sim/World.kt").read_text(encoding="utf-8"):
            lab.append(ROOT / "development/ProgressionLab.kt")
        equipped = (core / "equipment/ArsenalCatalog.kt").is_file()
        if equipped:
            lab.append(ROOT / "development/RoleEquipment.kt")
            equipment_adapter = "internal fun roleBuyLegacySkill(world: World) = false"
        else:
            equipment_adapter = """internal fun roleEquip(world: World, profile: Int, rng: Rng) = 0
internal fun roleBuyLegacySkill(world: World) =
    SkillGraph.nodes.any { world.shop.buySkill(world, 0, it.id) }"""
        world_source = (core / "sim/World.kt").read_text(encoding="utf-8")
        solo_adapter = ("internal fun enableRoleCampaignFeatures(world: World) = world.enableExpandedSoloSkills()"
                        if "fun enableExpandedSoloSkills(" in world_source else
                        "internal fun enableRoleCampaignFeatures(world: World) = Unit")
        if "fun enemyAiMetrics(" in world_source:
            telemetry_adapter = """internal fun beginRoleMetrics(world: World) { world.enemyAiDiagnosticsEnabled = true }
internal fun readRoleMetrics(world: World): List<Long> = with(world.enemyAiMetrics()) {
    listOf(decisions, projectileChecks, dodgeAttempts, dodges, interceptionAttempts, interceptions,
        hostileShots, hostileHits, tacticalNanos)
}"""
        else:
            telemetry_adapter = """internal fun beginRoleMetrics(world: World) = Unit
internal fun readRoleMetrics(world: World) = List(9) { -1L }"""
        adapter_body = ('@file:Suppress("UNUSED_PARAMETER")\npackage dev.david.tessel.core.sim\n'
                        'import dev.david.tessel.core.content.SkillGraph\n'
                        'import dev.david.tessel.core.rng.Rng\n\n'
                        + equipment_adapter + "\n\n" + telemetry_adapter + "\n\n" + solo_adapter + "\n")
        adapter_digest = hashlib.sha256(adapter_body.encode()).hexdigest()[:12]
        adapter = out / f"role-adapter-{adapter_digest}.kt"
        atomic_text(adapter, adapter_body)
        lab.append(adapter)
    if task == "ram-regeneration":
        main = "RamRegenerationLabKt"
        source_root = ROOT
        if reference:
            source_root, _ = historical_core(out, reference)
            core = source_root / CORE.relative_to(ROOT)
            palette = source_root / PALETTE.relative_to(ROOT)
            generated = (core / "balance/GameBalance.kt").read_text(encoding="utf-8")
        lab = [ROOT / "development/RamRegenerationLab.kt", source_root / "development/HeadlessMonth.kt"]
    if task in R5_TASKS:
        main = "R5ProgressionLabKt"
        lab = [ROOT / "development" / file for file in ("R5ProgressionLab.kt", "HeadlessMonth.kt")]
        if reference:
            source_root, _ = historical_core(out, reference)
            core = source_root / CORE.relative_to(ROOT)
            palette = source_root / PALETTE.relative_to(ROOT)
            generated = (core / "balance/GameBalance.kt").read_text(encoding="utf-8")
        shop = (core / "sim/Shop.kt").read_text(encoding="utf-8")
        world = (core / "sim/World.kt").read_text(encoding="utf-8")
        current_api = "fun isPromotion(" in shop and "fun structuralCapacity(" in shop and "fun futureProgression(" in shop
        if current_api and "progressionPromotions" in world and "progressionAffinities" in world:
            bindings = """internal fun configureR5(world: World, variant: String) {
    world.progressionPromotions = variant in setOf("promotion", "combined")
    world.progressionAffinities = variant in setOf("affinity", "combined")
}
internal fun r5Promotion(w: World, p: Int, slot: Int) = w.shop.isPromotion(p, slot)
internal fun r5PromotionFrom(w: World, p: Int, slot: Int) = w.shop.promotionFrom(w, p, slot)
internal fun r5Capacity(w: World, p: Int, id: Int) = w.shop.structuralCapacity(w, p, id)
internal fun r5Future(w: World, p: Int) = w.shop.futureProgression(w, p)
internal fun r5Affinity(item: dev.david.tessel.core.equipment.ArsenalItem) = item.skillAffinity
"""
        else:
            bindings = """internal fun configureR5(world: World, variant: String) {
    require(variant == "baseline") { "This source has no production promotion and affinity API" }
}
internal fun r5Promotion(w: World, p: Int, slot: Int) = false
internal fun r5PromotionFrom(w: World, p: Int, slot: Int): dev.david.tessel.core.content.CardRarity? = null
internal fun r5Capacity(w: World, p: Int, id: Int) = w.shop.rankCapacity(w, p, id)
internal fun r5Future(w: World, p: Int) = (0 until dev.david.tessel.core.content.Upgrades.count).any {
    w.shop.offered(w, p, it) && r5Capacity(w, p, it) > w.players.levels[p][it]
}
internal fun r5Affinity(item: dev.david.tessel.core.equipment.ArsenalItem) = -1
"""
        owned_value = "w.shop.ownedRanks(w, 0, id)" if "fun ownedRanks(" in shop else "w.players.levels[0][id]"
        bindings += f"\ninternal fun r5Owned(w: World, id: Int) = {owned_value}\n"
        if "fun promotionPrice(" in shop:
            rank_parameter = "rank, " if re.search(r"fun promotionPrice\([^)]*rank: Int", shop) else ""
            bindings += f"""
internal fun r5Ranks(w: World, id: Int) = w.shop.ownedRarities(w, 0, id)
internal fun r5Quote(w: World, id: Int, rank: Int, from: dev.david.tessel.core.content.CardRarity) =
    w.shop.promotionPrice(w, 0, id, {rank_parameter}from)
internal fun r5Promote(w: World, id: Int, rank: Int, from: dev.david.tessel.core.content.CardRarity) =
    w.shop.promote(w, 0, id, rank, from)
"""
        else:
            bindings += """
internal fun r5Ranks(w: World, id: Int): List<dev.david.tessel.core.content.CardRarity> = emptyList()
internal fun r5Quote(w: World, id: Int, rank: Int, from: dev.david.tessel.core.content.CardRarity): Int? = null
internal fun r5Promote(w: World, id: Int, rank: Int, from: dev.david.tessel.core.content.CardRarity) = false
"""
        binding_id = hashlib.sha256(bindings.encode()).hexdigest()[:12]
        adapter = out / f"r5-adapter-{binding_id}.kt"
        atomic_text(adapter, '@file:Suppress("UNUSED_PARAMETER")\npackage dev.david.tessel.core.sim\n' + bindings)
        lab.append(adapter)
    sources = [p for p in sorted(core.rglob("*.kt")) if p.name != "GameBalance.kt"] + [palette] + lab
    digest = hashlib.sha256(generated.encode())
    for path in sources + [Path(__file__)]:
        digest.update(path.name.encode())
        digest.update(path.read_bytes())
    fingerprint = digest.hexdigest()
    cached = out / "compiler-cache" / fingerprint
    cached.mkdir(parents=True, exist_ok=True)
    config = cached / "GameBalance.kt"
    jar = cached / "lab.jar"
    compiler, runtime = kotlin_compiler()
    if not jar.exists():
        atomic_text(config, generated)
        args = cached / "kotlin.args"
        temporary_jar = cached / "compiling.jar"
        # Kotlin's argument file avoids Windows' process command length limit.
        atomic_text(args, "\n".join(f'"{str(p).replace(os.sep, "/")}"' for p in sources + [config]) + "\n")
        command = [*compiler, "-jvm-target", "17", "-d", str(temporary_jar), f"@{args}"]
        log = cached / "compile.log"
        with log.open("w", encoding="utf-8") as file:
            result = subprocess.run(command, cwd=ROOT, stdout=file, stderr=subprocess.STDOUT, check=False)
        if result.returncode:
            raise SystemExit(f"Standalone Kotlin compile failed. See {log}")
        os.replace(temporary_jar, jar)
    return fingerprint, [executable("java"), "-Xmx330m", "-cp", os.pathsep.join((str(jar), *runtime)),
                         f"dev.david.tessel.core.sim.{main}"]


def rows(path):
    with path.open(newline="", encoding="utf-8") as stream:
        yield from csv.DictReader(stream)


def make_shard(entry):
    command, kind, mode, seed, start, end, folder, extra, deadline = entry
    target = folder / f"{start:07d}-{end:07d}.csv"
    if target.exists() and sum(1 for _ in rows(target)) == end - start:
        return target, True
    if deadline and time.monotonic() >= deadline:
        return None
    # Each invocation uses a separate temporary file. Completed shards are immutable and can resume.
    with tempfile.NamedTemporaryFile(dir=folder, suffix=".partial", delete=False) as file:
        placeholder = Path(file.name)
    try:
        log = target.with_suffix(".log")
        try:
            with log.open("w", encoding="utf-8") as error:
                timeout = max(0.01, deadline - time.monotonic()) if deadline else None
                result = subprocess.run([*command, kind, mode, str(seed), str(start), str(end), str(placeholder), *extra],
                                        cwd=ROOT, stdout=error, stderr=subprocess.STDOUT, check=False, timeout=timeout)
        except subprocess.TimeoutExpired:
            return None
        if result.returncode or sum(1 for _ in rows(placeholder)) != end - start:
            raise RuntimeError(f"{kind} cases {start} through {end - 1} failed. See {log}")
        os.replace(placeholder, target)
        return target, False
    finally:
        placeholder.unlink(missing_ok=True)


def summary(kind, data):
    result = {"samples": len(data)}

    def numeric(field):
        values = sorted(float(row[field]) for row in data
                        if kind not in (*CALIBRATION_TASKS, "role-ai", "role-endurance", "ram-combat", "ram-regeneration")
                        or float(row[field]) >= 0)
        if not values:
            return {"mean": 0.0, "max": 0.0, "p95": 0.0}
        return {"mean": round(statistics.fmean(values), 4), "max": values[-1],
                "p95": values[math.ceil(0.95 * len(values)) - 1]}

    if kind in R5_TASKS:
        fields = ("ticks", "end_stage", "purchases", "promotions", "rerolls", "spent", "first_cap",
                  "first_unaffordable", "longest_unaffordable", "abilities", "calibrated_shops",
                  "promotion_spent", "rank_spent", "reroll_spent")
        result["outcomes"] = dict(Counter(row["outcome"] for row in data))
        result["ticks"] = sum(int(row["ticks"]) for row in data)
        groups = {}
        for row in data:
            key = ":".join(row[field] for field in ("target_frame", "difficulty", "gear"))
            group = groups.setdefault(key, Counter())
            group.update(runs=1, victories=row["outcome"] == "victory", defeats=row["outcome"] == "defeat",
                         timeouts=row["outcome"] == "timeout", purchases=int(row["purchases"]),
                         promotions=int(row["promotions"]), reached_20=int(row["end_stage"]) >= 20,
                         cap_by_20=0 < int(row["first_cap"]) <= 20)
        result["cohorts"] = groups
        result["sample_fingerprint"] = hashlib.sha256(
            "\n".join(f"{row['case']},{row['seed']}" for row in data).encode()).hexdigest()
        result["failure_seeds"] = [int(row["seed"]) for row in data
                                   if row["outcome"] == "defeat" or int(row["longest_unaffordable"]) >= 3][:30]
    elif kind == "progression":
        fields = tuple(field for field in data[0] if field.rsplit("_", 1)[-1].isdigit())
    elif kind == "ram-regeneration":
        fields = ("starting_regen_hp_s", "mean_regen_hp_s", "regenerated_hp", "realized_injured_hp_s",
                  "incoming_hp", "ticks", "shield_downtime", "starting_ram_damage", "damage_dealt",
                  "regen_ranks", "stage", "bosses", "boss_ticks")
        groups = {}
        for row in data:
            key = ":".join(row[name] for name in ("segment", "difficulty", "loadout"))
            groups.setdefault(key, []).append(row)
        result["cohorts"] = {key: {
            "cases": len(group),
            "survival_seconds": round(statistics.fmean(int(row["ticks"]) / 60 for row in group), 2),
            "regen_hp_per_second": round(statistics.fmean(float(row["mean_regen_hp_s"]) for row in group), 4),
            "boss_clears": sum(int(row["boss_ticks"]) >= 0 for row in group),
            "victories": sum(row["victory"] == "true" for row in group),
        } for key, group in groups.items()}
    elif kind in ("role-ai", "role-endurance", "ram-combat"):
        def total(field, subset):
            return sum(max(0.0, float(row[field])) for row in subset)

        def ratio(numerator, denominator, subset):
            return round(total(numerator, subset) / max(1.0, total(denominator, subset)), 4)

        result.update(
            frame_difficulty_pairs=len({(row["frame"], row["difficulty"]) for row in data}),
            drivers=dict(Counter(row["style"] for row in data)),
            cohorts={
                f"{difficulty}:{policy}": {
                    "runs": len(group),
                    "boss_clears": sum(int(row["boss_ticks"]) >= 0 for row in group),
                    "victories": sum(row["victory"] == "true" for row in group),
                    "survival_seconds": round(total("ticks", group) / len(group) / 60, 2),
                    "hostile_hit_event_rate": ratio("hostile_hit_events", "hostile_spawns", group),
                    "mean_affordable_at_shops": ratio("affordable", "shops", group),
                    "surrounded_rate": ratio("surrounded", "formation_samples", group),
                    "mean_largest_sector_share": ratio("cluster_total", "formation_samples", group),
                }
                for difficulty, policy in sorted({(row["difficulty"], row["spending"]) for row in data})
                if (group := [row for row in data if row["difficulty"] == difficulty and row["spending"] == policy])
            },
            native_role_metrics_available=any(int(row["decisions"]) >= 0 for row in data),
        )
        fields = ("ticks", "stage", "hits", "hp_lost", "income", "first_coins", "affordable", "buys", "boss_ticks",
                  "step_mean_ns", "step_p95_ns", "decisions", "projectile_checks", "dodge_attempts", "dodges",
                  "interception_attempts", "interceptions", "native_hostile_shots", "native_hostile_hits", "tactical_ns")
        if kind == "ram-combat":
            fields += ("damage_dealt", "effective_dps", "damage_ticks", "shield_uptime",
                       "damage_without_shield", "contested_kick_peak", "kills", "bosses")
            result["frames"] = {
                frame: {
                    "runs": len(group),
                    "alive": sum(row["alive"] == "true" for row in group),
                    "victories": sum(row["victory"] == "true" for row in group),
                    "boss_clears": sum(int(row["boss_ticks"]) >= 0 for row in group),
                    "survival_seconds": round(total("ticks", group) / len(group) / 60, 2),
                    "damage_per_second": round(total("damage_dealt", group) * 60 / max(1.0, total("ticks", group)), 2),
                    "shield_uptime": round(statistics.fmean(float(row["shield_uptime"]) for row in group), 4),
                    "damage_without_shield": total("damage_without_shield", group),
                }
                for frame in sorted({row["frame"] for row in data})
                if (group := [row for row in data if row["frame"] == frame])
            }
    elif kind in CALIBRATION_TASKS:
        result.update(
            frame_difficulty_pairs=len({(row["frame"], row["difficulty"]) for row in data}),
            loadouts=dict(Counter(row["loadout"] for row in data)),
            boss_clears=sum(int(row["boss_ticks"]) >= 0 for row in data),
            alive=sum(row["alive"] == "true" for row in data),
            first_shop_reached=sum(int(row["first_wallet"]) >= 0 for row in data),
            offer_rarities={field.removeprefix("offers_"): sum(int(row[field]) for row in data)
                            for field in data[0] if field.startswith("offers_")},
        )
        fields = ("damage", "fire_rate", "dps", "crit_power", "ram", "drone", "max_hp", "dealt", "shots",
                  "taken", "kills", "income", "first_wallet", "first_affordable", "first_reroll_price",
                  "card_buys", "skill_buys", "rerolls", "first_purchase_stage", "end_stage", "boss_ticks", "boss_income",
                  "crit_chance", "pierce", "regen_ticks")
        if kind == "capacity-combat":
            fields += ("movement", "resistance", "coin_gain", "drone_speed_bonus")
    elif kind == "forge":
        result["goals_met"] = sum(row["achieved"] == "true" for row in data)
        result["duplicate_targets"] = sum(int(row["matches"]) >= 2 for row in data)
        result["by_rarity"] = {}
        for grade in GRADES:
            group = [row for row in data if row["rarity"].lower() == grade]
            if not group:
                continue
            achieved = [row for row in group if row["achieved"] == "true"]
            result["by_rarity"][grade] = {
                "samples": len(group),
                "goals_met": len(achieved),
                "goal_rate": len(achieved) / len(group),
                "duplicate_targets": sum(int(row["matches"]) >= 2 for row in group),
                "mean_gold_when_met": statistics.fmean(int(row["gold"]) for row in achieved) if achieved else None,
                "mean_gems_when_met": statistics.fmean(int(row["gems"]) for row in achieved) if achieved else None,
                "mean_repairs": statistics.fmean(int(row["repairs"]) for row in group),
                "maximum_salvage_ratio": max(float(row["salvage_ratio"]) for row in group),
            }
        fields = ("gold", "gems", "rerolls", "repairs", "cracks", "fills", "durability_used",
                  "unchanged", "initial_modifiers", "final_modifiers", "salvage_gold", "salvage_gems", "salvage_ratio")
    elif kind == "equipment":
        result.update(body_capacity=dict(sorted(Counter((f"{row['body']}:{row['slots']}" for row in data)).items())),
                      nonempty_builds=sum(int(row["slots"]) > 0 for row in data),
                      frames=len({row["frame"] for row in data}),
                      extremes={stat: max(data, key=lambda row: float(row[stat]))
                                for stat in ("damage_pct", "movement_pct", "recovery_pct", "hull_pct")})
        fields = ("damage_pct", "movement_pct", "recovery_pct", "hull_pct", "gun_dps",
                  "ram_impact", "drone_impact", "hp", "movement", "regen_ticks", "pierce")
    elif kind == "loot":
        rarity = Counter(grade for row in data for grade in row["rarities"].split("|"))
        slots = Counter(slot for row in data for slot in row["slots"].split("|"))
        result.update(crate_items=sum(rarity.values()), rarity=dict(rarity), slots=dict(slots),
                      fusion_completed=sum(row["fused"] == "true" for row in data),
                      protection_checks=len(data) * 3, insufficient_wallet_checks=len(data))
        result["products"] = dict(sorted(Counter(row["product"] for row in data).items()))
        result["category_slots"] = {
            category: dict(Counter(slot for row in data if row["category"] == category for slot in row["slots"].split("|")))
            for category in sorted({row["category"] for row in data})
        }
        fields = ("price", "fusion_price", "salvage_ratio")
    elif kind == "pickup":
        result["pickup_count"] = sum(int(row["paid"]) > 0 for row in data)
        fields = ("paid", "ticks", "magnet")
    else:
        stages = sorted({int(row["start_stage"]) for row in data})
        result.update(frame_difficulty_pairs=len({(row["initial_frame"], row["difficulty"]) for row in data}),
                      target_stages=stages,
                      clears=sum(int(row["bosses"]) > 0 for row in data),
                      victories=sum(row["victory"] == "true" for row in data),
                      alive=sum(row["alive"] == "true" for row in data))
        if kind == "boss":
            result["boss_stage_results"] = {
                stage: {"samples": sum(int(row["start_stage"]) == stage for row in data),
                        "cleared": sum(int(row["start_stage"]) == stage and int(row["bosses"]) > 0 for row in data)}
                for stage in stages
            }
        fields = ("dealt", "hits", "coins", "kills", "end_stage", "max_hp", "hp", "training_buys")
    result["metrics"] = {field: numeric(field) for field in fields}
    return result


R5_STAGES = ("stage", "frame", "owned", "capacity", "stage_ranks", "offers", "affordable", "promotion_offers",
             "future", "purchases", "promotions", "rerolls", "free_upgrades", "income", "spent", "coins",
             "dps", "dps_delta", "hp", "max_hp", "cumulative_hits", "boss_ticks",
             "promotion_spent", "rank_spent", "reroll_spent", "legendary_owned", "mythic_owned", "rarity_tracked",
             "free_rerolls", "paid_rerolls")


def r5_stage_report(output, data):
    stage_aggregate = {}
    heads = ("case", "seed", "difficulty", "gear", "policy")
    with (output / "shops.partial").open("w", newline="", encoding="utf-8") as stream:
        writer = csv.writer(stream)
        writer.writerow((*heads, *R5_STAGES))
        with (output / "income-profile.partial").open("w", newline="", encoding="utf-8") as calibration:
            income_writer = csv.writer(calibration)
            income_writer.writerow(("difficulty", "stage", "income"))
            for sample in data:
                for visit in filter(None, sample["shops"].split("|")):
                    row = dict(zip(R5_STAGES, visit.split(":"), strict=True))
                    writer.writerow([*(sample[field] for field in heads), *row.values()])
                    stage = int(row["stage"])
                    if sample["outcome"] != "modeled":
                        income_writer.writerow((sample["difficulty"], stage, row["income"]))
                    stats = stage_aggregate.setdefault(stage, Counter())
                    stats.update(visits=1, eligible=int(row["stage_ranks"]) > 0 or int(row["promotion_offers"]) > 0,
                                 affordable=int(row["affordable"]) > 0, filled=int(row["offers"]) > 0,
                                 cap=int(row["future"]) == 0, promotions=int(row["promotions"]))
    os.replace(output / "shops.partial", output / "shops.csv")
    os.replace(output / "income-profile.partial", output / "income-profile.csv")
    return dict(sorted(stage_aggregate.items()))


def simulate(options, config, generated):
    started = time.monotonic()
    fingerprint, command = artifact(options.out, generated, options.task, options.reference)
    compile_seconds = time.monotonic() - started
    observed = subprocess.check_output([*command, "checksum", options.mode, "0", "0", "0"], text=True).strip()
    if not options.reference and observed != config_checksum(config):
        raise RuntimeError("The JVM balance checksum differs from the requested master's checksum.")
    r5 = options.task in R5_TASKS
    mode = options.variant if r5 else options.mode
    income = options.income_profile.resolve() if options.income_profile else None
    tag = hashlib.sha256(income.read_bytes()).hexdigest()[:12] if income else "rehearsal"
    extra = (options.cohort, str(options.seconds_per_run), str(income) if income else "") if r5 else ()
    suffix = f"-{options.cohort}-{options.seconds_per_run}-{tag}" if r5 else ""
    name = f"{mode}-{options.seed}-{fingerprint[:12]}-{options.task}{suffix}"
    output = options.out / name
    output.mkdir(parents=True, exist_ok=True)
    if options.task in ("full", "quick"):
        counts = {kind: count for kind, count in COUNTS.items()
                  if kind not in (*CALIBRATION_TASKS, "forge", "role-ai", "role-endurance", "progression", "ram-combat",
                                 "ram-regeneration", *R5_TASKS)} if options.task == "full" else {
            "equipment": 360, "combat": 132, "boss": 40, "campaign": 4, "pickup": 132, "loot": 80,
        }
    elif options.task == "economy":
        counts = {kind: options.samples or COUNTS[kind] for kind in ("pickup", "loot")}
    else:
        counts = {options.task: options.samples or COUNTS[options.task]}
    results = {}
    deadline = started + options.time_budget if options.time_budget else None
    with ThreadPoolExecutor(max_workers=options.workers) as workers:
        for kind, count in counts.items():
            phase = time.monotonic()
            shard_folder = output / "checkpoints" / kind
            shard_folder.mkdir(parents=True, exist_ok=True)
            jobs = ((command, kind, mode, options.seed, start, min(start + CHUNK[kind], count), shard_folder, extra, deadline)
                    for start in range(0, count, CHUNK[kind]))
            shards = [item for item in workers.map(make_shard, jobs) if item is not None]
            samples = [row for shard, _ in shards for row in rows(shard)]
            if not samples:
                raise RuntimeError("The study budget expired before a complete shard. Increase --time-budget or resume.")
            report_csv = output / f"{kind}.csv"
            csv_temp = report_csv.with_suffix(".partial")
            with csv_temp.open("w", newline="", encoding="utf-8") as stream:
                writer = csv.DictWriter(stream, fieldnames=samples[0].keys())
                writer.writeheader()
                writer.writerows(samples)
            os.replace(csv_temp, report_csv)
            results[kind] = summary(kind, samples)
            results[kind].update(seconds=round(time.monotonic() - phase, 2),
                                 cached_shards=sum(cached for _, cached in shards), shards=len(shards), scheduled=count)
            if r5:
                results[kind]["stages"] = r5_stage_report(output, samples)
                performance = [match.groups() for shard, _ in shards
                               if (match := re.search(r"R5_WORKER (\d+) (\d+)", shard.with_suffix(".log").read_text()))]
                results[kind]["worker_cpu_seconds"] = round(sum(int(cpu) for cpu, _ in performance) / 1e9, 3)
                results[kind]["max_worker_heap_pool_peak_bytes"] = max((int(heap) for _, heap in performance), default=0)
                results[kind]["scenarios_per_second"] = (
                    round(len(samples) / max(0.01, time.monotonic() - phase), 2)
                    if not results[kind]["cached_shards"] else None)
            print(f"{kind}: {len(samples):,}/{count:,} scenarios in {results[kind]['seconds']:.2f} s", flush=True)
    report = {"configuration": str(options.config) if not options.reference else options.reference, "config_checksum": observed, "source_fingerprint": fingerprint,
              "mode": mode, "seed": options.seed, "workers": options.workers,
              "compile_or_cache_seconds": round(compile_seconds, 2), "results": results}
    if r5:
        report.update(cohort=options.cohort, seconds_per_run=options.seconds_per_run, income_profile=tag)
    if options.against:
        baseline = load(options.against)
        if baseline["seed"] != options.seed:
            raise ValueError("Comparative runs must use the same seed.")
        if r5 and (any(baseline.get(field) != report[field] for field in ("cohort", "seconds_per_run", "income_profile"))
                   or baseline["results"].get(options.task, {}).get("sample_fingerprint") !=
                   results[options.task]["sample_fingerprint"]):
            raise ValueError("R5 comparison requires identical case IDs, seeds, cohort, time cap and income profile.")
        report["comparison"] = {
            kind: {metric: round(value["mean"] - baseline["results"][kind]["metrics"][metric]["mean"], 4)
                   for metric, value in result["metrics"].items() if metric in baseline["results"][kind]["metrics"]}
            for kind, result in results.items()
            if kind in baseline["results"] and result["samples"] == baseline["results"][kind]["samples"]
        }
    atomic_text(output / "report.json", json.dumps(report, indent=2) + "\n")
    notes = ["# TESSEL balance simulation", "",
             f"Mode `{mode}`, seed `{options.seed}`, {options.workers} workers.",
             f"Balance checksum `{observed}`.",
             f"Native Kotlin preparation took {compile_seconds:.2f} seconds.", "",
             "| Suite | Samples | Wall seconds | Cached shards |",
             "|---|---:|---:|---:|"]
    notes.extend(f"| {kind} | {value['samples']:,} | {value['seconds']:.2f} | {value['cached_shards']} |"
                 for kind, value in results.items())
    if report.get("comparison"):
        notes += ["", "## Mean change versus the paired baseline", "", "| Suite | Metric | Delta |", "|---|---|---:|"]
        for kind, metrics in report["comparison"].items():
            notes.extend(f"| {kind} | {metric} | {value:+.4f} |" for metric, value in metrics.items())
    if r5:
        result = results[options.task]
        notes += ["", "## Campaign measurements", "",
                  ", ".join(f"{key}: {value:,}" for key, value in result["outcomes"].items()),
                  f"Engine ticks: {result['ticks']:,}.",
                  f"Worker CPU: {result['worker_cpu_seconds']:.2f} seconds.",
                  f"Largest worker's sum of JVM heap pool peaks: {result['max_worker_heap_pool_peak_bytes']:,} bytes.", "",
                  "| Stage | Visits | Eligible action | Affordable offer | Filled shelves | Fully exhausted | Promotions bought |",
                  "|---|---:|---:|---:|---:|---:|---:|"]
        for stage, row in result["stages"].items():
            if stage in (1, 6, 10, 14, 20, 25, 30, 40, 49, 50):
                notes.append(f"| {stage} | {row['visits']:,} | {row['eligible']:,} | {row['affordable']:,} | "
                             f"{row['filled']:,} | {row['cap']:,} | {row['promotions']:,} |")
        notes += ["", "Each denominator counts visits reaching that shop. Rehearsal models run zero combat ticks.",
                  "A victory or defeat is an ended engine campaign. A timeout only reached the case's tick budget.",
                  "The per-case CSV has seeds and outcomes. Shops.csv contains progression and combat measures per visit."]
    elif "forge" in results:
        notes += ["", "## Forge outcomes by rarity", "",
                  "| Rarity | Goal rate | Gold when met | Gems when met | Repairs | Maximum resale share |",
                  "|---|---:|---:|---:|---:|---:|"]
        for grade, row in results["forge"]["by_rarity"].items():
            gold = "—" if row["mean_gold_when_met"] is None else f"{row['mean_gold_when_met']:.2f}"
            gems = "—" if row["mean_gems_when_met"] is None else f"{row['mean_gems_when_met']:.2f}"
            notes.append(f"| {grade.title()} | {row['goal_rate']:.1%} | {gold} | {gems} | "
                         f"{row['mean_repairs']:.2f} | {row['maximum_salvage_ratio']:.1%} |")
        notes += ["", "Cost means in this table cover successful goals only. The CSV includes all attempts.",
                  "The pilot fills empty slots, locks matching rolls, and risks cracks at zero durability.",
                  "It spends at most 60 rerolls on one target stat. Common and Uncommon seek one, higher tiers seek two."]
    else:
        notes += ["", "Combat uses the native 60 Hz simulation. Wave and boss scenarios have time caps.",
              "Boss rehearsal estimates earlier stage income using the existing planner. Campaign pilots are synthetic.",
              "The baseline mode limits equipment builds to the original six slots. This experiment measures game behavior on the JVM."]
    atomic_text(output / "report.md", "\n".join(notes) + "\n")
    print(output / "report.md")
    return report


def screen_progression(options, config, generated):
    """Compare the verified production feature variants without touching master JSON."""
    candidate = copy(options)
    candidate.task = "progression-fast"
    candidate.against = None
    if candidate.time_budget:
        candidate.time_budget /= 4
    screen = {}
    fingerprint = None
    for candidate.variant in ("baseline", "promotion", "affinity", "combined"):
        result = simulate(candidate, config, generated)["results"]["progression-fast"]
        if fingerprint is not None and result["sample_fingerprint"] != fingerprint:
            raise ValueError("The study budget produced different case coverage across variants. Resume with more time.")
        fingerprint = result["sample_fingerprint"]
        window = [row for stage, row in result["stages"].items() if 6 <= stage <= 40]
        visits = sum(row["visits"] for row in window)
        groups = result["cohorts"].values()
        reached = sum(group["reached_20"] for group in groups)
        capped = sum(group["cap_by_20"] for group in groups)
        screen[candidate.variant] = {
            "trajectories": result["samples"],
            "shop_visits_6_to_40": visits,
            "meaningful_visit_fraction": sum(row["eligible"] for row in window) / max(1, visits),
            "affordable_visit_fraction": sum(row["affordable"] for row in window) / max(1, visits),
            "not_capped_by_20_fraction": 1 - capped / max(1, reached),
            "mean_promotions": result["metrics"]["promotions"]["mean"],
        }
    dimensions = ("meaningful_visit_fraction", "affordable_visit_fraction", "not_capped_by_20_fraction")
    likely = [name for name, value in screen.items() if not any(
        name != other and all(alternate[key] >= value[key] for key in dimensions) and
        any(alternate[key] > value[key] for key in dimensions)
        for other, alternate in screen.items()
    )]
    output = options.out / f"progression-screen-{options.seed}-{config_checksum(config)[:12]}"
    output.mkdir(parents=True, exist_ok=True)
    atomic_text(output / "report.json", json.dumps({
        "seed": options.seed, "screen": screen, "pareto_variants": likely,
    }, indent=2) + "\n")
    print(output / "report.json")


def optimize(options, config):
    """Matched Monte Carlo screen for crate-only changes. Native shortlist validation uses --config."""
    origin = [config["arsenal"]["rarity"][grade] for grade in GRADES]
    count = options.samples or 200_000
    rng = random.Random(options.seed)
    roll_histogram = Counter(rng.randrange(1, 101) for _ in range(count))
    candidates = []
    for rare_shift in range(4):
        for epic_shift in range(3):
            odds = origin.copy()
            odds[0] -= rare_shift + epic_shift
            odds[2] += rare_shift
            odds[3] += epic_shift
            if odds != sorted(odds, reverse=True):
                continue
            cumulative = 0
            totals = []
            for weight in odds:
                totals.append(sum(roll_histogram[n] for n in range(cumulative + 1, cumulative + weight + 1)))
                cumulative += weight
            expected_grade = sum(i * value for i, value in enumerate(totals)) / count
            # Favor wider access to additional slots while limiting modifier inflation and holding top-tier chances.
            if expected_grade > .88:
                continue
            candidates.append({"odds": dict(zip(GRADES, odds)), "rare_or_better": sum(totals[2:]) / count,
                               "epic_or_better": sum(totals[3:]) / count, "mean_grade": expected_grade})
    candidates.sort(key=lambda item: (-item["rare_or_better"], item["mean_grade"]))
    if not candidates:
        raise ValueError("No candidate passed the mean-grade guardrail.")
    output = options.out / f"optimization-{options.seed}-{config_checksum(config)[:12]}"
    output.mkdir(parents=True, exist_ok=True)
    atomic_text(output / "sweep.json", json.dumps({"samples_per_candidate": count, "candidates": candidates}, indent=2) + "\n")
    with (output / "sweep.csv").open("w", newline="") as stream:
        writer = csv.writer(stream)
        writer.writerow((*GRADES, "rare_or_better", "epic_or_better", "mean_grade"))
        for candidate in candidates:
            writer.writerow((*candidate["odds"].values(), candidate["rare_or_better"], candidate["epic_or_better"],
                             candidate["mean_grade"]))
    config["arsenal"]["rarity"] = candidates[0]["odds"]
    generate(config, load(SCHEMA))
    atomic_text(output / "candidate.json", json.dumps(config, indent=2, ensure_ascii=False) + "\n")
    print(f"Screened {len(candidates)} candidates with {count:,} matched draws each. Shortlist: {output / 'candidate.json'}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("task", choices=("quick", "full", "economy", "optimize", "progression-optimize", "telemetry-import", *COUNTS))
    parser.add_argument("--config", type=Path, default=ASSET)
    parser.add_argument("--out", type=Path, default=ROOT.parent / "Builds/Balance")
    parser.add_argument("--mode", choices=("base", "garage"), default="garage")
    parser.add_argument("--against", type=Path)
    parser.add_argument("--reference", help="Historical Git commit for comparative benchmarks")
    parser.add_argument("--seed", type=int, default=20261210)
    parser.add_argument("--samples", type=int)
    parser.add_argument("--workers", type=int, default=min(4, os.cpu_count() or 1))
    parser.add_argument("--variant", choices=("baseline", "promotion", "affinity", "combined"), default="baseline")
    parser.add_argument("--cohort", choices=("stratified", "empty", "team"), default="stratified")
    parser.add_argument("--seconds-per-run", type=int, default=2100)
    parser.add_argument("--time-budget", type=float)
    parser.add_argument("--income-profile", type=Path)
    parser.add_argument("--telemetry", type=Path, action="append", default=[])
    options = parser.parse_args()
    if options.task == "telemetry-import":
        if not options.telemetry:
            parser.error("Pass --telemetry once for each journal or exported ZIP.")
        from import_telemetry import import_journals
        try:
            report = import_journals(options.telemetry, options.out)
        except (ValueError, OSError, zipfile.BadZipFile) as error:
            parser.error(str(error))
        print(f"Imported {len(report['runs'])} run(s) and {report['calibration_rows']} income observations.")
        return
    if options.telemetry:
        parser.error("--telemetry is available only for telemetry-import.")
    if not 1 <= options.workers <= 8 or options.samples is not None and options.samples < 1:
        parser.error("Use positive sample counts and 1–8 workers.")
    if not 1 <= options.seconds_per_run <= 3600 or options.time_budget is not None and (
        not math.isfinite(options.time_budget) or options.time_budget <= 0
    ):
        parser.error("Use 1–3600 game seconds per run and a positive study time budget.")
    if options.reference and options.task not in ("forge", *CALIBRATION_TASKS, *R5_TASKS, "role-ai", "role-endurance", "progression",
                                                  "ram-combat", "ram-regeneration"):
        parser.error("--reference is only available for comparative benchmarks")
    options.out = options.out.resolve()
    options.config = options.config.resolve()
    options.out.mkdir(parents=True, exist_ok=True)
    config = load(options.config)
    generated = generate(config, load(SCHEMA))
    if options.task == "optimize":
        optimize(options, config)
    elif options.task == "progression-optimize":
        screen_progression(options, config, generated)
    else:
        simulate(options, config, generated)


if __name__ == "__main__":
    main()
