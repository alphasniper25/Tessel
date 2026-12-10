---
name: tessel-release
description: Prepare or verify an explicitly authorized TESSEL test release and owner-signed update.
---

# Release

Read the signing and compatibility rules in AGENTS.md. Use `tools/tessel.ps1 SigningCheck` and the existing Release mode only for the authorized candidate. Compare package, pinned original cert and increasing integer versionCode against the previous signed APK. A mismatched signer requires a verified private save backup before any authorized uninstall. Preserve SHA256SUMS, release metadata and changelog. Experimental uses the owner repo's `tessel-test-experimental` prerelease with one versioned APK asset and a matching GitHub SHA-256 digest. Verify those fields before distribution. Keep the Play package on its separate signing and update path.
