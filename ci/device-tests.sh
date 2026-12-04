#!/bin/bash
# Runs the on-device tests on the CI emulator and collects reports and screenshots.
OUT="$1"
mkdir -p "$OUT"
APP=com.kodawick.smartmeterpak.debug
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
adb shell settings put global hide_error_dialogs 1
adb shell settings put global anr_show_background 0
sleep 40
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
adb shell input keyevent KEYCODE_HOME
adb shell getprop ro.build.version.release > "$OUT/android-version.txt"
adb shell wm size > "$OUT/screen-size.txt"
adb install -r -g app/build/outputs/apk/debug/app-debug.apk 2>&1 | tail -2
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk 2>&1 | tail -2
adb shell pm grant $APP android.permission.POST_NOTIFICATIONS 2>/dev/null || true
# Status bar: fixed clock, full battery, no notification icons, for clean store screenshots.
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter > /dev/null 2>&1
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1004 > /dev/null 2>&1
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false > /dev/null 2>&1
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false > /dev/null 2>&1
adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e level 4 -e datatype none > /dev/null 2>&1
run() {
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
  echo "=== $1"
  timeout 1500 adb shell am instrument -w -r -e class "com.kodawick.smartmeterpak.$1" $APP.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/$1.txt" 2>&1
  grep -E "^OK \(|FAILURES!!!|Tests run:|INSTRUMENTATION_FAILED|Process crashed|shortMsg" "$OUT/$1.txt" | tee -a "$OUT/summary.txt"
}
adb logcat -c
run RepositoryTest
run OnlineBillTest
run SecurityTest
run ScreenshotTour
adb pull /sdcard/Android/data/$APP/files/screens "$OUT/" > /dev/null 2>&1 || true
adb logcat -d -v time > "$OUT/logcat-full.txt" 2>&1
grep -E "AndroidRuntime|FATAL|SmartMeter|kodawick" "$OUT/logcat-full.txt" | tail -400 > "$OUT/logcat.txt"
ls -la "$OUT" "$OUT/screens" 2>/dev/null
exit 0
