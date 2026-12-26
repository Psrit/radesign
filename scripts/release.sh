#!/usr/bin/env bash
# Build and sign the release APK.
#
# First run creates the release keystore at signing/radesign-release.jks
# (git-ignored); keytool prompts for the password, hidden, with a repeat to
# confirm. Every later run prompts for the password once to sign.
#
# For CI/testing the password can instead be provided via
# RADESIGN_KEYSTORE_PASSWORD; the keystore path/alias via RADESIGN_KEYSTORE /
# RADESIGN_KEY_ALIAS.
set -euo pipefail

. "$(dirname -- "${BASH_SOURCE[0]}")/common.sh"

KS=${RADESIGN_KEYSTORE:-signing/radesign-release.jks}
# Gradle resolves storeFile against the app project dir — always hand it an
# absolute path.
case "$KS" in
    /*|[A-Za-z]:[\\/]*) ;;
    *) KS="$RADESIGN_ROOT/$KS" ;;
esac
ALIAS=${RADESIGN_KEY_ALIAS:-radesign}

# keytool and java (apksigner) come from JAVA_HOME, or from PATH.
[ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH"
KEYTOOL=${JAVA_HOME:+$JAVA_HOME/bin/}keytool
command -v "$KEYTOOL" >/dev/null 2>&1 ||
    radesign_die "keytool not found — set JAVA_HOME to a JDK, or put keytool on PATH"
radesign_require ANDROID_HOME "apksigner comes from the Android SDK's build-tools"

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

radesign_gradle --console=plain -q :app:assembleRelease

APK="$RADESIGN_ROOT/android/app/build/outputs/apk/release/app-release.apk"
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)
[ -f "$BT/lib/apksigner.jar" ] || radesign_die "apksigner.jar not found under $ANDROID_HOME/build-tools"
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar "$BT/lib/apksigner.jar" verify --verbose --print-certs "$APK" |
    grep -E '^(Verifies|Number of signers|Signer #1 certificate (DN|SHA-256))'
echo
echo "signed release APK: $APK"
