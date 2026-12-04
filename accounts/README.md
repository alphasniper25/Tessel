# TESSEL account staging service

The account service owns friend codes, relationships, blocks, presence preferences and revocable sessions. The existing relay and local save slots operate independently. Signing in sends no wallet, inventory, room history, contact book, email or install identifier. Local account deletion leaves gameplay saves on the phone.

## Google Cloud and Android

1. Configure a Google OAuth consent screen and the staging test users. Create an Android OAuth client for `com.kreatonik.tessel.debug`. The original signed Build 57 test APK has certificate SHA-1 **34:43:C2:DE:A6:15:6D:3F:80:89:72:06:3E:23:53:58:BC:83:AD:D6**. Verify the actual signer with `apksigner verify --print-certs TESSEL-alpha18.9-build57-SIGNED.apk`. SHA-256 is `9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19`. A developer signing with a different local key needs a separate Android client for that certificate. Register release separately.
2. Create a Web application OAuth client in the same Cloud project. Its **client ID** is the server audience. The mobile client sends a server-generated nonce to Credential Manager. It exchanges Google's signed ID token for a TESSEL session over HTTPS. No client secret belongs in Android.
3. Set the Gradle properties `tesselAccountOrigin` to the approved HTTPS origin and `tesselGoogleAudience` to the web client ID outside source control. Unconfigured builds explain setup in Profile and Play Together → Friends. Standard Android CA and hostname verification applies. Use a valid CA-issued staging domain. Redirects are disabled. The existing relay certificate pin does not configure accounts.

## Ubuntu handoff

Requires Python 3.12 and an unprivileged service identity with a private writable data directory. The packaging step installs nothing on any server.

```sh
python3 -m venv .venv
. .venv/bin/activate
python -m pip install -r requirements.lock
python -B -m unittest -v test_service
```

After the owner approves staging, keep a private copy of `env.example` outside the source tree, replace both example values, and export them into the service environment. Run `./run-staging.sh` as the service account. Gunicorn listens only on 127.0.0.1:8872. Use a separately approved HTTPS reverse proxy with access logs that exclude credentials, bodies and headers. Preserve the original relay configuration. The service treats the immediate peer as the public auth throttle key, so clients behind one proxy share its 25/minute authentication budget. Size and rate limits also apply at the service. Monitor 429 and 503 counts before changing limits.

## Storage, recovery and privacy

Schema 1 uses SQLite WAL, foreign keys and serialized transactions. The startup check rejects an unknown schema. Back up before any version change. Run `python backup.py /absolute/source.sqlite /private/new-backup.sqlite`. To restore, stop the account process, preserve its current database and sidecar files together, then copy the validated backup into a fresh private directory and point the service at it. Verify with `PRAGMA integrity_check` and start on loopback. Backups contain account data and must follow a documented retention/deletion policy.

Nonce TTL is five minutes. A valid exchange consumes it once, maps Google's verified subject to a random internal ID and returns a 12-hour bearer. Only its hash is persisted on the server. Android encrypts it with a Keystore AES-GCM key in private non-backup storage. Social accounts can hold up to 100 relationships including pending requests. Incoming requests need explicit acceptance. Presence requires opt-in, is visible only to friends and expires after 90 seconds without a list refresh. A block deletes any relationship and prevents lookup or new requests in both directions. Share active room invites using the game's existing Android chooser. Invitees still join through the normal lobby.

The service accepts POST JSON at `/v1/challenge`, `exchange`, `list`, `lookup`, `code`, `request`, `accept`, `decline`, `cancel`, `remove`, `block`, `presence`, `logout` and `delete`. Only challenge and exchange are public. A GET request never mutates state. The unit suite uses local identities, and a generated RSA certificate with Google's official verifier. No Google account is required for it.

[Android Credential Manager](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation) · [Google server verification](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token)


### TESSEL Premium

The Android shop accepts the Google Play subscription product `tessel_premium` and its auto-renewing monthly base plan `monthly`. The intended US base price is $9.99. The storefront displays the actual localized recurring price from Google Play. Inactive product listings and unconfigured test builds show no purchase button.

Set `TESSEL_PLAY_PREMIUM_ENABLED=1` only for a package with a tested Play listing and developer API access. The service verifies the Play state, plan, wallet and paid-through time on each renewal of the one-hour game benefit. It acknowledges a new subscription through the publisher API. Pending payments, account hold, expiry and revoked access grant no lease. Progress and the two welcome liveries persist. The app rechecks an active purchase on resume and before a lease expires. Reinstall testing must cover restoration of the original wallet, and cancellation must be tested with Google Play license testers before enabling checkout for players.
