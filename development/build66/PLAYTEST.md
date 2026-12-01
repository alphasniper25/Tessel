# TESSEL alpha.18.18 · Build 66

## Tank progression

Basic now visibly branches to Twin, Machine Gun, Sniper and Rammer on a fresh save. Choose a tank to follow its discovered descendants. Select its crest for the ability or a training node for that stat. The XP bar and level stay visible while inspecting upgrades. Playing a frame to level 2 earns its research unlock and the first free training point. Gems can unlock it earlier, buy ranks directly or finish a partially earned level. Each level gives one training point and level 10 opens manual prestige. Existing purchases and XP use their original save IDs.

## Multiplayer regression

The packaged alpha.18.6 build is 54, commit `3314525e1e5e19fd4ab00d36c5cddf03ef7708e3`. Its complete server tree and the Build 65 server tree match (`35a52c62c5f0e286441f59f40205856e9185f7b2`). The relay transport, public endpoint and pinned certificate also match. Subsequent Android code began sending standalone campaign (16), encounter (17) and research gate (18) frames. An isolated room on the old relay closed immediately on the campaign capability request.

Build 66 uses the supported player action for campaign readiness, gate announcements and the ad decision. The host includes per-seat campaign and encounter updates in reliable world snapshots. The Android lobby requires matching gameplay rules on all phones. A background probe reports status while the Create and Join buttons can attempt a real connection on an active network. Local discovery starts when Android grants the required permissions. On Android 12 the location request now includes both coarse and fine permissions.

## Team defeat

On a campaign wipe, each participating player gets the optional rewarded continue. A solo run needs one reward. A co-op run needs every player. The host freezes the roster and commits the continue once, after receiving all rewards for the same run and attempt. A decline, disconnect or expired vote ends the run. A successful vote restores the team in the same encounter. The signed test app uses the rewarded test ad placement.

## Verification

Run the Android regression suite against the frozen server with `python3 -B tools/test_frozen_relay.py ./gradlew --no-daemon testDebugUnitTest`. This opens a temporary loopback TLS gateway with its own test certificate and runs the Android host and guest through room creation, joining, locking and team defeat. The harness checks the complete server tree against Build 54. The relay suite can run independently with `python3 -Bm unittest discover -s server`.

The public endpoint did not complete a verified connection from the build environment. The original host's service state and a physical two-phone Nearby session remain unverified. No live server access or deployment is required for this client patch.

Build 66 verification recorded 532 passing Android tests and five skipped scenarios. The real Android game host and guest connected to a local pinned-HTTPS copy of the Build 54 gateway. Unanimous rewards revived both pilots, a declined vote ended the run, and a disconnect after an earned reward canceled revival. The 13 original server checks and four balance configuration checks passed. The signed APK has package ID `com.kreatonik.tessel.debug`, version code 66 and SHA-256 `94f2c2e6a9e117bcef0aa01914f13db926c5dffacac74cecceebae73e37ae55d`. Its certificate matches the existing TESSEL test signer.
