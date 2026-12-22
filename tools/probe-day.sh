#!/usr/bin/env bash
# Temporary: switches Records, Detailed between Week and Day until the emulator goes away, and says how often it went well.
set -uo pipefail
APK=$1; OUT=probe; NOTES=$OUT/steps.txt; PKG=io.github.stephenjoy98.pulse; FAILED=0; MISSED=0; VERSION=probe
mkdir -p $OUT; : > $NOTES
source <(sed -n '/^note() {/,/^note "Pulse/p' tools/emulator-smoke.sh | sed '$d')
trap 'free -m; sudo dmesg | grep -iE "segfault|oom|killed|traps|qemu|emulator" | tail -5; pgrep -a qemu | cut -c1-80; find /tmp/android-runner -type f | xargs ls -la' EXIT
adb install -r -g "$APK"; adb logcat -c
adb shell cmd uimode night yes
adb shell settings put secure stylus_handwriting_enabled 0
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 5
shows "How Pulse counts"; adb shell input swipe 540 1900 540 700 400; tap text "Got it"; sleep 2; adb shell input keyevent KEYCODE_BACK
adb shell appops set "$PKG" GET_USAGE_STATS allow
adb shell am start -W -n "$PKG/.data.DemoActivity" > /dev/null; adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 5
tap desc "Records"; tap text "All"; sleep 2
for n in 1 2 3 4 5 6; do
    y=$(centre_of "Detailed" | cut -d' ' -f2)
    [ -n "$y" ] && [ "$y" -lt 1200 ] && break
    adb shell input swipe 540 1700 540 1100 800; sleep 1
done
clear_of_bar "Detailed"; tap text "Detailed"
[ "$FAILED" = 0 ] || { note "PROBE: never got to Detailed"; exit 1; }
for n in $(seq 1 18); do
    alive
    tap last "Week"; shot week 1; tap last "Day"; shot "day-$n" 2
    hold "Charger " held; drag_back "Charger " back
    if [ "$FAILED" != 0 ]; then alive; note "PROBE: not on the detailed day"; exit 1; fi
    note "WENT WELL $n times, free $(free -m | awk '/Mem/{print $7}') MB"
done
[ "$FAILED" = 0 ]
