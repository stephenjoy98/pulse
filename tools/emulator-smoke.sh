#!/usr/bin/env bash
# Emulator smoke test, run by CI on a booted emulator: installs the debug APK, takes screenshots of the pages with
# made-up counts, then runs the touch reader itself from an ADB shell (the same rights Shevery gives it) while the emulator's touchscreen is
# tapped and swiped, and checks what it counted. Then the same through the real Shevery: start it over ADB, allow Pulse, count.
#
# The backup is tested against Firebase's own emulators, which have to run on this computer (see the workflow):
#   npx firebase-tools emulators:start --only auth,firestore --project demo-pulse
#
#   tools/emulator-smoke.sh <debug.apk> <version> [output dir] [shevery.apk] [part]
#
# A part ("pages", "records", "backup", "counting" or "basic") tests only that, so CI can run them side by side on emulators of
# their own. Without one, everything is tested.
set -uo pipefail

APK=$1
VERSION=$2
OUT=${3:-emulator-output}
SHEVERY=${4:-}
PART=${5:-all}
case "$PART" in all|pages|records|backup|counting|basic) ;; *) echo "No such part: $PART"; exit 2 ;; esac
part() { [ "$PART" = all ] || [ "$PART" = "$1" ]; }
PKG=io.github.stephenjoy98.pulse
mkdir -p "$OUT"
NOTES="$OUT/steps.txt"
: > "$NOTES"
# Set to 1 by anything that isn't as it should be, a button that isn't there included.
FAILED=0
MISSED=0

note() { echo "$*" | tee -a "$NOTES"; }

shot() {
    sleep "${2:-3}"
    adb exec-out screencap -p > "$OUT/$1.png" && note "screenshot $1"
}

# Looks at the screen, into /sdcard/ui.xml. A look can fail, which would leave the one before it there: start from none and look again.
look() {
    local try
    for try in 1 2 3; do
        adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml" > /dev/null 2>&1
        adb shell "[ -s /sdcard/ui.xml ]" && return
        sleep 1
    done
}

