"""Validate and summarize local TESSEL campaign journals."""
import csv
import json
import math
import re
import zipfile
from collections import Counter, defaultdict
from contextlib import closing, contextmanager
from pathlib import Path
from statistics import median
from uuid import UUID

MAX_LINE = 65_536
MAX_SEGMENT = 9 * 1024 * 1024
MAX_ARCHIVE = 42 * 1024 * 1024
EVENTS = set("""
start resume end assisted stage input damage_out damage_in ram_contact regeneration combat_delta
income enemy_hit enemy_killed player_hit player_down ability revived boss_in boss_down stage_clear
shop shop_intent purchase skill_purchase reward_selected heal reroll checkpoint checkpoint_queued summary
xp_awarded level_up sp_awarded xp_snapshot_received skill_attempt skill_applied skill_rejected
""".split())
TERMINAL = {"victory", "death", "save_exit", "exit"}


def integer(value, minimum=0):
    return type(value) is int and value >= minimum


def identifier(value):
    return isinstance(value, str) and str(UUID(value)) == value


@contextmanager
def streams(path):
    if path.suffix.lower() == ".zip":
        with zipfile.ZipFile(path) as archive:
            entries = archive.infolist()
            if not entries or len(entries) > 24 or sum(e.file_size for e in entries) > MAX_ARCHIVE:
                raise ValueError(f"{path.name}: archive exceeds journal limits")
            if len({entry.filename for entry in entries}) != len(entries) or any(
                entry.file_size > MAX_SEGMENT or not re.fullmatch(r"[a-f0-9-]{36}_[a-f0-9-]{36}\.jsonl", entry.filename)
                for entry in entries
            ):
                raise ValueError(f"{path.name}: invalid journal entries")
            def members():
                for entry in entries:
                    with archive.open(entry) as stream:
                        yield entry.filename, stream
            with closing(members()) as opened:
                yield opened
    else:
        def member():
            if path.suffix.lower() != ".jsonl" or path.stat().st_size > MAX_SEGMENT:
                raise ValueError(f"{path.name}: expected a bounded .jsonl journal")
            with path.open("rb") as stream:
                yield None, stream
        with closing(member()) as opened:
            yield opened


def reject_constant(value):
    raise ValueError(f"invalid numeric constant {value}")


def number(value):
    return type(value) in (float, int) and math.isfinite(value)


def read_segment(stream, member, source):
    rows = []
    cursor = 0
    while raw := stream.readline(MAX_LINE + 1):
        try:
            if len(raw) > MAX_LINE or not raw.endswith(b"\n"):
                raise ValueError("invalid or unterminated record")
            row = json.loads(raw, parse_constant=reject_constant)
            if not isinstance(row, dict) or set(row) != {"schema", "run", "segment", "seq", "event", "stage",
                                                          "tick", "at_ms", "data"}:
                raise ValueError("invalid record fields")
            if row["schema"] != 1 or type(row["schema"]) is not int:
                raise ValueError("unsupported schema version")
            if not identifier(row["run"]) or not identifier(row["segment"]):
                raise ValueError("invalid journal identity")
            if member and member != f'{row["run"]}_{row["segment"]}.jsonl':
                raise ValueError("journal identity does not match archive entry")
            if not integer(row["seq"], 1) or row["seq"] != len(rows) + 1 or not integer(row["tick"], cursor):
                raise ValueError("invalid sequence or decreasing simulation tick")
            if not integer(row["stage"], 1) or not integer(row["at_ms"]) or not isinstance(row["data"], dict):
                raise ValueError("invalid stage, clock, or data")
            event = row["event"]
            if event not in EVENTS:
                raise ValueError("unknown event")
            if (not rows) != (event in {"start", "resume"}):
                raise ValueError("invalid segment boundary")
            if rows and (rows[-1]["event"] == "end" or any(row[key] != rows[-1][key] for key in ("run", "segment"))):
                raise ValueError("record after segment end or mixed identities")
            data = row["data"]
            if event in {"start", "resume"} and (
                data.get("role") not in {"solo", "host", "client"}
                or type(data.get("assisted")) is not bool
                or not all(isinstance(data.get(key), str) and data[key] for key in
                           ("difficulty", "frame", "source", "balance_checksum", "ruleset"))
                or not isinstance(data.get("gear"), list)
                or data.get("input_hz") not in (5, 10)
                or not integer(data.get("build"), 1)
            ):
                raise ValueError("invalid segment metadata")
            if event == "income" and not integer(data.get("amount")):
                raise ValueError("invalid income")
            if event == "end" and not isinstance(data.get("outcome"), str):
                raise ValueError("invalid segment outcome")
            rows.append(row)
            cursor = row["tick"]
        except (ValueError, KeyError, TypeError) as error:
            raise ValueError(f"{source}, record {len(rows) + 1}: {error}") from error
    if not rows:
        raise ValueError(f"{source}: empty journal")
    return rows


