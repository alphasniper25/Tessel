# TESSEL alpha 18.27 · Build 75

## Tank tree and battle controls

Choose one of the three modes on each unlocked tank’s core in the tank tree. That choice follows the tank through the campaign. Evolving uses the mode already chosen for the new tank. Changes made in the tree apply to the next run. Drone commands are also chosen before launch. The Mothership’s default Guard + Assault still divides its fleet between escorts and attackers.

Tap the equipped ability in combat to activate it. It stays ready until the player taps, including after a full recharge. Taps during the active window or cooldown do not queue a use. Field Repair waits for a tap while the hull is damaged. The battle HUD and layout editor offer Pause and Ability. Existing placements for both carry over.

## Co-op and saves

Use Build 75 on every phone in a room. The host checks the player, frame, match state and timers on each activation request and ignores retired mode-switch messages. The run carries the tank tree choices for every frame. Saved campaigns retain their tank modes. Earlier checkpoints lacked per-frame drone commands and resume with the default command until a new run uses the tree selection.

## Verification

The full Android unit suite ran with the isolated Build 54 TLS relay. Of 585 tests, 580 passed and five opt-in tests were skipped. Coverage included the offline button handler from ready through two manual activations, a guest repairing at stage 41, HUD touch input, the three mutually exclusive modes for all 33 frames, rejected co-op mode changes and a drone command restored from a saved co-op loadout. Seven lobby directory tests and four balance tooling tests passed. The balance probes and mutation checks also passed. Hardware installation and a two-phone playtest remain unverified.

The signed playtest package is com.kreatonik.tessel.debug, version 1.1.0-alpha.18.27, version code 75. Android build tools verified APK signatures v2 and v3, ZIP alignment, the package ID and the same certificate as distributed Build 74.

- APK SHA-256 `b396a711899ec9214da5e37555ae2199871125e9e7c0a5d385444367d45ef6eb`
- Test certificate SHA-256 `9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19`
