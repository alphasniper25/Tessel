# TESSEL
Read [CURRENT.md](CURRENT.md) for the active checkpoint. Use [PROJECT-MAP.md](PROJECT-MAP.md) to locate owners and load only the relevant spec or skill.

## Permanent constraints

- Keep native Kotlin and Compose, landscape layouts, TESSEL's original geometric art, MIT license and upstream attribution. Reuse the renderer, balance engine and pooled deterministic 60 Hz simulation. Keep cosmetics visual and developer runs isolated from real rewards and saves.
- Preserve the server, accounts, lobbies, transport, TLS defaults, Nearby/NFC, Android game wire and protected CI/deployment files. Keep equipment solo-only pending approved compatibility work. Use the frozen loopback fixture for local checks. Require authorization for live probes. Run `python -B tools/check_tessel.py` around affected work and preserve its expected hashes.
- Preserve stable serialized IDs, existing saves, purchases, wallets, equipped cosmetics and tank progress. Preserve backward readers and test migration, interrupted writes and replay where relevant. Require owner authorization for destructive migrations and incompatible protocol changes.
- Code and local tests are the default. A request to make a TESSEL APK authorizes signing it, pushing its source checkpoint and publishing it to the existing GitHub Experimental updater channel, unless the owner specifies local-only delivery. Preserve the prior build as a rollback release and verify the published update. Merging, other channels and device or server deployment need separate authorization.
- For an Experimental update keep `com.kreatonik.tessel.debug`, the original pinned signer and an increasing version code. Use the local release gate in `tools/tessel.ps1`. Keep keys and passwords out of Git, logs, shared archives and CI. A matching signature is required for an in-place update.

## Working rhythm

- Start with focused `rg` searches and read the actual entry point. Batch independent checks. Keep success output short and retain full failure diagnostics locally. Update CURRENT when the checkpoint or next useful action changes.
- Prefer one editor for a small fix. For independent work, use one coordinator and up to three workers. Agree interfaces and file ownership first. Isolate simultaneous edits in separate worktrees and integrate centrally. Share prior findings and recheck the changed ranges.
- Run targeted tests for small changes, including affected compatibility or security coverage. Run full validation at integration milestones and before approved releases. See [the workflow guide](development/CODEX-WORKFLOW.md) for commands.