def import_journals(paths, output: Path):
    segments = {}
    duplicates = 0
    for path in paths:
        with streams(path) as sources:
            for member, stream in sources:
                rows = read_segment(stream, member, path.name)
                key = rows[0]["run"], rows[0]["segment"]
                previous = segments.get(key, [])
                overlap = min(len(previous), len(rows))
                if previous[:overlap] != rows[:overlap]:
                    raise ValueError(f"{path.name}: conflicting records for segment {key[1]}")
                duplicates += overlap
                if len(rows) > len(previous):
                    segments[key] = rows

    groups = defaultdict(list)
    for (run, _), segment in segments.items():
        groups[run].append(segment)

    stage_totals = defaultdict(Counter)
    runs = []
    shops = []
    profiles = defaultdict(list)
    for run, segments in sorted(groups.items()):
        segments.sort(key=lambda rows: (rows[0]["at_ms"], rows[0]["seq"], rows[0]["segment"]))
        events = Counter()
        income = Counter()
        closed = set()
        outcomes = []
        assisted = False
        authoritative = True
        xp_campaign = False
        dropped = 0
        cohort = set()
        for rows in segments:
            start = rows[0]["data"]
            authoritative &= start["role"] in {"solo", "host"}
            assisted |= start["assisted"] or start.get("cataclysm_prototype") is True
            cohort.add((start["build"], start["source"], start["balance_checksum"], start["ruleset"]))
            frame = start["frame"]
            loadout = json.dumps(start["gear"], sort_keys=True, separators=(",", ":"))
            seen_stages = set()
            for row in rows:
                event, stage, data = row["event"], row["stage"], row["data"]
                events[event] += 1
                xp_campaign |= event in {"xp_awarded", "xp_snapshot_received", "sp_awarded", "level_up", "skill_applied"} or (
                    event == "shop" and bool(data.get("xp_ranks"))
                )
                if event == "stage" and isinstance(data.get("frame"), str):
                    frame = data["frame"]
                group = (start["difficulty"], frame, loadout, stage, start["role"])
                metrics = stage_totals[group]
                if group not in seen_stages:
                    seen_stages.add(group)
                    metrics["segment_visits"] += 1
                if event == "stage_clear":
                    metrics["clears"] += 1
                if event == "end" and data.get("outcome") == "death":
                    metrics["deaths"] += 1
                if event in {"income", "damage_out", "damage_in", "regeneration"} and number(data.get("amount")):
                    metrics[event] += data["amount"]
                if event in {"purchase", "skill_purchase", "reroll", "heal", "ram_contact"}:
                    metrics[event + "_count"] += 1
                if event in {"level_up", "xp_snapshot_received", "skill_attempt", "skill_applied", "skill_rejected"}:
                    metrics[event + "_count"] += 1
                if event == "xp_awarded" and integer(data.get("xp_milli"), 1):
                    metrics["xp_milli_awarded"] += data["xp_milli"]
                if event == "sp_awarded" and integer(data.get("amount"), 1):
                    metrics["sp_awarded"] += data["amount"]
                if (event == "skill_applied" and integer(data.get("sp_before")) and integer(data.get("sp_after"))
                        and data["sp_before"] > data["sp_after"]):
                    metrics["sp_spent"] += data["sp_before"] - data["sp_after"]
                if event == "shop" and data.get("availability") == "effective_cap":
                    metrics["exhausted_shop_snapshots"] += 1
                if event == "input" and number(data.get("vx")) and number(data.get("vy")):
                    metrics["speed_sum"] += math.hypot(data["vx"], data["vy"])
                    metrics["speed_samples"] += 1
                if event == "income":
                    income[stage] += data["amount"]
                elif event == "stage_clear":
                    closed.add(stage)
                elif event == "assisted":
                    assisted = True
                elif event == "shop":
                    shops.append(dict(run=run, stage=stage, difficulty=start["difficulty"],
                                      frame=data.get("frame"), coins=data.get("coins"),
                                      availability=data.get("availability"), authority=start["role"],
                                      gear=json.dumps(start["gear"], separators=(",", ":"))))
            end = rows[-1]["data"] if rows[-1]["event"] == "end" else {}
            outcomes.append(end.get("outcome", "open"))
            lost = end.get("dropped_events")
            dropped += lost if integer(lost) else 0
        metadata = segments[0][0]["data"]
        # A retired early segment, overlapping checkpoints, and mid-run capture each bias calibration.
        continuous = segments[0][0]["event"] == "start" and segments[0][0]["stage"] == 1 and not any(
            later[0]["tick"] < earlier[-1]["tick"] for earlier, later in zip(segments, segments[1:])
        )
        eligible = authoritative and not assisted and not dropped and not xp_campaign and continuous and len(cohort) == 1 and all(
            outcome in TERMINAL for outcome in outcomes
        )
        if eligible and closed:
            profiles[next(iter(cohort))].extend(
                (metadata["difficulty"], stage, income[stage]) for stage in sorted(closed)
            )
        runs.append(dict(run=run, segments=len(segments), outcome=outcomes[-1], events=dict(events),
                         eligible=eligible, assisted=assisted, authoritative=authoritative, xp_campaign=xp_campaign,
                         dropped_events=dropped, difficulty=metadata["difficulty"], frame=metadata["frame"],
                         gear=metadata["gear"], cohort=sorted(cohort)))
    calibration = profiles[next(iter(profiles))] if len(profiles) == 1 else []
    by_stage = defaultdict(list)
    for difficulty, stage, amount in calibration:
        by_stage[difficulty, stage].append(amount)
    output.mkdir(parents=True, exist_ok=True)
    with (output / "income-profile.csv").open("w", newline="", encoding="utf-8") as file:
        writer = csv.writer(file)
        writer.writerow(("difficulty", "stage", "income"))
        writer.writerows(calibration)
    with (output / "telemetry-shops.csv").open("w", newline="", encoding="utf-8") as file:
        writer = csv.DictWriter(file, fieldnames=("run", "stage", "difficulty", "frame", "coins",
                                                "availability", "authority", "gear"))
        writer.writeheader()
        writer.writerows(shops)
    stage_rows = []
    for (difficulty, frame, loadout, stage, authority), metrics in sorted(stage_totals.items()):
        speed = metrics.pop("speed_sum", 0) / metrics["speed_samples"] if metrics["speed_samples"] else None
        stage_rows.append(dict(difficulty=difficulty, frame=frame, gear=json.loads(loadout), stage=stage,
                               authority=authority, mean_speed=speed, metrics=dict(metrics)))
    report = dict(schema=1, runs=runs, stages=stage_rows, duplicate_records=duplicates, calibration_rows=len(calibration),
                  mixed_calibration_builds=len(profiles) > 1, income=[
                      dict(difficulty=key[0], stage=key[1], samples=len(values), median=median(values))
                      for key, values in sorted(by_stage.items())
                  ])
    (output / "telemetry-report.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    return report
