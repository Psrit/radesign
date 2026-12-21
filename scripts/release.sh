#!/usr/bin/env bash
# Build + sign the release APK (run inside WSL).
#
# First run creates the release keystore at signing/radesign-release.jks
# (git-ignored); keytool prompts for the password, hidden, with a repeat to
# confirm. Every later run prompts for the password once to sign.
#
# For CI/testing the password can instead be provided via
# RADESIGN_KEYSTORE_PASSWORD; the keystore path/alias via RADESIGN_KEYSTORE /
# RADESIGN_KEY_ALIAS.
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."   # repo root

KS=${RADESIGN_KEYSTORE:-signing/radesign-release.jks}
# Gradle resolves storeFile against the app project dir — always hand it an
# absolute path (the repo-root cd already happened above).
case "$KS" in
    /*) ;;
    *) KS="$PWD/$KS" ;;
esac
ALIAS=${RADESIGN_KEY_ALIAS:-radesign}

export JAVA_HOME=${JAVA_HOME:-/mnt/d/Code/vistra-android-tools/jre/usr/lib/jvm/java-21-openjdk-amd64}
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/share/vistra-android-tools/sdk}
export GRADLE_USER_HOME=${GRADLE_USER_HOME:-$HOME/.local/share/vistra-android-tools/gradle-cache}
KEYTOOL="$JAVA_HOME/bin/keytool"
GRADLE="$HOME/.local/share/vistra-android-tools/gradle-8.11.1/bin/gradle"

mkdir -p "$(dirname -- "$KS")"

# Create the keystore on first use (PKCS12: the key password equals the
# store password, so a single secret is needed).
if [ ! -f "$KS" ]; then
    echo "== No keystore at $KS — creating a new one =="
    if [ -n "${RADESIGN_KEYSTORE_PASSWORD:-}" ]; then
        "$KEYTOOL" -genkeypair -v -keystore "$KS" -storetype PKCS12 \
            -alias "$ALIAS" -keyalg RSA -keysize 4096 -validity 10950 \
            -dname "CN=radesign, OU=radesign, O=radesign, C=CN" \
            -storepass "$RADESIGN_KEYSTORE_PASSWORD"
    else
        "$KEYTOOL" -genkeypair -v -keystore "$KS" -storetype PKCS12 \
            -alias "$ALIAS" -keyalg RSA -keysize 4096 -validity 10950 \
            -dname "CN=radesign, OU=radesign, O=radesign, C=CN"
    fi
    echo "== Keystore created. Keep $KS safe and never commit it. =="
fi

if [ -z "${RADESIGN_KEYSTORE_PASSWORD:-}" ]; then
    read -rsp "Keystore password: " RADESIGN_KEYSTORE_PASSWORD
    echo
    export RADESIGN_KEYSTORE_PASSWORD
fi
export RADESIGN_KEYSTORE="$KS"
export RADESIGN_KEY_ALIAS="$ALIAS"

cd android
"$GRADLE" --console=plain -q :app:assembleRelease

APK=app/build/outputs/apk/release/app-release.apk
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
"$BT/apksigner" verify --print-certs "$APK" | head -6
echo
echo "signed release APK: $(pwd)/$APK"
