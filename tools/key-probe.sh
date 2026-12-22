adb install -g app/build/outputs/apk/debug/app-debug.apk
P=io.github.stephenjoy98.pulse
CP=$(adb shell pm path $P | tr -d '\r' | head -n1 | sed 's/^package://')
adb shell settings put secure show_ime_with_hard_keyboard 1
probe() { echo "== $1"; adb shell "CLASSPATH=$CP app_process /system/bin $P.touch.KeyProbe" 2>&1; }
shown() { echo "shown, critical:"; adb shell dumpsys input_method --dump-priority CRITICAL | grep -iE "shown|visible" ; echo "full:"; adb shell dumpsys input_method | grep -iE "shown|visible"; }
sleep 20
probe "no keyboard"
adb shell am start -W -n $P/.touch.FieldsActivity --ez plain true; sleep 10
probe letters
shown
adb shell input tap 540 1900; sleep 1; probe "after a letter"
adb shell input tap 80 2090; sleep 1; probe "after shift"
adb shell input tap 80 2260; sleep 1; probe "after symbols"
adb shell input keyevent KEYCODE_BACK; sleep 2; echo "== closed"; shown
adb logcat -d -b crash | tail -20
echo "== reader"
adb shell am force-stop $P; adb shell am start -W -n $P/.touch.FieldsActivity --ez plain true; sleep 6
adb shell rm -f /data/local/tmp/pulse-stop
adb shell "CLASSPATH=$CP app_process /system/bin $P.touch.ReaderMain 1080 2400 90" > reader.txt 2>&1 & sleep 5
for xy in "540 1900" "540 1900" "160 1750" "160 1750" "540 2260" "540 1900" "160 1750"; do adb emu event mouse $xy 0 1 >/dev/null; adb emu event mouse $xy 0 0 >/dev/null; sleep 1.5; done
adb shell touch /data/local/tmp/pulse-stop; sleep 4; cat reader.txt
adb logcat -d | grep -iE "Pulse  *:|UiAutomation" | tail -20
