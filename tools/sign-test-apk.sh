#!/usr/bin/env bash
# Sign a TESSEL playtest with its permanent key. Provide the previously distributed APK to check upgrade compatibility.
set -euo pipefail
if (( $# < 4 || $# > 5 )); then
    echo "Usage: $0 input.apk test-keystore alias output.apk [previous.apk]" >&2
    exit 2
fi
input=$1; keystore=$2; alias=$3; output=$4; previous=${5:-}
sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
tools=${TESSEL_BUILD_TOOLS:-${sdk:?Set ANDROID_SDK_ROOT or TESSEL_BUILD_TOOLS}/build-tools/37.0.0}
root=$(cd "$(dirname "$0")/.." && pwd)
version=$(sed -nE 's/^ *versionCode = ([0-9]+)$/\1/p' "$root/app/build.gradle.kts")
name=$(sed -nE 's/^ *versionName = "([^"]+)"$/\1/p' "$root/app/build.gradle.kts")
pin=9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19
[[ -n "$version" && -n "$name" && ! -e "$output" ]]
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cert() {
    "$tools/apksigner" verify --print-certs "$1" | sed -nE 's/^.* certificate SHA-256 digest: ([[:xdigit:]]+)$/\1/p' | sort -u
}
badging() {
    "$tools/aapt" dump badging "$1" | sed -n '1p'
}
if [[ -n "$previous" ]]; then
    [[ "$(cert "$previous")" == "$pin" ]]
    old=$(badging "$previous")
    [[ "$old" == "package: name='com.kreatonik.tessel.debug' "* ]]
    old_code=$(sed -nE "s/.*versionCode='([0-9]+)'.*/\1/p" <<< "$old")
    [[ -n "$old_code" && "$version" -gt "$old_code" ]]
fi
password=()
if [[ -n "${TESSEL_SIGN_PASSWORD_FILE:-}" ]]; then
    password=(--ks-pass "file:$TESSEL_SIGN_PASSWORD_FILE")
fi
"$tools/apksigner" sign --ks "$keystore" --ks-key-alias "$alias" "${password[@]}" --out "$tmp/signed.apk" "$input"
[[ "$(cert "$tmp/signed.apk")" == "$pin" ]]
[[ "$(badging "$tmp/signed.apk")" == "package: name='com.kreatonik.tessel.debug' versionCode='$version' versionName='$name' "* ]]
cp "$tmp/signed.apk" "$output"
if command -v sha256sum >/dev/null; then sha256sum "$output"; else shasum -a 256 "$output"; fi
