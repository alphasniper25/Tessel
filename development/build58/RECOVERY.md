# Build 58 recovery report

## Reproduction

The reference phone build came from `78d73c75d4fbc0da168b5dbf7c121e4c0ba8d2d3`. On that exact source a two-seat World probe held guest fire for 180 stationary samples, killed a real Gyre through the host damage handler and observed one personal kill, one team boss and **no task receipt**. The fresh settings object had rewarded continues disabled. The production MainActivity creates the game view using the activity itself, so the normal provider factory receives an Activity. The Build 57 defeat panel disabled its only ad control in the off state. Infinite Gold or Gems prevented the campaign ID needed to open that panel. A normal loss also skipped the only receipt call. These reproduce distinct code paths. The owner’s original device settings and save were unavailable.

## Combat accounting

| Event | Metric and boundary |
|---|---|
| Host enemy death | One personal enemy defeat for the credited seat. Bosses are included. Escapes and despawns contribute zero. |
| Host boss death | One team boss per genuinely participating seat. A boss entering, changing phases or summoning escorts contributes zero. |
| Participation | Movement, manual local fire/ability or remote fire/ability during FIGHT/CLEAR supplies activity samples. Host-confirmed personal damage, a kill or a revive qualifies a shorter encounter for objective credit. A previously active player can finish downed. XP retains the configured 120-sample threshold. |
| Shop or final victory | Cumulative stage totals settle. A clear can add one stage and exact-frame XP. The terminal phase also drives the menu when the visual event buffer is full. |
| Wipe or ordinary defeat | A partial receipt commits earned kills and bosses without stage or XP. Declining, timing out or reopening the same receipt cannot add them twice. End-of-run settlement retries the last receipt and field-guide totals inside the same account transaction. A failed disk write schedules up to three bounded retries using the original run and receipt. |
| Field guide | Spawn and kill callbacks bypass the visual/sound queue. Negotiated peers receive team discoveries and per-type host counts. A per-stage maximum prevents a replay adding the same deaths twice. The existing terminal cause records who killed that player. |
| Historical accounts | V8 progression, earned balances, claims, cosmetics and equipment retain their original fields. Historical runs did not store all missing event IDs. No retrospective boss credit was fabricated. |

The simulated ten-boss regression uses the real World spawn, damage and death implementation with deterministic high damage. It expects **10 bosses, 20 personal enemy defeats and 5 stage clears** across ten encounters, five partial losses, duplicate control packets and reloads. The firing seat changes among Twin, Overseer and Rammer. This scenario checks attribution and settlement. The existing weapon, drone, ram and final Core simulations exercise combat mechanics separately.

The new control kinds extend the 36-byte campaign message; an explicitly advertised capability enables richer receipts. The optional field-guide message has a version, campaign ID, stage, species mask and bounded counters. With the present 32 species it is 95 bytes. The journal holds 32 campaigns and reserves 64 species slots per run. V57 peers keep their prior clear receipts and field-guide fallback. Exact counter recovery on a disconnected legacy peer is unavailable. No per-tick relay or save-slot format changed.

## Rewarded ads

The normal defeat panel offers **Watch test ad · Continue** and **End run** even with inventory unavailable. The first tap when off opts into consent processing. The player taps again when ready to display the Google sample. Settings exposes a separate diagnostic placement. Consent changes and no-fill are visible, stale displays cannot resolve newer choices, and optional shop ads use a separate placement with a persisted one-use nonce. Shop test payout is **30 Gold, twice per UTC day**, configured in balance JSON. A dismissal, load, click or diagnostic impression pays zero. Infinite-wallet claims are disabled. Device UTC remains untrusted alpha time.

An infinite-wallet or forced developer solo run uses a disposable continue journal. It can exercise revive without minting ranked currency, XP or task progress. The production debug adapter uses Google's sample rewarded unit and UMP. Automated fixtures exercise delivery order, dismissal, duplicate claims, real defeat transitions and the wallet boundary. A phone still needs to verify an actual Google creative, regional consent, background/foreground behavior during that creative and a two-device ad continue.

[Rewarded ads](https://developers.google.com/admob/android/rewarded) · [Google demo units](https://developers.google.com/admob/android/test-ads) · [UMP](https://developers.google.com/admob/android/privacy) · [Server-side verification](https://developers.google.com/admob/android/ssv)

## Supply Depot

The Build 56 left category rail, wallet header, product artwork and card-level purchase controls are back. Featured stock has a four-hour timer. Catalog browsing filters by equipment channel. Owned finishes remain browsable and equippable from the garage once a rotation expires. Cash previews and disconnected ad offers were removed.

The 24 authored finishes retain IDs 100–123. Immutable recipe version 1 adds IDs 124–219, with 12 per slot across eight slots. Each recipe combines a bounded motif, geometric detail and palette. New equipment uses dedicated fixed-size words; the legacy multiplayer appearance still uses its original encoding. Store, garage and local combat call the same FinishArt renderer. Legacy remote peers display the original base appearance. Future recipe changes need a new ID range. Do not repurpose existing descriptors. Standard recipes cost 120 Gold, Fine recipes 165 Gold, and Rare recipes 3 Gems. At checkout the account validates the offer, window, currency, price, ownership and wallet atomically. The regression visits 240 windows and buys, equips and reloads every finish. Physical size, projectiles and hitboxes stay in the simulation.

## Account and friends

Profile and Play Together use the real Android Credential Manager client. The separate service verifies the Google token, consumes its once-only nonce, issues an expiring app session and stores friends in SQLite. The Android integration test runs the production HTTPS client against the Python service on loopback using a private test CA and injected identities. The independent verifier test signs real test JWTs and passes them through Google's verifier. Named local runs, aliases, NFC, Nearby and the relay operate independently. Roster-only guest names never establish a verified identity. The recent list suppresses repeated name-only suggestions without linking them to a saved alias.

The [Ubuntu setup guide](../../accounts/README.md) includes the public SHA-1 extracted from the original signed Build 57 APK, OAuth registration, permissions, backup and restore. The staging ZIP contains executable source, a launcher, dependency lock and tests. An approved HTTPS origin and Google OAuth audience are required for real sign-in. No live deployment took place.
