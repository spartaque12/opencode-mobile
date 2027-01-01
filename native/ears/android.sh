#!/usr/bin/env bash
# libears.so for 64-bit phones into jniLibs. 32-bit ones get none: the app keeps Android's recognizer there.
set -euo pipefail
cd "$(dirname "$0")"
NDK="${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_HOME:-}}"
test -d "$NDK" || { echo "no Android NDK"; exit 1; }
rustup target add aarch64-linux-android
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"
cargo build --release --target aarch64-linux-android
mkdir -p ../../app/src/main/jniLibs/arm64-v8a
cp target/aarch64-linux-android/release/libears.so ../../app/src/main/jniLibs/arm64-v8a/