# The emulator itself sometimes shows "… isn't responding" (often the launcher); tap Wait so it doesn't block.
dismiss_system_dialogs() {
    # A slow emulator can take a swipe for one that pulls the notifications down over the app.
    adb shell cmd statusbar collapse > /dev/null 2>&1
    look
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

# The emulator itself sometimes goes away on GitHub's machines. Nothing here can go on then, and adb would wait for it
# forever, so this ends the test at once as failed: the second try needs the time.
alive() {
    [ "$(timeout 20 adb get-state 2> /dev/null)" = device ] && return
    sleep 10
    [ "$(timeout 20 adb get-state 2> /dev/null)" = device ] && return
    note "Gave up: the emulator is gone"; exit 1
}

# Taps the centre of the first on-screen element whose text (mode text) or content description (mode desc)
# is exactly $2 (or begins with it, mode desc-start); mode last takes the last one with that text. Saves the UI tree and notes it if there's no such element.
# A slow emulator can still be drawing (or showing the launcher) at the first look, so it looks again for ~15 s.
tap() {
    local mode=$1 label=$2 xy="" try
    alive
    for try in 1 2 3 4 5 6; do
    # A slow emulator can take a swipe for one that pulls the notifications down over the app.
    # A failed dump would leave the previous tree behind; start from none.
    sleep 0.7
    rm -f "$OUT/.ui.xml"
    adb shell "cmd statusbar collapse; rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml" > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    if grep -q "isn't responding\|keeps stopping" "$OUT/.ui.xml" 2> /dev/null; then dismiss_system_dialogs; continue; fi
    xy=$(python3 -I - "$OUT/.ui.xml" "$mode" "$label" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, mode, label = sys.argv[1:4]
attr = "content-desc" if mode == "desc" else "text"
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)
nodes = list(root.iter("node"))
for node in reversed(nodes) if mode == "last" else nodes:
    if node.get(attr) == label or mode == "desc-start" and node.get("content-desc", "").startswith(label):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
    [ -n "$xy" ] && break
    sleep 2
    done
    if [ -n "$xy" ]; then
        # Looking at the screen switches Basic mode off for a moment: with CALM, wait until it's back before tapping.
        sleep "${CALM:-0}"
        # shellcheck disable=SC2086
        adb shell input tap $xy
        note "tapped $mode \"$label\" at $xy"
    else
        local name
        name="missing-$(echo "$label" | tr -c 'A-Za-z0-9' '-')"
        cp "$OUT/.ui.xml" "$OUT/$name.xml" 2>/dev/null
        note "MISSING $mode \"$label\" (UI tree saved as $name.xml)"
        note "on the screen instead: $(grep -oE '(text|content-desc)="[^"]+"' "$OUT/.ui.xml" 2> /dev/null | cut -d'"' -f2 | head -n 14 | paste -sd'|' | cut -c1-500)"
        FAILED=1
        # Then something is in the way for good: leave the time to the second try.
        MISSED=$((MISSED + 1))
        if [ "$MISSED" -ge 6 ]; then note "Gave up: too much is missing"; timeout 60 adb logcat -d > "$OUT/logcat.txt"; exit 1; fi
    fi
}

# Whether the screen shows a text that begins with $1; waits up to ~20 s for it.
shows() {
    local try
    for try in 1 2 3 4 5 6 7 8; do
        look
        adb shell cat /sdcard/ui.xml > "$OUT/.ui.xml"
        grep -q "text=\"$1" "$OUT/.ui.xml" && return 0
        sleep 2
    done
    return 1
}

# Prints "x y" for the centre of the first element whose text is exactly $1 (nothing if there's none).
centre_of() {
    look; rm -f "$OUT/.ui.xml"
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

# Moves the page down until $1 is clear of the top bar: a tap on what's under the bar does nothing.
clear_of_bar() {
    local y try
    for try in 1 2 3; do
        y=$(centre_of "$1" | cut -d' ' -f2)
        [ -n "$y" ] && [ "$y" -ge 380 ] && return
        adb shell input swipe 540 1000 540 1300 800; sleep 1
    done
}

# Prints "x y" for the centre of the graphs, which are one element that says in words what they show: $1 is part of that.
graph() {
    look
    adb shell cat /sdcard/ui.xml | python3 -I -c '
import re, sys
for d, x1, y1, x2, y2 in re.findall(r"content-desc=\"([^\"]*)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", sys.stdin.read()):
    if sys.argv[1] in d:
        print((int(x1) + int(x2)) // 2, (int(y1) + int(y2)) // 2)
        break
' "$1"
}

# Holds a finger on the graphs with $1 in them, slides it, and takes picture $2 before lifting it.
hold() {
    local y; y=$(graph "$1" | cut -d' ' -f2)
    [ -n "$y" ] || { note "GRAPHS: no $1 to hold"; FAILED=1; return; }
    adb shell input motionevent DOWN 600 "$y"; sleep 1
    adb shell input motionevent MOVE 540 "$y"; adb shell input motionevent MOVE 480 "$y"
    shot "$2" 1
    adb shell input motionevent UP 480 "$y"; sleep 1
}

# What the graphs with $1 in them say.
said() { look; adb shell cat /sdcard/ui.xml | grep -o "content-desc=\"[^\"]*$1[^\"]*\"" | head -1; }

# Drags the graphs with $1 in them to the right, to earlier times: what they say must change. Then takes picture $2.
drag_back() {
    local y before after
    y=$(graph "$1" | cut -d' ' -f2)
    [ -n "$y" ] || { note "GRAPHS: no $1 to drag"; FAILED=1; return; }
    before=$(said "$1")
    adb shell input swipe 300 "$y" 700 "$y" 500; sleep 2
    after=$(said "$1"); note "graphs before $before after $after"
    [ -n "$after" ] && [ "$before" != "$after" ] || { note "GRAPHS: dragging $1 did nothing"; FAILED=1; }
    shot "$2" 0
}

# Drags the graphs with $1 in them a whole page to the right: what they say must change. Then takes picture $2.
page_back() {
    local y before after
    y=$(graph "$1" | cut -d' ' -f2)
    [ -n "$y" ] || { note "GRAPHS: no $1 to drag"; FAILED=1; return; }
    before=$(said "$1")
    adb shell input swipe 200 "$y" 950 "$y" 250
    # As the finger lifts: tells a drag that never arrived from one that sprang back (2026-12-23, once on Android 17).
    shot "$2-lifted" 0; sleep 3
    after=$(said "$1"); note "page before $before after $after"
    [ -n "$after" ] && [ "$before" != "$after" ] || { note "GRAPHS: dragging $1 did nothing"; FAILED=1; }
    shot "$2" 0
}

# The touchscreen itself, as a finger: "adb shell input tap" is injected further up.
press() { adb emu event mouse "$1" "$2" 0 "$3" > /dev/null; }
taps() { for _ in $(seq "$1"); do press "$2" "$3" 1; press "$2" "$3" 0; sleep 0.8; done; }
field() { adb shell am force-stop "$PKG"; adb shell am start -W -n "$PKG/.touch.FieldsActivity" --ez "$1" true > /dev/null; sleep 5; }
# What Shevery's "start by computer" step runs.
start_shevery() {
    LIB=$(adb shell dumpsys package com.hamondev.shevery | tr -d '\r' | sed -n 's/.*legacyNativeLibraryDir=//p' | head -n1)
    ABI=$(adb shell ls "$LIB" | tr -d '\r' | head -n1)
    adb shell "$LIB/$ABI/libshizuku.so" 2>&1 | tail -n 15 | tee -a "$NOTES"
}
# Installs Shevery, then Pulse again from $1, connects them and starts counting.
connect_shevery() {
    adb shell cmd uimode night yes
    adb install -r -g "$SHEVERY" | tee -a "$NOTES"
    start_shevery
    # Reinstalled so its request for Shevery's permission, unknown to Android until now, takes effect.
    # It always asks the real GitHub for updates, and a published beta would be offered over the pages. So no network from
    # here on; nothing below needs one. (A proxy that isn't there doesn't help: Android then connects without it.)
    adb shell "svc wifi disable; svc data disable"
    for _ in $(seq 20); do adb shell dumpsys connectivity > "$OUT/.net"; grep -q 'Active default network: none' "$OUT/.net" && break; sleep 1; done
    grep -m1 'Active default network' "$OUT/.net" | tee -a "$NOTES"
    grep -q 'Active default network: none' "$OUT/.net" || { note "NETWORK: it's still on, so a real update may cover the pages"; FAILED=1; }
    adb shell am force-stop "$PKG"
    adb install -r "$1" | tee -a "$NOTES"
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    shot 20-shevery-running 5
    # Today has an "Allow" of its own, for screen time; the one for Shevery is in the icon's sheet.
    tap desc "Connection: Not active"
    sleep 2
    tap text "Allow"
    shot 21-shevery-asks 3
    tap text "Allow all the time"
    sleep 12
    tap text "Start counting"
}

note "Pulse $VERSION, $PART, on Android $(adb shell getprop ro.build.version.release | tr -d '\r')"
adb install -r "$APK" | tee -a "$NOTES"
# Every haptic played goes to the log (app-common's docs/HAPTICS.md); steps.txt lists them at the end.
adb shell setprop log.tag.Haptics VERBOSE
adb logcat -G 16M; adb logcat -c
# What the device is called in Pulse, so the pictures and the taps below know it.
adb shell settings put global device_name "Test-phone"
# Else a page on writing with a stylus can cover the keyboard.
adb shell settings put secure stylus_handwriting_enabled 0
adb shell cmd uimode night yes
# Not the real GitHub: a published Pulse would be offered over the pages. This one has no releases until the update test.
python3 -I tools/fake_releases.py "$APK" 8091 > "$OUT/releases.txt" 2>&1 &
trap 'kill %1 2> /dev/null; adb shell "svc wifi enable; svc data enable"' EXIT
adb shell setprop debug.pulse.releases http://10.0.2.2:8091/none
adb shell am start -W -n "$PKG/.ui.MainActivity" | tee -a "$NOTES"
sleep 5
dismiss_system_dialogs
shows "How Pulse counts"; shot 00-how 2
adb shell input swipe 540 1900 540 700 400; shot 00-how-lower 1
tap text "Got it"
shot 01-not-connected 2
adb shell input keyevent KEYCODE_BACK
if part pages || part records || part backup; then
# The pages with ten made-up days in them.
adb shell appops set "$PKG" GET_USAGE_STATS allow
adb shell am start -W -n "$PKG/.data.DemoActivity" > /dev/null
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
sleep 3
fi

if part pages; then
shot 02-today 3
adb shell input swipe 540 1900 540 700 400
shot 03-today-lower 2
# The dock on a phone only 320 dp wide: all five tabs on the screen, side by side and wide enough to hit.
adb shell wm density 540; sleep 4
shot 03a-narrow 2
tap desc "Settings"; shot 03b-narrow-settings 2; look
adb shell cat /sdcard/ui.xml > "$OUT/.ui.xml"
DOCK=$(python3 -I - "$OUT/.ui.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
at = {}
for node in ET.parse(sys.argv[1]).getroot().iter("node"):
    if node.get("content-desc") in ("Today", "Heatmap", "Apps", "Records", "Settings"):
        x1, _, x2, _ = map(int, re.findall(r"\d+", node.get("bounds", "")))
        at[node.get("content-desc")] = (x1, x2)
tabs = [at.get(n) for n in ("Today", "Heatmap", "Apps", "Records", "Settings")]
fits = all(tabs) and tabs[0][0] >= 0 and tabs[-1][1] <= 1080 and all(a[1] <= b[0] for a, b in zip(tabs, tabs[1:]))
wide = all(tabs) and min(b - a for a, b in tabs) >= 44 * 540 // 160
print("ok" if fits and wide else "wrong", tabs)
PY
)
note "dock at 320 dp: $DOCK"
case "$DOCK" in ok*) ;; *) note "DOCK: the tabs don't fit a narrow screen"; FAILED=1 ;; esac
tap desc "Today"
adb shell wm density reset; sleep 4
tap desc "Heatmap"
shot 04-heatmap 3
tap text "Swipes"
shot 05-heatmap-swipes 2
tap text "All"
tap text "Upright"; tap text "Sideways"
shot 06-heatmap-sideways 3
tap text "All apps"
shot 07-heatmap-apps 3
adb shell input keyevent KEYCODE_BACK; sleep 1
# The letters on the same page.
tap text "Keyboard"; shot 07a-heatmap-keyboard 3
[ -n "$(centre_of "Most pressed")" ] || { note "HEATMAP: no letters"; FAILED=1; }
tap text "Screen"
tap desc "Today"
# Back up, in the margin beside the cards: Android 17's slow emulator once took such a swipe for a tap on the card it began on.
adb shell input swipe 12 700 12 1900 400
# The report, and what it saves.
tap text "Hour by hour"
shot 07j-report 4
tap desc "Earlier week"; sleep 1
shot 07k-report-earlier 2
tap desc "Later week"
tap desc "Share"; shot 07l-report-share 2
adb shell input keyevent KEYCODE_BACK; sleep 1
save_as() { # Saves the page shown as $1 through Android's own file picker, and fetches it as $2.
    local try file=""
    adb shell 'rm -f /sdcard/Download/pulse-by-*'
    # The buttons are at the end of the list.
    for try in 1 2 3 4 5 6 7 8 9 10 11 12; do
        [ -n "$(centre_of "Save as $1")" ] && break
        for _ in 1 2 3; do adb shell input swipe 540 1900 540 500 100; done; sleep 1
    done
    tap text "Save as $1"; sleep 4
    [ -n "$(centre_of "SAVE")" ] && tap text "SAVE" || tap text "Save"
    sleep 4
    file=$(adb shell 'ls /sdcard/Download/pulse-by-*' | tr -d '\r' | head -n1)
    adb pull "$file" "$OUT/$2" > /dev/null 2>&1 || { note "REPORT: no $1 was saved"; FAILED=1; }
}
save_as PDF report-hour.pdf
shot 07m-report-end 1
save_as CSV report-hour.csv
adb logcat -c; adb shell am start -W -n "$PKG/.cloud.CloudTestActivity" --es do totals > /dev/null; sleep 4
ALL=$(adb logcat -d -s CloudTest:I | sed -n 's/.*touches \([0-9]*\) heat.*/\1/p' | tail -n1)
SUM=$(tr -d '\r' < "$OUT/report-hour.csv" | awk -F, 'NR > 1 { n += $2 } END { print n + 0 }')
note "report: the CSV has $SUM touches, Pulse has $ALL"
[ -n "$ALL" ] && [ "$SUM" = "$ALL" ] || { note "REPORT: they should be the same"; FAILED=1; }
[ "$(head -c 4 "$OUT/report-hour.pdf")" = "%PDF" ] || { note "REPORT: that's no PDF"; FAILED=1; }
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 2
# A week of hours is a long list.
for _ in 1 2 3 4 5 6 7 8 9 10; do
    for _ in 1 2 3 4; do adb shell input swipe 540 600 540 2000 100; done; sleep 1
    [ -n "$(centre_of "Month")" ] && break
done
tap text "Day"; shot 07n-report-day 3
tap text "Month"; shot 07o-report-month 3
tap desc "Back"; sleep 1
# Letters, and from there how Pulse counts; Back returns the same way.
tap text "Keyboard"; shot 07p-keyboard 3
tap text "All"; sleep 2
# Twice, to the end: one swipe goes less far on a slow emulator.
for _ in 1 2; do adb shell input swipe 540 1900 540 500 400; sleep 1; done; shot 07q-keyboard-lower 1
tap text "How Pulse counts"; shot 07r-how 2
tap desc "Back"; sleep 1
[ -n "$(centre_of "Most pressed")" ] || { note "BACK: expected Keyboard after How Pulse counts"; FAILED=1; }
tap desc "Back"; sleep 1
# Apps, one app upright and one mostly held sideways, and Records.
tap desc "Apps"
shot 07b-apps 3
for sort in Time "Per minute" Opened; do
    tap text "$sort"
    shot "07c-apps-$(echo "$sort" | tr 'A-Z ' 'a-z-')" 2
done
tap text "Touches"
adb shell settings put secure show_ime_with_hard_keyboard 1
# Whether the search box has the cursor and the keyboard is up: "true true", "false false"...
search_state() {
    look
    echo "$(adb shell cat /sdcard/ui.xml | grep -oE '<node [^>]*class="android.widget.EditText"[^>]*' | grep -oE ' focused="[a-z]+"' | head -n1 | cut -d'"' -f2)" \
        "$(adb shell dumpsys input_method | grep -oE 'mInputShown=[a-z]+' | head -n1 | cut -d= -f2)"
}
# $1 is what it should be, $2 when; waits up to ~15 s, as the keyboard takes its time.
search_is() {
    local now try
    for try in 1 2 3 4 5; do now=$(search_state); [ "$now" = "$1" ] && break; sleep 2; done
    note "search $2: cursor and keyboard $now"
    [ "$now" = "$1" ] || { note "SEARCH: $2, expected $1"; FAILED=1; }
}
tap desc "Search"; search_is "true true" "opened"
adb shell input text you; sleep 2; shot 07d-apps-search-typing 0
adb shell input keyevent KEYCODE_BACK; sleep 2; search_is "false false" "after Back"
tap text "you"; search_is "true true" "tapped again"
adb shell input keyevent KEYCODE_BACK; sleep 2; search_is "false false" "after Back again"
[ -n "$(centre_of "YouTube")" ] && [ -z "$(centre_of "Chrome")" ] || { note "SEARCH: expected YouTube alone"; FAILED=1; }
shot 07d-apps-search 1
tap desc "Close search"; sleep 1
adb shell settings delete secure show_ime_with_hard_keyboard > /dev/null
tap text "Chrome"
shot 07e-app 4
adb shell input swipe 540 1900 540 700 400
shot 07f-app-lower 2
tap desc "Back"; sleep 1
tap text "Month"; tap text "YouTube"
shot 07g-app-month 4
tap desc "Back"; sleep 1
fi

if part records; then
tap desc "Records"
shot 07h-records 3
# Totals: per day, held, dragged back, and the other spans.
[ -n "$(centre_of "Longest day of scrolling")" ] || { note "RECORDS: no bests"; FAILED=1; }
adb shell input swipe 540 1700 540 900 400; sleep 1
shot 07h2-totals 1
hold "Unlocks " 07h4-totals-held
drag_back "Unlocks " 07h3-totals-back
tap text "Month"; shot 07h5-totals-month 2
tap text "Year"; shot 07h6-totals-year 2
tap text "All"; shot 07h7-totals-all 2
shows "Since " || { note "TOTALS: no average of all time"; FAILED=1; }
adb shell input swipe 540 1900 540 500 400; sleep 1; clear_of_bar "Overview"
shot 07i-overview-day 2
page_back "Screen on " 07i2-overview-back
# Another day from the calendar, and today again.
tap desc "Pick a date"; shot 07i3-calendar 2
tap text "Week"; shot 07i4-calendar-week 1
tap text "Month"; shot 07i5-calendar-month 1
tap text "Day"
BEFORE=$(( $(adb shell date +%s | tr -d '\r') - 3 * 86400 ))
[ "$(adb shell date -d "@$BEFORE" +%m)" = "$(adb shell date +%m)" ] || tap desc "Month before"
tap desc "$(adb shell date -d "@$BEFORE" '+%A,_%-d_%B' | tr -d '\r' | tr _ ' ')"; sleep 2
PICKED=$(adb shell date -d "@$BEFORE" '+%a,_%Y-%m-%d' | tr -d '\r' | tr _ ' ')
[ -n "$(centre_of "$PICKED")" ] || { note "CALENDAR: expected $PICKED"; FAILED=1; }
shot 07i6-calendar-picked 1
tap desc "Pick a date"; sleep 1; tap text "Today"; sleep 2
[ -n "$(centre_of "Today")" ] || { note "CALENDAR: expected Today"; FAILED=1; }
tap last "Week"; shot 07j-overview-week 2
tap last "Month"; shot 07j2-overview-month 3
tap text "Overview"; shot 07j3-style 1
tap text "Detailed"; shot 07k2-detailed-month 3
page_back_month() { # The month before, by its name on the button.
    local y; y=$(centre_of "Charger" | cut -d' ' -f2)
    adb shell input swipe 200 "$y" 950 "$y" 250; sleep 3
    [ -z "$(centre_of "$(adb shell date '+%B_%Y' | tr -d '\r' | tr _ ' ')")" ] || { note "GRAPHS: the month before didn't come"; FAILED=1; }
    shot 07k3-detailed-month-back 0
}
page_back_month
tap last "Week"; shot 07k-detailed-week 2
tap desc "Pick a date"; sleep 1; tap text "Day"; tap text "Today"; sleep 2
shot 07l-detailed-day 1
hold "Charger " 07l3-detailed-held
drag_back "Charger " 07l2-detailed-back
tap text "Detailed"; tap text "Overview"; sleep 1
# An app's page opens from Today too, and Back returns there.
# Once the page has changed: a swipe during that scrolls nothing, and the apps are below the dock.
tap desc "Today"; sleep 2; adb shell input swipe 540 1900 540 700 400; sleep 1; shot 07m2-today-apps 1
tap text "Chrome"; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2
[ -n "$(centre_of "Most touched")" ] || { note "BACK: expected Today after an app opened from it"; FAILED=1; }
adb shell input swipe 12 700 12 1900 400
tap desc "Settings"
shot 08-settings 3
for page in "Look and feel" Counting Privacy Localization Updates "About Pulse"; do
    # The last ones are under the dock on this screen.
    case "$page" in Updates|"About Pulse") adb shell input swipe 12 1500 12 700 400; sleep 1 ;; esac
    tap text "$page"
    shot "08-$(echo "$page" | tr 'A-Z ' 'a-z-')" 3
    tap desc "Back"
    sleep 1
done
# Another way to write dates: they change at once, and my other apps can read it.
adb shell input swipe 12 700 12 1500 400; sleep 1
dates() { look; adb shell cat /sdcard/ui.xml | grep -oE "$1" | head -n1; }
ISO='20[0-9]{2}-[0-9]{2}-[0-9]{2}'; WORDS='[A-Z][a-z]{2,3} [0-9]{2}, 20[0-9]{2}'
tap desc "Records"; sleep 2; WAS=$(dates "$ISO")
tap desc "Settings"; tap text "Localization"; tap text "Date format"; shot 08d-date-format 1
tap text "Jan 31, 2028"; shot 08d-date-format-chosen 1
tap desc "Back"; sleep 1; tap desc "Records"; shot 08e-records-dates 2; NOW=$(dates "$WORDS")
OFFERED=$(adb shell content query --uri "content://$PKG.shared" | tr -d '\r')
note "dates in Records: $WAS, then $NOW; offered to the other apps: $OFFERED"
[ -n "$WAS" ] && [ -n "$NOW" ] || { note "DATES: Records didn't follow the format"; FAILED=1; }
grep -q "date_format.*MMM dd, yyyy" <<< "$OFFERED" || { note "DATES: the other apps can't read the format"; FAILED=1; }
tap desc "Settings"; sleep 1
# The winter theme is on by itself from December to February; the switch turns it off, and on again.
tap text "Look and feel"; tap text "Winter"; shot 08b-winter-switched 1; tap text "Winter"; sleep 1
# A tap right after Back must not reach the page that's leaving (app-common's PredictiveBackPages). First the same tap with the page
# open, to know it hits the switch; then with slow animations, so the page is still on its way out.
expressive() { adb shell run-as "$PKG" cat shared_prefs/pulse.xml | grep -oE 'name="expressive" value="[a-z]+"' | cut -d'"' -f4; }
SPOT=$(centre_of "Material expressive"); WAS=$(expressive)
# shellcheck disable=SC2086
adb shell input tap $SPOT; sleep 2; NOW=$(expressive); adb shell input tap $SPOT; sleep 2; WAS=$(expressive)
note "Material expressive at $SPOT: tapped $NOW, tapped again $WAS"
[ -n "$SPOT" ] && [ -n "$WAS" ] && [ "$NOW" != "$WAS" ] || { note "BACK: the switch to test with doesn't switch"; FAILED=1; }
adb shell settings put global animator_duration_scale 5; sleep 2
adb shell "input keyevent KEYCODE_BACK; sleep 0.3; input tap $SPOT"; sleep 6
adb shell settings put global animator_duration_scale 0; sleep 1
[ "$(expressive)" = "$WAS" ] || { note "BACK: a tap after Back changed a setting on the page just left"; FAILED=1; }
shot 08b-tapped-after-back 0
# The tap was for the page below, where it may have opened a section.
look
if adb shell cat /sdcard/ui.xml | grep -q 'content-desc="Back"'; then note "the tap opened the section below it"; tap desc "Back"; sleep 1; fi
tap text "Privacy"; tap text "Apps not counted"
shot 08c-not-counted 4
tap desc "Back"; sleep 1; tap desc "Back"; sleep 1
adb shell input keyevent KEYCODE_BACK
sleep 1
tap desc "Connection: Not active"
shot 08b-sheet 2
adb shell input keyevent KEYCODE_BACK
adb shell cmd uimode night no
shot 09-today-light 5
tap desc "Records"; shot 09b-records-light 3
tap desc "Heatmap"; tap text "Keyboard"; shot 09c-keyboard-light 3
tap text "Screen"; tap desc "Today"

fi

# Backup, other devices and restoring, with a made-up person in the Firebase emulators.
if ! part backup; then :
elif curl -s -o /dev/null http://127.0.0.1:8080/; then
    adb shell cmd uimode night yes
    cloud() { # Runs a step of CloudTestActivity and prints its answer.
        adb logcat -c
        adb shell am start -W -n "$PKG/.cloud.CloudTestActivity" --es do "$1" > /dev/null
        local try
        for try in $(seq 20); do
            sleep 2
            adb logcat -d -s CloudTest:I | grep -o "$1: .*" | tr -d '\r' && return
        done
        echo "$1: no answer"
    }
    test_firebase() { adb shell am force-stop "$PKG"; adb shell run-as "$PKG" sh -c "'mkdir -p files && touch files/test-firebase'"; }
    step() { local a; a=$(cloud "$1"); note "cloud $a"; case "$a" in *": ok"*) ;; *) FAILED=1 ;; esac; }
    # Nothing left of an earlier try, which would show up as more devices.
    curl -s -o /dev/null -X DELETE 'http://127.0.0.1:8080/emulator/v1/projects/demo-pulse/databases/(default)/documents'
    test_firebase
    step upgrade
    step signin
    step devices
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 5
    tap desc "Settings"; sleep 1
    shot 12-signed-in 2
    tap text "Test Person"; sleep 3
    shot 13-account 2
    tap text "Backup"
    tap text "Back up now"
    shows "Last backup: " || { note "BACKUP: it didn't finish"; FAILED=1; }
    shot 14-backup 2
    # Letters only go into the backup once that's turned on.
    LETTERS=$(cloud letters | sed 's/.*: //')
    [ "${LETTERS:-0}" -gt 0 ] 2> /dev/null || { note "LETTERS: none on the phone, so this tests nothing"; FAILED=1; }
    uploaded() { # Waits until the backup has $1 letters.
        local n="" try
        for try in 1 2 3 4 5 6; do n=$(cloud uploaded | sed 's/.*: //'); [ "$n" = "$1" ] && break; sleep 3; done
        note "letters in the backup: $n, expected $1"; [ "$n" = "$1" ] || FAILED=1
    }
    uploaded 0
    tap text "Include key counts"; sleep 2; tap text "Back up now"; uploaded "$LETTERS"
    # The same for when the screen and the charger were on.
    TIMES=$(cloud times | sed 's/.*: //')
    [ "${TIMES:-0}" -gt 0 ] 2> /dev/null || { note "TIMES: none on the phone, so this tests nothing"; FAILED=1; }
    N=$(cloud uploaded-times | sed 's/.*: //'); [ "$N" = 0 ] || { note "TIMES: $N ms in the backup without being asked for"; FAILED=1; }
    MORE=$(cloud apps-battery | sed 's/.*: //')
    [ "${MORE:-0}" -gt 0 ] 2> /dev/null || { note "TIMES: no app times or battery on the phone"; FAILED=1; }
    N=$(cloud uploaded-apps-battery | sed 's/.*: //'); [ "$N" = 0 ] || { note "TIMES: app times or battery in the backup without being asked for"; FAILED=1; }
    adb shell input swipe 540 1700 540 1100 400; sleep 1
    tap text "Include times and battery"; sleep 2
    shot 14b-backup-more 1
    adb shell input swipe 12 700 12 1900 400; sleep 1
    tap text "Back up now"
    for _ in 1 2 3 4 5 6; do N=$(cloud uploaded-times | sed 's/.*: //'); [ "$N" -gt 0 ] 2> /dev/null && break; sleep 3; done
    note "screen and charger times: $TIMES ms on the phone, $N ms in the backup"
    [ "$N" -gt 0 ] 2> /dev/null || FAILED=1
    N=$(cloud uploaded-apps-battery | sed 's/.*: //'); note "app times and battery: $MORE on the phone, $N in the backup"
    [ "$N" -gt 0 ] 2> /dev/null || FAILED=1
    adb shell input swipe 12 700 12 1900 400; sleep 1
    tap desc "Back"; tap text "Devices"
    shot 15-devices 2
    tap desc "Back"; sleep 1; tap desc "Back"; sleep 1; tap desc "Today"
    tap desc "Showing Test-phone. Change"
    shot 16-pick-device 2
    tap text "All devices"; sleep 3
    shot 17-all-devices 1
    adb shell input swipe 540 1900 540 700 400
    shot 18-all-devices-lower 2
    adb shell input swipe 12 700 12 1900 400
    tap desc "Showing All devices. Change"; tap text "Galaxy S22 Ultra"; sleep 3
    shot 19-other-device 1
    tap desc "Heatmap"
    shot 19b-other-heatmap 3
    BEFORE=$(cloud totals); note "cloud $BEFORE"
    case "$BEFORE" in *"others 2") ;; *) note "DEVICES: expected 2 others"; FAILED=1 ;; esac
    # As after reinstalling: nothing on the phone, and a new device id. The old backup is offered by itself.
    adb shell pm clear "$PKG" > /dev/null
    adb shell settings put global device_name "Test-phone"
    test_firebase
    step signin
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 4
    tap text "Got it"; sleep 2
    adb shell input keyevent KEYCODE_BACK; sleep 1 # the sheet that opens on a new phone
    tap desc "Settings"; tap text "Test Person"
    shows "Restore from your backup" || { note "RESTORE: it wasn't offered"; FAILED=1; }
    shot 19c-restore 1
    tap text "Restore"
    shows "Last backup: " || { note "RESTORE: it didn't finish"; FAILED=1; }
    shot 19d-restored 2
    AFTER=$(cloud totals); note "cloud after restoring: $AFTER"
    [ "$BEFORE" = "$AFTER" ] || { note "RESTORE: not what was backed up"; FAILED=1; }
    [ "$(cloud letters | sed 's/.*: //')" = "$LETTERS" ] || { note "RESTORE: not the letters that were backed up"; FAILED=1; }
    N=$(cloud times | sed 's/.*: //'); note "screen and charger times after restoring: $N ms, before $TIMES ms"
    # The screen's go on, so there may be a few minutes more.
    [ "$N" -ge "$TIMES" ] 2> /dev/null || { note "RESTORE: screen and charger times are missing"; FAILED=1; }
    N=$(cloud apps-battery | sed 's/.*: //'); note "app times and battery after restoring: $N, before $MORE"
    [ "$N" -ge "$MORE" ] 2> /dev/null || { note "RESTORE: app times or battery are missing"; FAILED=1; }
    # Turned off again, they go from the backup too.
    tap text "Include key counts"; sleep 2; tap text "Back up now"; uploaded 0
    # Deleting an app, a day and everything, on the phone and then in the backup.
    count() { cloud "$1" | sed 's/.*: //'; }
    tap desc "Back"; sleep 1; tap desc "Back"; sleep 1
    tap text "Privacy"; shot 19e-privacy 1; tap text "Delete counts"
    shot 19f-delete-days 3
    ALL=$(count touches)
    tap text "Apps"; shot 19g-delete-apps 3
    tap text "Chrome"; shot 19h-delete-ask 1; tap text "Delete"; sleep 3
    NOAPP=$(count touches)
    tap text "Days"; tap text "Yesterday"; sleep 1; tap text "Delete"; sleep 3
    NODAY=$(count touches)
    note "touches: $ALL, without Chrome $NOAPP, without yesterday $NODAY"
    { [ "$NODAY" -gt 0 ] && [ "$NODAY" -lt "$NOAPP" ] && [ "$NOAPP" -lt "$ALL" ]; } 2> /dev/null || { note "DELETE: an app or a day didn't go"; FAILED=1; }
    tap text "Delete everything"; sleep 1; tap text "Delete"; sleep 3
    shot 19i-deleted 1
    N=$(count touches); [ "$N" = 0 ] || { note "DELETE: $N touches left after deleting everything"; FAILED=1; }
    tap desc "Back"; sleep 1; tap desc "Back"; sleep 1; tap text "Test Person"; sleep 2; tap text "Backup"; tap text "Back up now"
    for _ in 1 2 3 4 5 6; do N=$(count uploaded-touches); [ "$N" = 0 ] && break; sleep 3; done
    note "touches left in the backup: $N"; [ "$N" = 0 ] || FAILED=1
    # Someone else mustn't get at it.
    CODE=$(curl -s -o /dev/null -w '%{http_code}' 'http://127.0.0.1:8080/v1/projects/demo-pulse/databases/(default)/documents/users/someone/devices')
    note "backup asked for without signing in: $CODE"; [ "$CODE" = 403 ] || FAILED=1
