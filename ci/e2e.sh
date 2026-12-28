#!/usr/bin/env bash
# Runs on a booted emulator: start Shizuku, test the app, take screenshots.
set -euo pipefail
OUT="$PWD/ci-out"
PKG=com.biaruuu.biartube
mkdir -p "$OUT/shots"
trap 'adb logcat -d -s BiartubeE2E:* AndroidRuntime:E ShizukuServer:* > "$OUT/logcat.txt" || true' EXIT

gh release download -R RikkaApps/Shizuku -p '*.apk' -D /tmp/shizuku
adb install /tmp/shizuku/*.apk
adb shell monkey -p moe.shizuku.privileged.api -c android.intent.category.LAUNCHER 1
sleep 8
APK_PATH=$(adb shell pm path moe.shizuku.privileged.api | head -1 | sed 's/^package://' | tr -d '\r')
STARTER="$(dirname "$APK_PATH")/lib/x86_64/libshizuku.so"
if adb shell "[ -f $STARTER ]"; then
  adb shell "$STARTER" | tee "$OUT/shizuku.txt"
else
  adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh | tee "$OUT/shizuku.txt"
fi

adb install app/build/outputs/apk/debug/app-debug.apk
adb install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/instrument.txt"
grep -q '^OK (' "$OUT/instrument.txt"

shoot() { # size-name width height density
  adb shell wm size "$2x$3"
  adb shell wm density "$4"
  for night in no yes; do
    adb shell cmd uimode night "$night"
    for tab in 0 1 2 3; do
      adb shell am force-stop "$PKG"
      adb shell am start -W -n "$PKG/.MainActivity" --ei tab "$tab" > /dev/null
      sleep 5
      adb shell pidof "$PKG" > /dev/null
      adb exec-out screencap -p > "$OUT/shots/$1-$night-$tab.png"
    done
  done
}
shoot phone 720 1600 320
shoot small 640 1136 320
shoot tablet 1600 2560 320
adb shell wm size reset
adb shell wm density reset

# The release APK must also install and start.
adb uninstall "$PKG"
adb install app/build/outputs/apk/release/app-release.apk
adb shell am start -W -n "$PKG/.MainActivity"
sleep 5
adb shell pidof "$PKG"
adb exec-out screencap -p > "$OUT/shots/release.png"
