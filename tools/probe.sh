#!/usr/bin/env bash
# Temporary: what the keyboard service says about the focused box.
O=probe-output; mkdir -p $O; P=io.github.stephenjoy98.pulse
adb install -r "$1"; adb shell settings put secure show_ime_with_hard_keyboard 1
for k in none password pin; do
  adb shell am force-stop $P; adb shell am start -W -n $P/.touch.FieldsActivity --ez $k true > /dev/null; sleep 5
  adb shell "time dumpsys input_method" > $O/im-$k.txt 2>&1
  adb shell "time dumpsys input_method --dump-priority CRITICAL" > $O/critical-$k.txt 2>&1
  adb exec-out screencap -p > $O/$k.png
done
adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell "time dumpsys input_method" > $O/im-home.txt 2>&1
adb shell "cmd statusbar expand-notifications"; sleep 2; adb shell dumpsys activity activities | grep -iE 'focused|resumed' > $O/activities.txt
wc -c $O/*.txt; true