else
    note "CLOUD: the Firebase emulators aren't running, so the backup wasn't tested"; FAILED=1
fi

if part backup; then
# Updating from within Pulse: the made-up GitHub offers this same APK as a newer version.
updated() { adb shell dumpsys package "$PKG" | tr -d '\r' | sed -n 's/.*lastUpdateTime=//p' | head -n1; }
adb shell am force-stop "$PKG"
adb shell setprop debug.pulse.releases http://10.0.2.2:8091/releases
adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES allow
BEFORE=$(updated)
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
shows "A new version is available" || { note "UPDATE: it wasn't offered"; FAILED=1; }
shot 19j-update-offered 1
tap text "Update now"
shows "Update" # Android's own question, after the download
shot 19k-update-android 4
tap text "Update"
for _ in $(seq 15); do sleep 2; AFTER=$(updated); [ "$AFTER" != "$BEFORE" ] && break; done
note "installed $BEFORE, after updating $AFTER"
[ -n "$AFTER" ] && [ "$AFTER" != "$BEFORE" ] || { note "UPDATE: Android didn't install it"; FAILED=1; }
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
shot 19l-updated 4
adb shell setprop debug.pulse.releases http://10.0.2.2:8091/none
fi

if part counting; then
adb shell pm clear "$PKG" > /dev/null
adb shell appops set "$PKG" GET_USAGE_STATS default

