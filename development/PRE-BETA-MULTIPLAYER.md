# Pre-beta multiplayer campaign compatibility

Source baseline `5aaa063` recorded the local Build 101 candidate. The original two-phone report did not include both installed build numbers or the tester save. Source inspection identified a separate failure that affects clean installs too. Fresh co-op and rematches reset the world without enabling the expanded tree. The world required a single player, the guest shop packet transmitted only the first 31 upgrade slots and omitted the expanded flag, and hosted checkpoints selected the same 31-slot layout. The reset alone cannot fix any of those paths.

Current campaign hosts enable the expanded tree before starting or rematching, freeze each player's preset and apply it to that seat. Guests receive current tree flags, ranks, caps, metrics and equipment opportunities from the host, plus the visual loadouts when the run starts. Training rooms retain their loaned setup. Current hosted checkpoints preserve each seat's purchases and equipment. Legacy hosted checkpoints remain identifiable and require a new room for the current campaign.

Contracts use the existing personal catalog. Host validation ties the choice to the current shop stage, the connected seat, the offer schedule and campaign eligibility. A player's choice applies to their own movement, damage, incoming hits and local campaign receipt. The host can restore active personal contracts from new hosted checkpoints. The catalog has no shared enemy or arena modifier that calls for a team contract vote. Arena leaderboard payout policy is independent of these local campaign receipts.

## Compatibility matrix

| Peers or transport | Expected behavior |
|---|---|
| Current host and guest | Inner Android Wire 40 plus the current lobby rules marker. The guest requires a confirmed lobby status before the first START. |
| Wire 39 host or guest | Update-required rejection at lobby synchronization. The Android relay client also rejects a mismatched inner frame before handing it to the game. |
| Current app with older hosted checkpoint | Old upgrade count is recognized. The lobby rejects starting that stale hosted run. |
| Frozen relay | Relay v2 and outer routing 36 stay in place. The outer envelope contains the allowed routing type and an opaque inner Wire 40 message. |
| Current app after one-time reset | New room starts with the current tree and the active preset from the new local profile. Physical-device reset and multiplayer combinations are part of release acceptance. |

## Verification and release gate

The Build 90 verifier deliberately pins Android client files alongside the frozen services. It reports the intended Wire 40 changes in `CampaignMessages.kt`, `ClientSession.kt`, `HostSession.kt`, `LobbyReady.kt`, `Protocol.kt`, `Wire.kt` and `CoopLobby.kt`. The owner authorized updating those seven Android pins after reviewing the Wire 40 changes. The checker still requires exact hashes for all protected files. The original manifest and frozen Ubuntu and relay pins remain in place.

The server tree remains `35a52c62c5f0e286441f59f40205856e9185f7b2`, accounts `10f1dd237eba68e9e6ce6a3bc358a77d81afea5e`, and lobbies `6fe66d596d2a41f42520b09f683f675e95b0edc6`. The diff from `5aaa063` for `server/`, `accounts/`, `lobbies/`, `.github/` and Android `RelayTransport.kt` is empty. The frozen production Ubuntu services were outside this change.

Use the direct native JVM checks for tree, packet, save, seat, and contract behavior, and the pinned TLS loopback fixture for relay transport. These complement the release gate. Release acceptance still requires physical phones for both host directions, Nearby and online joins, mixed installed builds, reconnect, saved-run resume, reset profiles, and Rammer controls and contact visuals.
