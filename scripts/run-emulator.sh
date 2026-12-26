#!/usr/bin/env bash
# Start an Android emulator headlessly in the background and wait until it has
# booted.
#
#   scripts/run-emulator.sh [AVD] [extra emulator arguments...]
#
# AVD defaults to $RADESIGN_AVD, then to the one scripts/setup-tools.sh
# creates. List the available names with: emulator -list-avds
# Stop it with: adb -s emulator-5554 emu kill
set -euo pipefail

. "$(dirname -- "${BASH_SOURCE[0]}")/common.sh"

radesign_require ANDROID_HOME "emulator and adb come from the Android SDK"
emulator="$ANDROID_HOME/emulator/emulator$RADESIGN_EXE"
adb="$ANDROID_HOME/platform-tools/adb$RADESIGN_EXE"
avd=${1:-${RADESIGN_AVD:-radesign_api35}}
[ $# -gt 0 ] && shift
[ -x "$emulator" ] || radesign_die "no emulator at $emulator (sdkmanager \"emulator\")"

if "$adb" -s emulator-5554 get-state >/dev/null 2>&1; then
    echo "emulator-5554 is already running"
    exit 0
fi

mkdir -p "$RADESIGN_ROOT/target"
log="$RADESIGN_ROOT/target/emulator.log"
# swiftshader renders without a GPU and has no Vulkan, hence both flags.
nohup "$emulator" -avd "$avd" "$@" \
    -no-window -no-audio -no-boot-anim -no-snapshot \
    -gpu swiftshader -feature -Vulkan -memory 2048 -cores 2 -port 5554 \
    > "$log" 2>&1 &
echo "emulator '$avd' starting (log: $log)"

for _ in $(seq 1 100); do
    if "$adb" -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | grep -q 1; then
        echo "boot complete"
        exit 0
    fi
    sleep 3
done
radesign_die "boot timed out — see $log"
