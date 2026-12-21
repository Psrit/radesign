#!/usr/bin/env bash
# Launch the headless Android emulator (WSL) in the background.
# Usage: bash scripts/run-emulator.sh   (from repo root, inside WSL)
set -euo pipefail
sdk="$HOME/.local/share/vistra-android-tools/sdk"
export ANDROID_USER_HOME="$HOME/.local/share/vistra-android-tools/android-user"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"

nohup "$sdk/emulator/emulator" -avd Vistra_API_35 \
    -no-window -no-audio -no-boot-anim -no-snapshot \
    -gpu swiftshader -feature -Vulkan -memory 2048 -cores 2 -port 5554 \
    > "$PWD/target/emulator.log" 2>&1 &

echo "emulator starting (pid $!), waiting for boot..."
"$sdk/platform-tools/adb" wait-for-device
# wait for sys.boot_completed
for i in $(seq 1 120); do
    if "$sdk/platform-tools/adb" shell getprop sys.boot_completed 2>/dev/null | grep -q 1; then
        echo "boot complete"
        exit 0
    fi
    sleep 3
done
echo "boot timeout" >&2
exit 1
