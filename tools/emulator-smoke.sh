#!/usr/bin/env bash
# Emulator smoke test, run by CI on a booted emulator: installs the debug APK, takes screenshots of the test page, then
# runs the touch reader itself from an ADB shell (the same rights Shevery gives it) while the emulator's touchscreen is
# tapped and swiped, and checks what it counted. Then the same through the real Shevery: start it over ADB, allow Pulse, count.
#
#   tools/emulator-smoke.sh <debug.apk> <version> [output dir] [shevery.apk]
set -uo pipefail

APK=$1
VERSION=$2
OUT=${3:-emulator-output}
SHEVERY=${4:-}
PKG=io.github.stephenjoy98.pulse
mkdir -p "$OUT"
NOTES="$OUT/steps.txt"
: > "$NOTES"

note() { echo "$*" | tee -a "$NOTES"; }

shot() {
    sleep "${2:-3}"
    adb exec-out screencap -p > "$OUT/$1.png" && note "screenshot $1"
}

# The emulator itself sometimes shows "… isn't responding" (often the launcher); tap Wait so it doesn't block.
dismiss_system_dialogs() {
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    if adb shell cat /sdcard/ui.xml | grep -q "isn't responding\|keeps stopping"; then
        local xy
        xy=$(adb shell cat /sdcard/ui.xml | python3 -I -c "
import re, sys
for m in re.finditer(r'text=\"(Wait|Close app|OK)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]', sys.stdin.read()):
    x1, y1, x2, y2 = map(int, m.groups()[1:])
    print((x1 + x2) // 2, (y1 + y2) // 2)
    break
")
        if [ -n "$xy" ]; then
            # shellcheck disable=SC2086
            adb shell input tap $xy
            note "dismissed a system 'not responding' dialog"
            sleep 2
        fi
    fi
}

# Taps the centre of the first on-screen element whose text (mode text) or content description (mode desc)
# is exactly $2. Saves the UI tree and notes it if there's no such element.
# A slow emulator can still be drawing (or showing the launcher) at the first look, so it looks again for ~15 s.
tap() {
    local mode=$1 label=$2 xy="" try
    for try in 1 2 3 4 5 6; do
    dismiss_system_dialogs
    # A failed dump would leave the previous tree behind; start from none.
    adb shell rm -f /sdcard/ui.xml
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    xy=$(python3 -I - "$OUT/.ui.xml" "$mode" "$label" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, mode, label = sys.argv[1:4]
attr = "text" if mode == "text" else "content-desc"
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)
for node in root.iter("node"):
    if node.get(attr) == label:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
    [ -n "$xy" ] && break
    sleep 2
    done
    if [ -n "$xy" ]; then
        # shellcheck disable=SC2086
        adb shell input tap $xy
        note "tapped $mode \"$label\" at $xy"
    else
        local name
        name="missing-$(echo "$label" | tr -c 'A-Za-z0-9' '-')"
        cp "$OUT/.ui.xml" "$OUT/$name.xml" 2>/dev/null
        note "MISSING $mode \"$label\" (UI tree saved as $name.xml)"
    fi
}

# Prints "x y" for the centre of the first element whose text is exactly $1 (nothing if there's none).
centre_of() {
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    python3 -I - "$OUT/.ui.xml" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
for node in root.iter("node"):
    if node.get("text") == sys.argv[2]:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
}

note "Pulse $VERSION on Android $(adb shell getprop ro.build.version.release | tr -d '\r')"
adb install -r "$APK" | tee -a "$NOTES"
adb logcat -c
adb shell cmd uimode night yes
adb shell am start -W -n "$PKG/.ui.MainActivity" | tee -a "$NOTES"
sleep 5
dismiss_system_dialogs
shot 01-not-connected 2
tap text "Copy report"
shot 02-copied 1
adb shell cmd uimode night no
shot 03-light 4

# The reader against the real kernel. "adb emu event mouse" goes through the emulated touchscreen, unlike
# "adb shell input tap", which Android injects further up where /dev/input never sees it.
FAILED=0
adb shell getevent -p > "$OUT/getevent.txt" 2>&1
CP=$(adb shell pm path "$PKG" | tr -d '\r' | head -n1 | sed 's/^package://')
adb shell "CLASSPATH=$CP app_process /system/bin $PKG.touch.ReaderMain 1080 2400 15" > "$OUT/reader.txt" 2>&1 &
READER=$!
sleep 5
press() { adb emu event mouse "$1" "$2" 0 "$3" > /dev/null; }
for _ in 1 2 3; do press 540 1200 1; press 540 1200 0; sleep 0.3; done
press 300 1800 1; for y in 1600 1400 1200 1000 800; do press 300 $y 1; done; press 300 800 0
wait "$READER"
sed 's/^/reader: /' "$OUT/reader.txt" | tee -a "$NOTES"
tr -d '\r' < "$OUT/reader.txt" > "$OUT/.reader"
grep -qx "taps: 3" "$OUT/.reader" && grep -qx "swipes: 1" "$OUT/.reader" || { note "WRONG COUNT: expected 3 taps and 1 swipe"; FAILED=1; }

# The whole way through Shevery.
if [ -n "$SHEVERY" ]; then
    adb shell cmd uimode night yes
    adb install -r -g "$SHEVERY" | tee -a "$NOTES"
    # What its "start by computer" step runs.
    LIB=$(adb shell dumpsys package com.hamondev.shevery | tr -d '\r' | sed -n 's/.*legacyNativeLibraryDir=//p' | head -n1)
    ABI=$(adb shell ls "$LIB" | tr -d '\r' | head -n1)
    adb shell "$LIB/$ABI/libshizuku.so" 2>&1 | tail -n 15 | tee -a "$NOTES"
    # From here the release build, the one people install. Reinstalled so its request for Shevery's permission, unknown to Android until now, takes effect.
    adb shell am force-stop "$PKG"
    adb install -r "$(find "$(dirname "$APK")/.." -name app-release.apk | head -n1)" | tee -a "$NOTES"
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    shot 04-shevery-running 5
    tap text "Allow Pulse to use Shevery"
    shot 05-shevery-asks 3
    tap text "Allow all the time"
    sleep 12
    shot 06-allowed 1
    tap text "Start counting"
    sleep 2
    for _ in 1 2 3; do press 540 1700 1; press 540 1700 0; sleep 0.3; done
    press 300 2000 1; for y in 1900 1800 1700 1600; do press 300 $y 1; done; press 300 1600 0
    shot 07-counted 2
    adb shell ps -A -o USER,PID,NAME | grep -i 'shizuku\|shevery\|pulse' | tee -a "$NOTES"
    adb logcat -d | grep -iE 'shizuku|shevery|UserService|TouchService' | tail -n 400 > "$OUT/shevery-log.txt"
    grep -E 'ServiceStarter|UserServiceManager|UserServiceRecord' "$OUT/shevery-log.txt" | sed 's/^/log: /' | tail -n 80 | tee -a "$NOTES"
    # The counts are on the page: 3 taps (and the tap on Stop doesn't happen).
    # The drag above also scrolled the page; go back up (injected touches never reach the kernel, so they don't count).
    adb shell input swipe 540 900 540 2000; sleep 1; adb shell input swipe 540 900 540 2000
    shot 08-counts 2
    [ -n "$(centre_of "3 taps")" ] || { note "SHEVERY: the page doesn't show 3 taps"; FAILED=1; }
    # Touches on the lock screen must be left out: a PIN is typed there.
    # The emulator has no lock screen until there's a PIN.
    adb shell locksettings set-pin 1234 | tee -a "$NOTES"
    adb shell input keyevent KEYCODE_SLEEP; sleep 3
    adb shell input keyevent KEYCODE_WAKEUP; sleep 3
    shot 09-locked 1
    # To a file first: with pipefail, grep -q ending early would make the pipe fail although it found the line.
    adb shell dumpsys window > "$OUT/.window"
    grep -q 'isKeyguardShowing=true' "$OUT/.window" || { note "LOCK SCREEN: it isn't up, so this tests nothing"; FAILED=1; }
    for _ in 1 2; do press 540 1000 1; press 540 1000 0; sleep 1; done
    adb shell wm dismiss-keyguard; sleep 2
    adb shell input text 1234; adb shell input keyevent KEYCODE_ENTER; sleep 3
    adb shell locksettings clear --old 1234 | tee -a "$NOTES"
    shot 10-unlocked 1
    [ -n "$(centre_of "3 taps")" ] && [ -n "$(centre_of "2 left out")" ] || { note "LOCK SCREEN: expected 3 taps and 2 left out"; FAILED=1; }
fi

adb logcat -d > "$OUT/logcat.txt"
adb logcat -d -b crash > "$OUT/crash.txt"
rm -f "$OUT/.window" "$OUT/.ui.xml" "$OUT/.reader"
if grep -q "Process: $PKG" "$OUT/crash.txt"; then note "CRASH: see crash.txt"; exit 1; fi
if ! adb shell pidof "$PKG" > /dev/null; then note "The app isn't running at the end of the test"; exit 1; fi
[ "$FAILED" = 0 ] && note "Passed"
exit $FAILED
