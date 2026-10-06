#!/usr/bin/env bash
# Runs StoreScreenshotsTest on the emulator and pulls the PNGs into store/screenshots/phone.
# Usage: capture-store-screenshots.sh <app-debug.apk> <app-debug-androidTest.apk>
set -euo pipefail
APK=$1
TEST_APK=$2
PKG=io.github.kingofflame.tapgo.debug
OUT=store/screenshots/phone

adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install -r -g "$APK"
adb install -r -g "$TEST_APK"
adb logcat -c

adb shell am instrument -w -r \
  -e annotation io.github.kingofflame.tapgo.e2e.StoreScreenshot \
  "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee instrument.log
grep -q "OK (1 test)" instrument.log || { echo "Screenshot capture failed"; adb logcat -d | grep -iE "TapGo|AndroidRuntime|TestRunner" | tail -200; exit 1; }

rm -rf "$OUT" && mkdir -p "$OUT"
adb pull "/sdcard/Android/data/$PKG/files/screenshots/." "$OUT/"
ls -la "$OUT"
bash scripts/check-logcat.sh
