# TESSEL Alpha.18.9 · Build 57

Build 57 is a source playtest checkpoint on `test/alpha18.9-playtest-polish`. The starting specification is commit `9d47234f4d4b8a86d9a0af0ba195dfede15200ae`. Native before captures use its Build 56 implementation. The last signed playable baseline is `a149e78d7415d1f0f001c3aa52e326c44a95d99f`.

[Native gallery](GALLERY.md) · [Balance and economy](BALANCE.md) · [Run storage and optional services](SERVICES.md) · [Machine audit output](audit.txt) · [Owner's specification](../PLAYTEST-POLISH-WORK-PLAN.md)

## Source checkpoints

- [Retired card and mission gates](https://github.com/alphasniper25/Tessel/commit/ae315c3d8426a2a79ac63fdb18ef377982e8037f)
- [Campaign journal, research, workshop and hosted runs](https://github.com/alphasniper25/Tessel/commit/a1957fe0f5307363a57d6f54884e1906edc50b1e)
- [Native test coverage and decision hardening](https://github.com/alphasniper25/Tessel/commit/e3ff5fc91ef3aa224ccc72de6f07b12f6d06ecf2)
- [Tier pacing, native combat and atomic settlement](https://github.com/alphasniper25/Tessel/commit/be86f7121eec68bc91dc669e672b36cb719176dd)
- [Test wallet isolation and room invitation checks](https://github.com/alphasniper25/Tessel/commit/202469c73a87206f418f0016c17b350c18b8e80d)
- [Exact-frame stat pages and missing research markers](https://github.com/alphasniper25/Tessel/commit/1583f58073da216fd608a992d3b3b7f540524f96)

## Playtest changes

| Area | What to try |
|---|---|
| Home and Garage | Tap the central tank. Select an owned tile to equip it. Select a locked tile to see its appearance and find that exact item in the Shop. The Default look action clears extended finishes. Character selection stays separate from in-run evolution. |
| Logbook | Browse Tanks, Enemies and Perks, then open a discovered entry. The native combat demos use the game's geometry. The eight former mission upgrades enter ordinary compatible offers. Stock IDs, ranks, rarity restrictions and quotes survive. |
| General research | Complete the original 60 nodes, seven tracks, 16 active ranks and two gates per track. Review missing counts, highlight remaining nodes on the map, cancel the confirmation, then confirm once. Core ownership and other permanent systems survive. |
| Tank research | Fit the starter graph, expand a family and select its root. Inspect exact-frame XP and paged base/researched values. Bright prerequisite segments and support ports connect the evolution backbone through local neighborhoods. |
| Prestige and developer tools | At level 10, an owned tank root may prestige. It retains permanent licenses and shared research. Buy all appears in unlocked debug tooling, requires both temporary wallets, respects prerequisites and creates persistent local test purchases. |
| Rewards | Daily Rewards opens Daily. Rewards opens Tasks. Milestones can be claimed again once the next cumulative threshold is met. Rewards are deposited in the account wallet. |
| Shop and combat | Browse permanent stock or one four-hour window. The 24 new finishes use eight visual channels. Gold and Gem pack previews remain disabled. Low effects suppress combat bursts. |
| Defeat | End the run immediately or, on an eligible debug build, opt in to a sample rewarded continue. In co-op the host collects individual decisions before resuming earned seats. |
| Play Together | Name a run during match preparation. Resume or rename one of five local hosted saves. Join a real match before saving a recent player as a friend. Share the running lobby's current code through Android. |

## Verification and interpretation

The local full regression completed **476 Android tests, zero failures and zero skips** with the opt-in balance and Logbook profile flags enabled. The relay suite passed 13 tests. All four Python schema test groups passed, including invalid-field subcases. Debug and release Kotlin compiled. The branch workflow independently runs its Android regression, native screenshot suite, standalone balance verifier and relay tests. [Source-only branch CI](https://github.com/alphasniper25/Tessel/actions/workflows/source-test.yml?query=branch%3Atest%2Falpha18.9-playtest-polish).

The full Android source suite runs under Java 21 with Android API 37 compilation and Robolectric Android 35 native graphics for the new screen tests. The suite includes receipt replay, exact-frame XP, level 9/10, save migration and corruption, wallet/receipt concurrency, stale catalog quotes, duplicate names, consent-adapter callback ordering and local campaign gate tests. The native suite separately exercises real Compose controls and a deterministic two-seat world. The rewarded choice gallery uses a controlled provider state. It does not represent actual ad inventory.

The independent Kotlin verifier checks unchanged frame, ability, research, campaign, enemy and pricing goldens, and decodes captured historical ledger, checkpoint and snapshot fixtures. The new availability rules can deliberately select a different offer for the same seed. Newly generated shop saves still restore the locked item and exact quote. The stage 45 / 46 pricing probe is unchanged at 64,058 frozen and 68,862 after unlocking. Twelve deliberately changed JSON fields reached production callers. The general fixture measured 186 nodes and 426 edges, with zero crossings or occlusions. All 37 macro connections in the full tank fixture passed the node and edge checks.

Native previews cover 914 × 411 dp and 640 × 320 dp account menus, plus the existing research, battle and Logbook galleries. The render and heap timings in the audit are workstation measurements. Production inventory, signed upgrades on physical phones, GPU frame time, OS background behavior and simultaneous multi-phone transport have not been measured in this checkpoint.

## Playtest on hardware

1. Keep a separate disposable test account for developer bulk purchases. First load an account upgraded from Build 56, including its existing Gold, Gems, last daily claim, owned frames and a locked offer. Check an untouched old solo save and one old hosted save.
2. On a short landscape phone, follow Home → tank → Garage → locked finish → Shop, buy/equip one affordable finish, then use system Back. Check accessibility font scaling, camera cutouts, combat silhouette, reduced effects and battery cost.
3. Compare two exact frames across an evolution. Clear an active stage, reload its checkpoint, check XP and claim a reward twice. Reach level 10, cancel, confirm, then verify other frames and permanent licenses.
4. With sample consent and test inventory, cover refusal, no-fill, offline, returning from an ad and closing the activity. In solo verify the stage, enemies, coins, HP and invulnerability after a reward. Never enter publisher credentials for this exercise.
5. Use two physical phones on Nearby, then the configured TLS endpoint. Change readiness, return to original seats, fill five saves, rename and delete a single entry. Exercise one earned/one decline, disconnect, host background, timeout and process death. Check that stale invitations disappear and a downed host can still drive the simulation.
6. Record phone model, Android version, refresh target, CPU/GPU frame timings, battery and saved-slot/receipt state. Keep relay deployment and release packaging for separately authorized work.
