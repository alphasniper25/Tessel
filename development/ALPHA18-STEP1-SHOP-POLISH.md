# Alpha.18 step 1 — source-only shop polish

Baseline: Build 47, commit 0a0326dc97dd75106ede6b749cafb4e892ef9972. No APK, no version-code change, no signing, no ads, gems, leaderboard or expanded passive implementation.

- Only the connected upgrade shop is reachable. Legacy ShopPanel and offer engine retained; the original preference is ignored. Arsenal and boss reward cards remain.
- Frame-only geometry, circular sectors with more compact reserve paths, stable rank IDs and camera. Stage/mission-locked ranks remain visible, dimmed. Full overview when zoomed, tap to navigate, and Offers shortcut. Exact before/after forecasts and lock/buy transactions retained. Vector glyphs and purchase pulse.
- Standalone Ram Damage is melee-only. Saved Basic purchases return actual recorded spend on restore, once. Old mixed Titan Plating remains a valid health+retaliation upgrade; no broad rebalance in this step.
- Existing passive graph untouched. Same shop price/rarity rules and three offers; new features deferred.
- Tests: all 33 frame catalogs, overlap and stable geometry, fit/overview/resize, old preference cannot reach cards, existing shop and passive tests. CI runs unit tests and native previews only. No APK job in this branch.
