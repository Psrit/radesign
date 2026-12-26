#!/usr/bin/env bash
# Build the debug APK with Gradle:
#   android/app/build/outputs/apk/debug/app-debug.apk
# Extra arguments are passed on to Gradle (for example -q or --offline).
set -euo pipefail

. "$(dirname -- "${BASH_SOURCE[0]}")/common.sh"

command -v java >/dev/null 2>&1 || [ -n "${JAVA_HOME:-}" ] ||
    radesign_die "no Java found — set JAVA_HOME to a JDK (scripts/setup-tools.sh writes it to .env.local.<host>)"
# Gradle takes the SDK from ANDROID_HOME, or from android/local.properties
# (which Android Studio creates).
if [ -z "${ANDROID_HOME:-}" ] && [ ! -f "$RADESIGN_ROOT/android/local.properties" ]; then
    radesign_die "ANDROID_HOME is not set (the Android SDK) — run scripts/setup-tools.sh"
fi

radesign_gradle --console=plain :app:assembleDebug "$@"
echo "debug APK: $RADESIGN_ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
