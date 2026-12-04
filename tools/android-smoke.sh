#!/usr/bin/env bash
# Launch, exercise and relaunch the same installed copy with its existing data.
set -euo pipefail
package=${2:-com.kreatonik.tessel.debug}
adb install -r "$1"
adb logcat -c
launch() {
    adb shell am start -W -n "$package/dev.david.tessel.MainActivity" | tee /tmp/tessel-launch.txt
    grep -q 'Status: ok' /tmp/tessel-launch.txt
    adb shell pidof "$package" >/dev/null
}
launch
for seed in 84 8401; do
    adb shell monkey -p "$package" -s "$seed" --throttle 50 --pct-touch 65 --pct-motion 30 --pct-nav 5 1000 | tee /tmp/tessel-monkey.txt
    grep -q 'Events injected: 1000' /tmp/tessel-monkey.txt
    adb shell am force-stop "$package"
    launch
done
adb logcat -b events -d | grep -E 'am_(crash|anr)' > /tmp/tessel-android-errors.txt || true
if grep -F "$package" /tmp/tessel-android-errors.txt; then exit 1; fi
