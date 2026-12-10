---
name: tessel-release
description: Prepare or verify an explicitly authorized TESSEL test release and owner-signed update.
---

# Release

Read the authorization, signing and compatibility rules in AGENTS.md. Use `tools/tessel.ps1 SigningCheck` and the existing Release mode for the authorized candidate. Reuse an already validated signed candidate when its app source is unchanged. Compare package, pinned original cert and increasing integer versionCode against the previous signed APK. A mismatched signer requires a verified private save backup before any authorized uninstall.

For Experimental, push the source checkpoint, preserve the previous build at its original source under a rollback release, and publish `tessel-test-experimental` as a prerelease with one versioned APK, `release.json`, `SHA256SUMS`, and `CHANGELOG.md`. Verify the original app's updater discovers the new version and that the public download matches the manifest and GitHub's SHA-256 digest. Keep the Play package on its separate signing and update path.
