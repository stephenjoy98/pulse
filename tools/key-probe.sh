adb install -g app/build/outputs/apk/debug/app-debug.apk
P=io.github.stephenjoy98.pulse
CP=$(adb shell pm path $P | tr -d '\r' | head -n1 | sed 's/^package://')
adb shell settings put secure show_ime_with_hard_keyboard 1
probe() { echo "== $1"; adb shell "CLASSPATH=$CP app_process /system/bin $P.touch.KeyProbe" 2>&1; }
sleep 20
probe "no keyboard"
adb shell am start -W -n $P/.touch.FieldsActivity --ez plain true; sleep 10
probe letters
adb shell input tap 540 1900; sleep 1; probe "after a letter"
adb shell input tap 80 2090; sleep 1; probe "after shift"
adb shell input tap 80 2260; sleep 1; probe "after symbols"
adb shell dumpsys input_method --dump-priority CRITICAL | head -60
adb shell dumpsys input_method | grep -iE "mCurMethodId|mCurId|inputShown|EditorInfo|inputType|fieldId|packageName" | head -40
adb logcat -d -b crash | tail -20