# The reader against the real kernel. "adb emu event mouse" goes through the emulated touchscreen, unlike
# "adb shell input tap", which Android injects further up where /dev/input never sees it.
adb shell getevent -p > "$OUT/getevent.txt" 2>&1
CP=$(adb shell pm path "$PKG" | tr -d '\r' | head -n1 | sed 's/^package://')
adb shell rm -f /data/local/tmp/pulse-stop
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell dumpsys battery set ac 1
adb shell "CLASSPATH=$CP app_process /system/bin $PKG.touch.ReaderMain 1080 2400 240" > "$OUT/reader.txt" 2>&1 &
READER=$!
sleep 5
# What the keyboard calls its keys, for when a new one names them differently ("Keys" in LetterCounter.kt).
key_names() {
    adb shell uiautomator dump --windows /sdcard/keys.xml > /dev/null 2>&1; adb pull -q /sdcard/keys.xml "$OUT/keys-$1.xml" > /dev/null 2>&1
    python3 - "$OUT/keys-$1.xml" "$1" <<'PY' | tee -a "$NOTES" || true
import sys, xml.etree.ElementTree as E
names = [f'"{n.get("content-desc") or n.get("text")}" {n.get("bounds")}' for n in E.parse(sys.argv[1]).iter("node")
         if "inputmethod" in (n.get("package") or "") and (n.get("content-desc") or n.get("text"))]
print(f"key names, {sys.argv[2]}: " + ", ".join(names))
PY
    # On a slow emulator the keyboard tells the reader nothing right after this look at it (2026-12-30, both keys pressed then were lost).
    sleep 5
}
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 4
tap text "Got it"; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 1 # the sheet that opens on a new phone
# On the "finger travel" card, which does nothing.
taps 3 180 1230
press 300 1800 1; for y in 1600 1400 1200 1000 800; do press 300 $y 1; done; press 300 800 0; sleep 1
# Typing: keys in an ordinary box count, in a password or PIN box they don't, and on a number pad only as taps.
adb shell dumpsys battery unplug; UNPLUGGED=$SECONDS
field plain; shot 10-typing 1; key_names letters; taps 2 540 1900
# On the small 1 in the corner of the Q, which is still a Q.
taps 1 97 1676
# Space, Delete, "?123" (only a tap) and then the 1 on the page with the digits, where the Q was.
# A key that may change the page waits for the one before: on a slow emulator asking the keyboard takes up to 3 s, and what's
# pressed meanwhile is rather not counted than guessed.
sleep 4; taps 1 590 2196; taps 1 995 2040; sleep 4; taps 1 85 2196; sleep 4; shot 10b-digits 0; key_names digits; taps 1 60 1730
field number; shot 10c-number-pad 0; taps 1 540 1900
field password; taps 2 540 1900
field pin; taps 2 540 1900
# The PIN box is gone: the home screen counts again.
adb shell input keyevent KEYCODE_HOME; sleep 5; taps 1 540 1250
# Two on the lock screen don't count. The emulator has none until there's a PIN.
adb shell locksettings set-pin 1234 | tee -a "$NOTES"
adb shell input keyevent KEYCODE_SLEEP; sleep 3
adb shell input keyevent KEYCODE_WAKEUP; sleep 3
shot 11-locked 1
# To a file first: with pipefail, grep -q ending early would make the pipe fail although it found the line.
adb shell dumpsys window > "$OUT/.window"
grep -q 'isKeyguardShowing=true' "$OUT/.window" || { note "LOCK SCREEN: it isn't up, so this tests nothing"; FAILED=1; }
taps 2 540 1000
adb shell wm dismiss-keyguard; sleep 2
adb shell input text 1234; adb shell input keyevent KEYCODE_ENTER; sleep 3
adb shell locksettings clear --old 1234 | tee -a "$NOTES"
# Charger times are whole minutes and it's looked at every 15 s: only this long off it is sure to show, whenever it began.
while [ $((SECONDS - UNPLUGGED)) -lt 95 ]; do sleep 1; done
adb shell touch /data/local/tmp/pulse-stop
wait "$READER"
adb shell dumpsys battery reset
sed 's/^/reader: /' "$OUT/reader.txt" | tee -a "$NOTES"
tr -d '\r' < "$OUT/reader.txt" > "$OUT/.reader"
expect() { grep -q "^$1" "$OUT/.reader" || { note "WRONG COUNT: expected \"$1\""; FAILED=1; }; }
expect 'taps: 12$'
# Off the charger halfway through.
grep -qE '^charger: (on=[0-9]+ )?off=[1-9]' "$OUT/.reader" || { note "CHARGER: expected off at the end"; FAILED=1; }
# Those in the ordinary box, none in the others.
expect 'letters: 1=1 backspace=1 g=2 q=1 space=1$'
expect 'swipes: 1$'
expect 'passwordsOut: 4$'
expect 'lockedOut: 2$'
expect "app: $PKG sideways false taps 11 swipes 1$"
expect 'app: .*launcher.* taps 1 '

