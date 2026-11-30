# Account and service boundaries

## Storage and migration

Ledger v8 appends a 1,404-byte bounded account journal to v7. Earlier readers preserve v1–v7 ownership, original account balances, carried research, previous prestige, purchased techniques and original appearances. The new block reserves 64 integer frame slots, eight finish selections, a separate ownership bitset, monotonic UTC window state, daily/milestone claims and 32 campaign receipts. An open receipt stores the latest committed stage, host UUID, seat consumption, frozen defeat and eligibility flags. The eviction policy prefers terminal entries and protects checkpoint IDs from the five solo and five hosted save slots while the account is mounted. The account store serializes confirmed transactions, syncs a sibling temporary file and acknowledges the rename. An unreadable original is backed up before replacement. Historic counters and wallet caps use bounded arithmetic.

| Measured fixture | Encoded bytes |
|---|---:|
| Empty v8 ledger | 2,496 |
| All frame research | 95,875 |
| 16,384 historical IDs and 200 runs | 1,571,739 |
| Conservative maximum ledger estimate | 1,668,480 of 2,097,152 |
| Captured expansion profile | 239 |
| Eight-seat expanded unwrapped checkpoint | 4,560 |
| Tracked checkpoint envelope | 19 additional |
| Eight-seat stress snapshot | 24,147 of 32,768 |
| Optional versioned campaign control | 36 |

Checkpoints from unranked test wallets remain marked across process restarts. A tracked checkpoint wraps the original TC payload in a versioned envelope. Legacy unwrapped saves retain their original decoder and bytes. Resuming a legacy checkpoint establishes a deterministic initial campaign identity. A new run uses a random UUID. Rewards are local account data, and guest awards arrive only from the host in the optional control extension. Capability negotiation keeps stock wire-36 inputs and snapshots compatible. A party with an older peer skips the team continue decision. Extended finish slots are local presentation only. Legacy body/paint/turret/skin appearance packing is unchanged.

New hosted saves use individual UUID-named atomic records containing the checkpoint and display metadata together. The newest valid row is the default after restart. Continuing uses the chosen checkpoint and existing seat mapping. Creation/last-played time, original transport and participants are stored locally. Completion and abandonment remove just that slot. Terminal statistics remain in the ordinary ledger. At capacity a fresh campaign is refused. A valid old coop.save becomes Returning Crew; its deterministic import ID makes a retry safe, and the original is retained as coop.save.migrated. Invalid data is quarantined and partial sibling writes are ignored. Host-local names are bounded Unicode text, never file paths, room keys or identities.

## Rewarded continues

Debug builds reference Google Mobile Ads 25.5.0 and UMP 4.0.0 with Google's sample app and rewarded test unit. Release compiles a disabled provider. The setting defaults off. UMP is refreshed before loading and the provider rechecks permission to request ads before showing. AD_ID is removed from the debug merged manifest. Rewarded dismissal alone cannot authorize a continue. Generation tokens, a one-shot delivery latch, the host's current attempt and the durable per-seat receipt protect retries. Failed or canceled display leaves the End run action available. The host's deadline runs outside the render loop; a background decision pulse services host snapshots or guest idle packets without advancing combat.

On a valid earned decision, only earned, connected seats regain half health with short protection. The frozen world, encounter clock, RNG, enemies, wallet and equipment stay in memory. Remote client callbacks in this alpha are untrusted. A co-op campaign that uses such a continue is unranked for subsequent account progression and terminal payouts. Earlier legitimate stage receipts remain. A lost process cannot reconstruct transient encounter state. A pre-defeat checkpoint for that encounter cannot restart it or award it again. A later valid checkpoint from resumed play can continue normally. Device time and the guest's local account are not adversary-resistant.

Before production an owner would need a real publisher configuration, audience and regional privacy decisions, review of SDK/data disclosures and test-device results. A trusted backend would need authenticated player/run/seat bindings and verified, signed Google SSV callbacks, deduplicated by transaction ID. The current local service is intended for playtest evaluation. Currency ads and cash packs have no purchase implementation.

[Google rewarded ads](https://developers.google.com/admob/android/rewarded) · [UMP for Android](https://developers.google.com/admob/android/privacy) · [Server-side verification](https://developers.google.com/admob/android/ssv)

## Friends and invitations

Host-side recents use an install-local salted digest of the stable seat ID. Guests receive names from the roster and use per-encounter keys, which keeps same-name strangers separate. This also means a returning guest-side label may appear twice. Only actual started matches produce recents. Saving a friend, adding an alias, removing a record and blocking a suggestion are explicit local actions. The host can find saved runs by participant and see an identified teammate's associated saves. The share sheet and copy code use the current room. Neither feature delivers a message to another user's account.

| Future option | Integration and privacy decisions |
|---|---|
| Google Play Games Services | Player sign-in and the consented Play Games friends list could provide discovery. Check roster visibility and permissions. TESSEL-specific invites, blocks and expiring room tokens still need a trusted owner. |
| Firebase Auth plus a game-owned directory | Play Games can be a Firebase sign-in provider. Store requests, bilateral acceptance, per-user blocks and optional presence under authenticated service rules. Budget for abuse controls, deletion and operational ownership. |
| Existing relay | The current transport routes room traffic. An invite code, display name or install seat is insufficient proof of account identity. Authenticated social storage would be a separate deployment decision. |

The SocialDirectory interface reserves request/answer, presence, invite, block and deletion operations. A future provider should use expiring invitation tokens, enforce block lists on both ends, rate-limit lookups/requests per account and server, avoid unsolicited presence and implement account erasure. No contacts permission, account upload, online presence or authenticated friend service is activated.

[Android Play Games server access](https://developer.android.com/games/pgs/android/server-access) · [Play Games data disclosures](https://developer.android.com/games/pgs/data-collection) · [Firebase Auth with Play Games](https://firebase.google.com/docs/auth/android/play-games)

## Art attribution

The hangar plate, medal/crest/contract glyphs, trim, livery, charms and muzzle/impact/trail/destruction/drone motifs were authored in this change for TESSEL using Compose Canvas and Android Canvas paths. Garage and combat share FinishArt and existing TankArt geometry. Thirty-six reusable burst slots cap concurrent decorations, with low effects available. No external artwork, textures, font downloads or ad creative were bundled. These source additions use the repository's [MIT license](../../LICENSE). The Kirigito Studios, Pacaco and David Steenvoorden credits remain in the game.
