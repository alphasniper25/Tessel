# TESSEL project map

## Start with the area you are changing

Android paths below are relative to `app/src/main/kotlin/dev/david/tessel/`. Tests mirror those packages under `app/src/test/kotlin/`.

| Area | Start here |
|---|---|
| Home, settings, developer menus, game navigation | `MainActivity.kt`, `ui/TesselApp.kt`, `ui/screens/` |
| Equipment, market, fusion, challenges | `core/equipment/`, `platform/store/ArsenalStore.kt`, `ui/screens/ArsenalScreen.kt`, `ArsenalMarketplace.kt` |
| Solo shop, training, passives | `core/sim/Shop.kt`, `core/equipment/ArsenalRunProgress.kt`, `ui/screens/AbilityRankShop.kt`, `ArsenalRunScreens.kt` |
| Combat, bosses, rendering | `core/sim/`, `core/content/`, `platform/game/` |
| Saves and Gold transactions | `core/stats/Ledger.kt`, `core/sim/Checkpoint.kt`, `platform/store/LedgerStore.kt`, `SoloSaves.kt`, `CoopSave.kt` |
| Network contract | `core/net/`, `platform/net/`, `server/`, `lobbies/`, `tools/check_tessel.py` |
| Test APK updater | `platform/update/`, `tools/tessel.ps1`, the release skill |
| Balance and deterministic simulation checks | `app/src/main/assets/balance/data.json`, `tools/balance/`, [simulation guide](development/SIMULATION_GUIDE.md) |

Use the [MVP spec](development/TESSEL-2.0-MVP.md) for gameplay changes and the [tracker](development/ARSENAL-MVP-TRACKER.md) for prior evidence. Open [the workflow guide](development/CODEX-WORKFLOW.md) for local commands and benchmark details. Old root instructions are available through `git show d3a20be:AGENTS.md`. The protected `server/AGENTS.md` is a historical service handoff to consult only for authorized server work.

Project skills live in `.agents/skills/` and specialist roles in `.codex/agents/`. The project worker limit is set in `.codex/config.toml`.