# The whole way through Shevery.
if [ -n "$SHEVERY" ]; then
    RELEASE=$(find "$(dirname "$APK")/.." -name app-release.apk | head -n1)
    connect_shevery "${RELEASE:-$APK}"
    shot 22-counting 3
    # Basic mode is offered once; the "basic" part tests it.
    tap text "Not now"; sleep 1
    # On the "finger travel" card, which does nothing.
    taps 3 180 1230
    press 300 2000 1; for y in 1900 1800 1700 1600; do press 300 $y 1; done; press 300 1600 0
    shot 23-counted 8
    adb shell ps -A -o USER,PID,NAME | grep -i 'shizuku\|shevery\|pulse' | tee -a "$NOTES"
    adb logcat -d | grep -iE 'shizuku|shevery|UserService|TouchService' | tail -n 400 > "$OUT/shevery-log.txt"
    grep -E 'ServiceStarter|UserServiceManager|UserServiceRecord' "$OUT/shevery-log.txt" | sed 's/^/log: /' | tail -n 80 | tee -a "$NOTES"
    [ -n "$(centre_of "3 taps")" ] || { note "SHEVERY: the page doesn't show 3 taps"; FAILED=1; }
    # The reader goes on while Pulse is closed, and what it counted is there when it's opened again.
    adb shell am kill "$PKG"; adb shell input keyevent KEYCODE_HOME; sleep 3; adb shell am kill "$PKG"; sleep 1
    adb shell pidof "$PKG" > /dev/null && note "Pulse was still running in the background"
    taps 2 540 1250
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    # Screen time through the reader, without Android's settings page.
    shot 24-again 8
    [ -n "$(centre_of "5 taps")" ] || { note "CLOSED: expected 5 taps after opening it again"; FAILED=1; }
    adb shell appops get "$PKG" GET_USAGE_STATS | tee -a "$NOTES" | grep -q allow && { note "USAGE: already allowed, so this tests nothing"; FAILED=1; }
    tap text "for screen time"
    shot 25-usage 4
    [ -n "$(centre_of "screen time")" ] || { note "USAGE: screen time isn't there"; FAILED=1; }
    adb shell appops get "$PKG" GET_USAGE_STATS > "$OUT/.ops"; grep -q allow "$OUT/.ops" || { note "USAGE: not allowed"; FAILED=1; }
    # Letters, typed in Pulse's own search.
    tap desc "Apps"; sleep 1; tap desc "Search"; sleep 4
    taps 2 540 1900; sleep 5
    shot 25b-typed 1
    adb shell input keyevent KEYCODE_BACK; sleep 1; tap desc "Close search"; sleep 1; tap desc "Today"
    shows "2 keys pressed" || { note "LETTERS: expected 2 on Today"; FAILED=1; }
    tap text "Keyboard"; shot 25c-keyboard 3; tap desc "Back"; sleep 1
    # An app that's left out: two taps in it don't count, and one on the home screen after that does.
    adb shell input swipe 540 1900 540 700 400; sleep 1
    tap text "Pulse"; sleep 2
    adb shell input swipe 540 1900 540 700 400; sleep 1
    tap text "Don't count this app"
    shot 26-left-out 3
    taps 2 800 1250; sleep 4
    tap desc "Back"; sleep 1
    adb shell input swipe 12 700 12 1900 400
    shot 27-after-left-out 5
    [ -n "$(centre_of "7 taps")" ] || { note "LEFT OUT: expected still 7 taps"; FAILED=1; }
    adb shell input keyevent KEYCODE_HOME; sleep 4; taps 1 540 1250
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    shot 28-others-count 8
    [ -n "$(centre_of "8 taps")" ] || { note "LEFT OUT: expected 8 taps, as other apps still count"; FAILED=1; }
