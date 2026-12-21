#!/usr/bin/env bash
# Install the debug APK, launch the app (unlocking the AVD PIN), and capture
# screenshots of all tabs. Run inside WSL from the repo root.
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
sdk="$HOME/.local/share/vistra-android-tools/sdk"
adb="$sdk/platform-tools/adb"
apk="android/app/build/outputs/apk/debug/app-debug.apk"
out="target/shots"
mkdir -p "$out"

"$adb" install -r "$apk" >/dev/null
"$adb" shell input keyevent KEYCODE_WAKEUP
"$adb" shell input keyevent 82
"$adb" shell input swipe 540 1800 540 600 200
sleep 1
"$adb" shell input text 1234
"$adb" shell input keyevent 66
sleep 1
"$adb" shell am force-stop love.xiaomu.radesign || true
"$adb" shell am start -n love.xiaomu.radesign/.MainActivity
sleep 4
"$adb" exec-out screencap -p > "$out/waveform.png"

# Bottom tabs (screen overridden to 540x1200): centers at x=90/270/450, y~1160.
"$adb" shell input tap 270 1160
sleep 2
"$adb" exec-out screencap -p > "$out/radar.png"

"$adb" shell input tap 450 1160
sleep 2
"$adb" exec-out screencap -p > "$out/antenna.png"

echo "screenshots in $out/"
