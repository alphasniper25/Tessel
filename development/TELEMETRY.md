# Playtest telemetry

In the debug app, open **Developer → Tools → Playtest telemetry** and select **Record new runs**. Recording is off by default. Choose 5 or 10 Hz before starting a campaign. The recorder tracks a campaign from its next start or checkpoint resume. **Stop recording** ends the current segment and preserves it for review. **Delete recordings** ends capture and removes retained journals and cached exports after confirmation.

The recorder writes schema 1 JSONL asynchronously to app-private storage. It includes a salted anonymous campaign ID, a segment ID, the app build, source revision, ruleset, balance checksum, difficulty, and local loadout types and affinities. Events include shop offers and purchases, stage and checkpoint changes, local controls and movement, and combat counters. Solo and co-op hosts record their own seat's authoritative data. Guests record their own input and host-reported local-seat state, with shop requests labeled as intent. Test and assisted runs, including Cataclysm, are labeled. Each journal is bounded to about 8 MiB, and the app retains up to 24 closed segments and 32 MiB of closed journals. Abrupt process termination can lose the final buffered records. The next launch recovers the valid prefix and marks the segment incomplete.

The journals contain gameplay activity and wall-clock timestamps. They contain no account, player name, device ID, relay identity, authentication data, or connection address. The game has no telemetry upload. **Share a recording** lets you select a retained run, prepares its ZIP and opens the Android share chooser so you can select the destination. For a terminal or checkpoint trace, export after closing the run.

## USB collection

With USB debugging enabled and trust approved on the tester's phone, first list journal names from the installed debug package.

```powershell
adb shell run-as com.kreatonik.tessel.debug ls files/telemetry
```

Copy a selected journal while recording is stopped. Python keeps the raw bytes intact on Windows.

```powershell
python -c "import subprocess; f=open('playtest.jsonl','wb'); subprocess.run(['adb','exec-out','run-as','com.kreatonik.tessel.debug','cat','files/telemetry/YOUR_JOURNAL.jsonl'],stdout=f,check=True)"
```

## Balance Lab

```powershell
python -B tools/balance/simulate.py telemetry-import --telemetry playtest.jsonl --telemetry tessel-telemetry-RUN.zip --out ../Builds/Balance/Telemetry
```

Repeat `--telemetry` for more inputs. Imports validate schema, segment identity, bounds, and record order. Repeated exports of the same valid prefix merge into one segment. Conflicting records fail validation. `telemetry-report.json` reports each anonymous run's outcome, source cohort, event counts, and stage income medians. `telemetry-shops.csv` lists captured shops with local loadout and availability. `income-profile.csv` is suitable for the existing R5 `--income-profile` option after review. Calibration includes fully observed stage-clear income from clean authoritative runs with no dropped events. Import one build/ruleset cohort at a time for calibration. Sampled inputs help inspect play but are too coarse for exact deterministic replay.

For packaged or detached builds, pass `-PtesselSourceRevision=<git SHA>` to Gradle to record the packaged source revision. In a checkout, the build resolves its current Git revision.