fi
fi

# Basic mode: turned on through Shevery, counting by itself after a real restart, handing over to the exact reader and
# taking over again when Shevery goes. Looking at the screen (uiautomator) switches every accessibility service off for a
# moment, so while it counts this goes by the log, the windows and fixed places.
if part basic && [ -n "$SHEVERY" ]; then
BASIC="$PKG/$PKG.basic.BasicService"
adb shell pm clear "$PKG" > /dev/null
adb shell settings put secure show_ime_with_hard_keyboard 1
adb uninstall com.hamondev.shevery > /dev/null 2>&1 # there when every part runs on one emulator
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 4
tap text "Got it"; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 1 # the sheet that opens on a new phone
connect_shevery "$APK"
shows "Keep counting after a restart?" || { note "BASIC: it isn't offered"; FAILED=1; }
shot 40-basic-offer 1
# Another app's service, to see that it stays in the list. Android may itself take out one that isn't installed.
OTHER=com.example.reader/com.example.reader.ReaderService
adb shell settings put secure enabled_accessibility_services "$OTHER"; sleep 1
KEPT=$(adb shell settings get secure enabled_accessibility_services | grep -cF "$OTHER")
tap text "Turn on Basic mode"; sleep 6
adb shell settings get secure enabled_accessibility_services | tee -a "$NOTES" > "$OUT/.on"
grep -qF "$BASIC" "$OUT/.on" || { note "BASIC: Shevery didn't turn it on"; FAILED=1; }
[ "$KEPT" = 0 ] || grep -qF "$OTHER" "$OUT/.on" || { note "BASIC: another accessibility service was lost"; FAILED=1; }
# Whether Basic mode has its window up, so whether it counts; waits up to $2 seconds for "$1" (yes or no).
basic_is() {
    local end=$((SECONDS + $2)) now
    while :; do
        adb shell dumpsys window windows > "$OUT/.window" 2> /dev/null
        now=no; grep -q 'Pulse Basic mode' "$OUT/.window" && now=yes
        [ "$now" = "$1" ] && return 0
        [ $SECONDS -ge $end ] && return 1
        sleep 2
    done
}
basic_is no 5 || { note "BASIC: it counts while Shevery is connected"; FAILED=1; }
adb shell input keyevent KEYCODE_HOME; sleep 4
taps 2 540 1250; sleep 2
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 6
shows "2 taps" || { note "BASIC: expected 2 taps before the restart"; FAILED=1; }

