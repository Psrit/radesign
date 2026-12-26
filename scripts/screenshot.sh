#!/usr/bin/env bash
# Install the debug APK, launch the app and save a screenshot of every tab to
# target/shots/. Needs a running emulator (scripts/run-emulator.sh) and a
# built debug APK (scripts/build-app.sh).
#
# The tab positions are computed from the display's size and density, so any
# screen works. If the emulator asks for a PIN, put it in RADESIGN_PIN.
set -euo pipefail

. "$(dirname -- "${BASH_SOURCE[0]}")/common.sh"

radesign_require ANDROID_HOME "adb comes from the Android SDK's platform-tools"
adb="$ANDROID_HOME/platform-tools/adb$RADESIGN_EXE"
apk="$RADESIGN_ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
out="$RADESIGN_ROOT/target/shots"
device() { "$adb" -s emulator-5554 shell "$@"; }

[ -f "$apk" ] || radesign_die "no debug APK at $apk — run scripts/build-app.sh first"
"$adb" -s emulator-5554 get-state >/dev/null 2>&1 ||
    radesign_die "emulator-5554 is not running — run scripts/run-emulator.sh first"
mkdir -p "$out"

# Size and density in effect (a `wm` override counts), so that the taps scale.
size=$(device wm size | tr -d '\r')
density=$(device wm density | tr -d '\r')
W=$(grep -oE '[0-9]+x[0-9]+' <<<"$size" | tail -n 1 | cut -dx -f1)
H=$(grep -oE '[0-9]+x[0-9]+' <<<"$size" | tail -n 1 | cut -dx -f2)
D=$(grep -oE '[0-9]+' <<<"$density" | tail -n 1)
[ -n "$W" ] && [ -n "$H" ] && [ -n "$D" ] ||
    radesign_die "cannot read the display metrics: '$size' / '$density'"
echo "display ${W}x${H} at ${D} dpi"

"$adb" -s emulator-5554 install -r "$apk" >/dev/null

# Unlock: wake, dismiss the keyguard, then type the PIN if there is one.
device input keyevent KEYCODE_WAKEUP
device input keyevent KEYCODE_MENU
if [ -n "${RADESIGN_PIN:-}" ]; then
    device input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 300
    sleep 1
    device input text "$RADESIGN_PIN"
    device input keyevent KEYCODE_ENTER
fi
sleep 1
device am force-stop love.xiaomu.radesign >/dev/null 2>&1 || true
device am start -n love.xiaomu.radesign/.MainActivity >/dev/null
sleep 4

shot() { "$adb" -s emulator-5554 exec-out screencap -p > "$out/$1.png"; }
shot waveform

# The bottom bar has three equal tabs. It is 80 dp tall and sits on top of
# the navigation bar (0–48 dp), so 76 dp up from the bottom edge is inside
# the tabs in every case.
tab() { device input tap $((W * $1 / 6)) $((H - 76 * D / 160)); }
tab 3; sleep 2; shot radar
tab 5; sleep 2; shot antenna

echo "screenshots in $out/"
