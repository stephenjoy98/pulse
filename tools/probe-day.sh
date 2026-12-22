#!/usr/bin/env bash
# Temporary: switches Records, Detailed between Week and Day until the emulator goes away, and says how often it went well.
set -uo pipefail
APK=$1; OUT=probe; NOTES=$OUT/steps.txt; PKG=io.github.stephenjoy98.pulse; FAILED=0; MISSED=0; VERSION=probe
mkdir -p $OUT; : > $NOTES
source <(sed -n '/^note() {/,/^note "Pulse/p' tools/emulator-smoke.sh | sed '$d')
trap 'free -m; sudo dmesg | grep -iE "segfault|oom|killed|traps|qemu|emulator" | tail -5; ls -laR /tmp/android-runner 2> /dev/null | head -20' EXIT
adb install -r -g "$APK"; adb logcat -c
adb shell cmd uimode night yes
adb shell settings put secure stylus_handwriting_enabled 0
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 5
shows "How Pulse counts"; adb shell input swipe 540 1900 540 700 400; tap text "Got it"; sleep 2; adb shell input keyevent KEYCODE_BACK
adb shell appops set "$PKG" GET_USAGE_STATS allow
adb shell am start -W -n "$PKG/.data.DemoActivity" > /dev/null; adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 5
tap desc "Records"; tap text "All"
adb shell input swipe 540 1900 540 500 400; sleep 1; clear_of_bar "Overview"
tap text "Detailed"
for n in $(seq 1 18); do
    alive
    tap last "Week"; shot week 1; tap last "Day"; shot "day-$n" 2
    hold "Charger " held; drag_back "Charger " back
    note "WENT WELL $n times, free $(free -m | awk '/Mem/{print $7}') MB"
done
[ "$FAILED" = 0 ]