note "restarting"; FROM=$SECONDS
adb reboot; sleep 15
timeout 240 adb wait-for-device
for _ in $(seq 120); do [ "$(timeout 20 adb shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
note "started again after $((SECONDS - FROM)) s"
sleep 5; adb shell wm dismiss-keyguard; adb shell setprop log.tag.PulseBasic VERBOSE; adb shell setprop log.tag.Haptics VERBOSE
adb shell svc power stayon true
# Nobody opens Pulse: Android has to start it.
if basic_is yes 120; then note "Basic mode counts, $((SECONDS - FROM)) s after the restart began"; else note "BASIC: it didn't start by itself after the restart"; FAILED=1; fi
adb shell ps -A -o NAME | grep -i 'shizuku\|pulse' | tee -a "$NOTES"
sleep 10; dismiss_system_dialogs; sleep 10
adb shell input keyevent KEYCODE_HOME; sleep 4
adb logcat -c
taps 2 540 1250
adb shell am start -W -a android.settings.SETTINGS > /dev/null; sleep 5
shot 41-basic-settings 0
press 540 1900 1; for y in 1700 1500 1300 1100 900; do press 540 $y 1; done; press 540 900 0; sleep 4
taps 1 540 1300; sleep 4
shot 42-basic-pressed 0
# Without stopping Pulse first, as Android then switches its accessibility service off. The flags (new task, clear it) make a
# new page; else the one that's open comes back, with its old box.
box() { adb shell am start -W -f 0x10008000 -n "$PKG/.touch.FieldsActivity" --ez "$1" true > /dev/null; sleep 5; }
box plain; taps 2 540 1900; sleep 1; box password; shot 43-basic-password 0
adb shell dumpsys input_method > "$OUT/.window"; grep -qiE 'inputType=0x[0-9a-f]*81\b' "$OUT/.window" || { note "BASIC: no password box is open, so this tests nothing"; FAILED=1; }
taps 2 540 1900; sleep 6
adb logcat -d -s PulseBasic > "$OUT/basic-log.txt"; sed 's/^/basic: /' "$OUT/basic-log.txt" | tee -a "$NOTES"
grep -q 'SWIPE at' "$OUT/basic-log.txt" || { note "BASIC: no swipe with a place"; FAILED=1; }
grep -q 'TAP at' "$OUT/basic-log.txt" || { note "BASIC: no tap with a place"; FAILED=1; }
[ "$(grep -c 'TAP ' "$OUT/basic-log.txt")" = 5 ] || { note "BASIC: expected 5 taps, none of them in the password box"; FAILED=1; }
adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
shot 44-basic-today 8
shows "7 taps" || { note "BASIC: expected 7 taps on Today"; FAILED=1; }
CALM=7
tap desc-start "Connection: "; shot 45-basic-sheet 2
adb shell input keyevent KEYCODE_BACK; sleep 1
tap desc "Heatmap"; shot 46-basic-heatmap 7
tap text "Include approximate places"; shot 47-basic-heatmap-included 3
tap desc "Settings"; tap text "Counting"; shot 48-basic-setting 7
tap desc "Back"; tap desc "Today"
CALM=0

# Shevery is back: the exact reader takes over by itself, and only that counts.
adb shell input keyevent KEYCODE_HOME
start_shevery; FROM=$SECONDS
if basic_is no 60; then note "handed over to Shevery after $((SECONDS - FROM)) s"; else note "BASIC: it goes on although Shevery is back"; FAILED=1; fi
# How many taps Today shows. The taps this test does on buttons count in Basic mode too, so from here on it compares.
taps_shown() {
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null; sleep 8
    look
    adb shell cat /sdcard/ui.xml | grep -oE 'text="[0-9,]+ taps?"' | head -n1 | tr -dc 0-9
}
N=$(taps_shown)
adb shell input keyevent KEYCODE_HOME; sleep 4; taps 2 540 1250; sleep 2
M=$(taps_shown); note "taps with Shevery back: $N, then 2 more: $M"
shot 49-exact-again 0
adb shell ps -A -o USER,PID,NAME | grep -i 'shizuku\|pulse' | tee -a "$NOTES"
[ "$M" = $((N + 2)) ] || { note "BASIC: 2 taps with Shevery back made $N into $M"; FAILED=1; }
# Shevery goes without a restart. Its reader has to end too, or both would count.
adb shell input keyevent KEYCODE_HOME; sleep 8
# Its starter first, as that starts the server again 5 seconds after it ends.
adb shell 'kill -9 $(pidof libshizuku.so); kill -9 $(pidof shizuku_server)'; FROM=$SECONDS
if basic_is yes 60; then note "took over $((SECONDS - FROM)) s after Shevery went"; else note "BASIC: it didn't take over when Shevery went"; FAILED=1; fi
adb shell ps -A -o USER,PID,NAME | grep -i 'shizuku\|pulse' | tee -a "$NOTES"
taps 1 540 1250; sleep 6
N=$(taps_shown); note "after Shevery went and 1 more: $N"
[ "$N" = $((M + 1)) ] || { note "BASIC: 1 tap after Shevery went made $M into $N"; FAILED=1; }
# Off again, in Pulse. By hand after that, as nothing can turn it on.
CALM=7
tap desc "Settings"; tap text "Counting"; tap text "Basic mode"; sleep 3
adb shell settings get secure enabled_accessibility_services | tee -a "$NOTES" > "$OUT/.on"
grep -qF "$BASIC" "$OUT/.on" && { note "BASIC: it's still on"; FAILED=1; }
CALM=0
tap text "Basic mode"; shot 50-basic-setup 3
shows "Open accessibility settings" || { note "BASIC: how to turn it on by hand isn't shown"; FAILED=1; }
rm -f "$OUT/.on"
fi

adb logcat -d > "$OUT/logcat.txt"
note "haptics played: $(grep -o 'Haptics *: .*' "$OUT/logcat.txt" | sed 's/.*: //' | tr -d '\r' | sort | uniq -c | awk '{printf "%s x%s, ", $2, $1}')"
adb logcat -d -b crash > "$OUT/crash.txt"
rm -f "$OUT/.net" "$OUT/.window" "$OUT/.ops" "$OUT/.ui.xml" "$OUT/.reader"
# It got to the end, so failing again would only take longer: CI tries once more only without this.
touch "$OUT/finished"
if grep -q "Process: $PKG" "$OUT/crash.txt"; then note "CRASH: see crash.txt"; exit 1; fi
if ! adb shell pidof "$PKG" > /dev/null; then note "The app isn't running at the end of the test"; exit 1; fi
[ "$FAILED" = 0 ] && note "Passed"
exit $FAILED
