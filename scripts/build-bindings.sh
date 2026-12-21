#!/usr/bin/env bash
# Generate UniFFI Kotlin bindings + arm64-v8a shared library.
# Run inside WSL (uses the NDK at ~/.local/share/vistra-android-tools,
# same layout as the vistra project).
set -euo pipefail

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."

: "${ANDROID_NDK_HOME:=$HOME/.local/share/vistra-android-tools/android-ndk-r30}"
export ANDROID_NDK_HOME
export CARGO_TARGET_DIR="$PWD/target"
output="$CARGO_TARGET_DIR/android-bindings"
min_api=24

export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android${min_api}-clang"
test -x "$CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"

# 1. Host build with the bindgen CLI, generate Kotlin sources.
cargo build --release -p radar-core --features bindgen
"$CARGO_TARGET_DIR/release/radar-bindgen" generate \
    --library "$CARGO_TARGET_DIR/release/libradar_core.so" \
    --language kotlin --out-dir "$output/generated" --no-format

# 2. Android arm64 build.
cargo build --release --target aarch64-linux-android -p radar-core
mkdir -p "$output/jniLibs/arm64-v8a"
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libradar_core.so" \
    "$output/jniLibs/arm64-v8a/"

echo "bindings ready: $output"
