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

# ---- pictures for the README: a filled library and a tidy status bar
PKG=se.jonsolberg.md200
adb shell settings put system user_rotation 0
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@"; }
demo enter; demo clock -e hhmm 1000; demo battery -e level 100 -e plugged false; demo notifications -e visible false
demo network -e wifi show -e level 4 -e fully true; demo network -e mobile hide
adb root; sleep 4; adb wait-for-device
OWNER=$(adb shell stat -c %U:%G /data/data/$PKG/files | tr -d '\r')
open_with() { # $1 = selected memory
  adb shell am force-stop $PKG
  adb push .github/demo/presets.json /data/data/$PKG/files/presets.json
  echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><int name=\"current\" value=\"$1\" /></map>" > /tmp/settings.xml
  adb shell mkdir -p /data/data/$PKG/shared_prefs
  adb push /tmp/settings.xml /data/data/$PKG/shared_prefs/settings.xml
  adb shell "chown -R $OWNER /data/data/$PKG/files /data/data/$PKG/shared_prefs; restorecon -R /data/data/$PKG"
  adb shell am start -n $PKG/.MainActivity
  sleep 5
}
open_with 4
adb shell input swipe $((W * 75 / 100)) 640 $((W * 75 / 100)) 432 2500   # past the connection notice, without a fling
sleep 1
shot readme-pedal
adb shell input tap $((W * 3 / 8)) $NAVY
sleep 2
adb shell input swipe $((W / 2)) $((H * 40 / 100)) $((W / 2)) $((H * 75 / 100)) 400
sleep 2
shot readme-presets
open_with 7
adb shell input swipe $((W * 75 / 100)) 640 $((W * 75 / 100)) 432 2500
sleep 1
shot readme-pedal-2
adb shell input swipe $((W / 2)) $((H * 84 / 100)) $((W / 2)) $((H * 10 / 100)) 400
adb shell input swipe $((W / 2)) $((H * 84 / 100)) $((W / 2)) $((H * 60 / 100)) 400
sleep 1
shot readme-live
adb logcat -d > shots/logcat.txt
adb logcat -d | grep -E "AndroidRuntime|FATAL" > shots/crashes.txt || true
exit 0
