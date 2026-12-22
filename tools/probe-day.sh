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
# Each round starts Pulse afresh without its kept shaders, so everything is made anew, as the first time.
for n in $(seq 1 25); do
    alive
    adb shell am force-stop "$PKG"; adb shell run-as "$PKG" sh -c "'rm -rf code_cache/*'"
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 2
    tap desc "Records"; tap text "All"; sleep 1
    for t in 1 2 3 4 5 6; do
        y=$(centre_of "Overview" | cut -d' ' -f2); [ -n "$y" ] && [ "$y" -lt 1200 ] && break
        adb shell input swipe 540 1700 540 1100 800; sleep 1
    done
    clear_of_bar "Overview"
    tap text "Detailed"; tap last "Week"; sleep 1; tap last "Day"; shot "day-$n" 2
    [ -n "$(graph "Charger ")" ] || { alive; note "PROBE: not on the detailed day"; exit 1; }
    drag_back "Charger " back
    [ "$FAILED" = 0 ] || { alive; note "PROBE: something else went wrong"; exit 1; }
    note "WENT WELL $n times"
done
