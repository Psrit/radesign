#!/usr/bin/env bash
# Generate the UniFFI Kotlin bindings and the arm64-v8a shared library into
# target/android-bindings/, where the Gradle build in android/ picks them up.
# Run this whenever Rust code under crates/ changes.
#
# Needs the Rust Android target (rustup target add aarch64-linux-android) and
# ANDROID_NDK_HOME: only the NDK's clang toolchain is used, to link for Android.
set -euo pipefail

. "$(dirname -- "${BASH_SOURCE[0]}")/common.sh"

radesign_require ANDROID_NDK_HOME "the Android NDK supplies the linker for the Rust library"

# The NDK ships its clang toolchain per host OS; on Windows it is wrapped in
# .cmd shims around clang.exe.
case "$RADESIGN_HOST" in
    windows) ndk_host=windows-x86_64; linker_ext=.cmd ;;
    linux)   ndk_host=linux-x86_64;   linker_ext= ;;
    macos)
        case "$(uname -m)" in arm64) ndk_host=darwin-arm64 ;; *) ndk_host=darwin-x86_64 ;; esac
        linker_ext= ;;
esac

# Must match minSdk in android/app/build.gradle.
min_api=24
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$ndk_host/bin/aarch64-linux-android${min_api}-clang$linker_ext"
[ -f "$CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER" ] ||
    radesign_die "no Android linker at $CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER — is ANDROID_NDK_HOME an NDK for this host?"

export CARGO_TARGET_DIR="$RADESIGN_ROOT/target"
output="$CARGO_TARGET_DIR/android-bindings"

# 1. Host build: the bindgen CLI reads the interface metadata out of the
#    library compiled for the host, then emits the Kotlin sources.
cargo build --release -p radar-core --features bindgen
case "$RADESIGN_HOST" in
    windows) host_lib=radar_core.dll ;;
    macos)   host_lib=libradar_core.dylib ;;
    *)       host_lib=libradar_core.so ;;
esac
"$CARGO_TARGET_DIR/release/radar-bindgen$RADESIGN_EXE" generate \
    --library "$CARGO_TARGET_DIR/release/$host_lib" \
    --language kotlin --out-dir "$output/generated" --no-format

# 2. Android arm64 build.
cargo build --release --target aarch64-linux-android -p radar-core
mkdir -p "$output/jniLibs/arm64-v8a"
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libradar_core.so" "$output/jniLibs/arm64-v8a/"

echo "bindings ready: $output"
