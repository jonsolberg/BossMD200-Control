#!/usr/bin/env bash
# Installs the APK on the emulator, walks through the screens and captures screenshots + logcat.
set -x
mkdir -p shots
adb shell settings put global hide_error_dialogs 1
sleep 25
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS
adb install -r app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell am start -n se.jonsolberg.md200/.MainActivity
sleep 8
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS
sleep 1
shot() { adb exec-out screencap -p > "shots/$1.png"; }
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1)
W=${SIZE%x*}; H=${SIZE#*x}
NAVY=$((H - H * 7 / 100))
shot 01-pedal
# Turn RATE and PARAM 1 with a finger and pick another mode, then photograph the pedal again (01 and 08 must differ).
adb shell input swipe $((W * 44 / 100)) $((H * 36 / 100)) $((W * 80 / 100)) $((H * 36 / 100)) 500
adb shell input swipe $((W * 48 / 100)) $((H * 464 / 1000)) $((W * 48 / 100)) $((H * 40 / 100)) 500
adb shell input tap $((W * 37 / 100)) $((H * 466 / 1000))
sleep 2
shot 08-turned
adb shell am force-stop se.jonsolberg.md200
adb shell am start -n se.jonsolberg.md200/.MainActivity
sleep 4
adb shell input swipe $((W / 2)) $((H * 75 / 100)) $((W / 2)) $((H * 35 / 100)) 300
sleep 1
shot 02-pedal-scrolled
adb shell input swipe $((W / 2)) $((H * 75 / 100)) $((W / 2)) $((H * 15 / 100)) 300
sleep 1
shot 03-pedal-bottom
adb shell input tap $((W * 3 / 8)) $NAVY
sleep 2
shot 04-presets
adb shell input tap $((W * 5 / 8)) $NAVY
sleep 2
shot 05-settings
adb shell input tap $((W * 7 / 8)) $NAVY
sleep 2
shot 07-about
adb shell input tap $((W / 8)) $NAVY
sleep 1
adb shell settings put system user_rotation 1
adb shell settings put system accelerometer_rotation 0
sleep 3
shot 06-landscape
adb logcat -d > shots/logcat.txt
adb logcat -d | grep -E "AndroidRuntime|FATAL" > shots/crashes.txt || true
exit 0
