# TESSEL R2 Hermes rankings handoff

The Android baseline for this handoff is `409fa23` (Experimental Build 100). The R2 archive contains [the v0.2 proposal](IDENTITY-RANKINGS-CONTRACT-V0.2.md). The Hermes TESSEL backend response archive and a frozen staging contract are still pending. The TankForge Hermes starter archive is a different game's room and movement prototype without accounts, rankings or rewards. The historical TESSEL Hermes relay handoff in `6dbb05c` covers the relay.

## What the repository currently supports

- [The account staging service](../accounts/README.md) implements Google nonce exchange, an internal account ID and expiring bearer sessions, plus social and purchase operations. The documented loopback service is on port 8872. Its deployment and external route are unverified. Keep `tesselAccountOrigin` and `tesselGoogleAudience` for their existing account configuration.
- Android's existing `RankingsPreview` decoder accepts revision `0.2`, explicitly labeled test data and disabled rewards. The current rankings screen opens with an unavailable state by default. Offline campaigns and saves remain usable without an account or rankings connection.
- The relay and lobby transports are independent of this workstream. No staging access, deployment or reward activation took place during this review.

## What Hermes should return

1. Provide the exact TESSEL backend source commit and frozen contract revision, migration history, service and proxy compatibility notes, plus the approved staging HTTPS origin and request prefix. Supply configuration names and defaults only. Keep credentials, account data and signing material out of the archive.
2. Provide response and request schemas and sanitized JSON fixtures for identity, board selection and cursor pagination, finalized placement, run submission and reward claims. Include bearer scope and expiry behavior, error/retry semantics and bounds, UTC period boundaries, and a stable public player ID mapped to the existing authenticated identity. Specify which operations are public, authenticated or staging-only.
3. Specify independent read, submission and payout gates, and report which staging features are actually validated. Include ranked ticket and replay or authoritative scoring requirements, loadout validation, supported build/rules/catalog versions, and the agreed scoring, placement, tie and eligibility rules.
4. Provide migration, backup, recovery and rollback instructions, with test evidence for expired auth, malformed input, unsupported versions, cursor and UTC boundaries, repeat submissions, concurrent and repeated claims, and service outages. Document the immutable reward entitlement ID and retry payload so Android can apply the payload and its receipt together in one local durable write.

Once Hermes and the owner confirm the revision, Android can test it with the shared fixtures and then use authorized staging test identities. Keep rewards disabled until staging demonstrates credible scoring, trusted loadouts and idempotent claims and the owner approves activation. No profile or board response grants local currency or gear.
