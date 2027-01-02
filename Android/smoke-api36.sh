#!/usr/bin/env bash
set -euo pipefail
repo="$PWD"
cd Android
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.lunesu.pengchauferry android.permission.ACCESS_COARSE_LOCATION
adb shell am start -W -n com.lunesu.pengchauferry/.FerryActivity
sleep 4
adb logcat -b crash -d -t 160
adb shell dumpsys activity activities | grep -E "topResumedActivity.*com.lunesu.pengchauferry/.FerryActivity"
adb shell uiautomator dump /sdcard/window.xml
adb shell cat /sdcard/window.xml | grep -Eo 'Peng Chau Ferries|Cheung Chau|Central|Discovery Bay|Mui Wo' | sort -u
adb exec-out screencap -p > "$repo/android-36.png"
./gradlew connectedDebugAndroidTest
