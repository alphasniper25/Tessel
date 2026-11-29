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
