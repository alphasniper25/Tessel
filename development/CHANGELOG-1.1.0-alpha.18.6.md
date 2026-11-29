# Alpha.18.6 / reserved Build 54 — Phase 1
Source-only stability pass. See ROADMAP-ALPHA18.6.md for detailed implementation, acceptance criteria and deferred phases.
- Developer infinite-wallet switches, zero all/single starting upgrades, plain shop preview without forced reward selector; all-bosses solo sandbox.
- Full arena clear before shop, quiet 3-second delay, coins collectable during delay. Existing final victory and wave timer remain.
- Fixed pinned server identity supplied by owner, automatic online hub probe/retry, saved host checkpoint panel, large six-character field, keyboard resize.
- Idle menu timing pulse without moving pilot; reset interpolation jitter around menus. Explicit ready/unready, no automatic reversal from duplicate command. Existing local radio/relay framing unchanged.
- Source regression and screenshots requested; not yet physically verified. Real disconnection root cause may require later relay reconnection changes. No APK authorized.

## Tasks 2–4 — Evolution previews, menu and Logbook
- Task 2: upright preview geometry based on actual weapon mounts, larger evolution portraits; all 33 variants verified locally, native screenshot suite passed. No combat changes.
- Task 3: home order Daily Rewards → Progression → Tank Garage → Statistics → Logbook → Shop. Account progression title matches navigation.
- Task 4: landscape-only Logbook with wider list grid, compact filters, split-pane diagrams/statistics and combat previews. Remove Gem purchase entry and callbacks only; no ownership changes. Tank research implementation preserved for future separate tree.
- Credits: Kirigito Studios featuring Pacaco (joint development); special thanks to David Steenvoorden for the original idea and prototype. Updated home header, Settings, README and credit assertions. Original prototype attribution, copyright and MIT license retained. No APK.

## Tasks 5–6 — Major passive gates and separate tank research
- Seven independent Gold repeat tracks at all six original sector ends; eight Gold upgrades per Gem-unlocked layer. Keep old four track IDs/counters, v6 ledger reads v1–5 and adds 24 bytes for three new tracks. Refresh/expansion efficiency lowers account Gem layer costs, Fortune increases earned account Gold, Trade reduces account repeat-rank Gold prices; provisional account-only design to preserve game wire 36 and server v2. Existing damage, rate, repair and movement combat factors unchanged. Deep ranks bounded in displayed windows; effective bonuses cap at 255 ranks.
- Tanks replaces Frontier, opening a dedicated landscape map of all 33 stable root cells. Discover tanks in real play, buy research roots with Gems (atomic family+frame gateway if missing), reveal three starter choices, then connected descendants. Manual pan/zoom, tank arrows, Fit all, focused branch windows, legacy family access. No research remains in Logbook. Existing abilities and unlock IDs remain; ability expansion and JSON tuning next. Source-only checks; no APK.

## Task 7 — Tank ability progression and mastery
- 96 sequential ability ranks for each of 33 tanks. Existing rank 1–3 IDs remain; rank-three projectile interception is preserved. Three-second timed assist at entry, up to 60 seconds with extensive investment; recovery after effect, maximum theoretical duty cycle 38.5%. Ram pulse has bounded radius, knockback and damage. Automatic attack remains free for drones; early Focus/Guard are 4/5 Gems, drone ability rank 1 is 3 Gems; manual Focus obeys directional command.
- Active effects: standard/multibarrel damage, rapid firing rate, precision range, heavy shell power, drone impact, ram pulse. Minor first-rank bonuses, diminishing strength returns. Six existing family groups/individual frames retain unique names and independent ranks. Active effects and rank ranges are provisional, not verified by real runs.
- Three new repeatable stat lanes per frame, 8 layers × 8 ranks, all Gem funded; gate grants no combat effect. Existing legacy nodes and save IDs retained. Frame-specific stat ceilings increase to 32% (standard) / 16% (signature) before diminishing returns, effective count capped at 64; shared and general percentages unchanged. Legacy research benefits are rebalanced upward; initial abilities intentionally weaker. Existing profile/ledger/checkpoint layout and relay v2/wire 36 bytes unchanged; all phones should use the same eventual client update (older clients cannot read ability ranks >3).
- Research references: Brawl Stars repeatable cooldown gadgets (https://support.supercell.com/brawl-stars/en/articles/gadgets-4.html); Warframe separate duration/strength/efficiency (https://wiki.warframe.com/w/Abilities); Diep.io community discussion of manual drone control and automation (https://www.reddit.com/r/Diepio/comments/nff2ae). Used as design inspiration, not copied rules. Provisional prices need economy simulation and player validation.
- Source-only validation. No APK or remote server changes.

## Task 8 — Centralized balance configuration

- Added the schema-version-1 balance asset, deterministic generator, typed Kotlin bindings and build-time validation. Android and headless simulations consume the same data.
- Migrated 2,026 adjustable fields across seven domains. The four future systems have reserved, inactive settings. The field inventory identifies compatibility constraints, conditional fields and remaining source constants.
- All 27,360 golden rows matched the Task 7 core. The seeded campaign, frame, economy and stage audit outputs also matched byte for byte. A populated ledger, co-op checkpoint and game-wire snapshot retained identical serialized bytes.
- Guarded coin credits and reroll arithmetic at extreme integer values. Repaired two historical test fixtures and gave the Logbook layout and tank pane separately addressable semantics for its existing test.
- Reproduced a 64,058-coin Reserve Drive. Its locked price persisted through stage change, reroll and checkpoint restoration. The player's changing-lock report and broader affordability work remain on Phase 2B. [Comparison](balance/COMPARISON.md) · [Verification](balance/VERIFICATION.md)
