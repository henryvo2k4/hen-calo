#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust-core"
ANDROID_APP_DIR="$ROOT_DIR/android-app/app"
JNI_LIBS_DIR="$ANDROID_APP_DIR/src/main/jniLibs"
KOTLIN_BINDINGS_DIR="$ANDROID_APP_DIR/src/main/java"

# Auto-detect latest installed Android NDK if ANDROID_NDK_HOME is not set
if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
    SDK_ROOT="${ANDROID_HOME:-$HOME/Android/Sdk}"
    if [[ -d "$SDK_ROOT/ndk" ]]; then
        LATEST_NDK="$(ls -1 "$SDK_ROOT/ndk" | sort -V | tail -n 1)"
        export ANDROID_NDK_HOME="$SDK_ROOT/ndk/$LATEST_NDK"
    fi
fi

echo "==> Using ANDROID_NDK_HOME=${ANDROID_NDK_HOME:-unset}"
mkdir -p "$JNI_LIBS_DIR" "$KOTLIN_BINDINGS_DIR"

cd "$RUST_DIR"

echo "==> 1/3 Building Rust cdylib for Android targets (arm64-v8a, armeabi-v7a, x86_64)..."
cargo ndk \
    -t arm64-v8a \
    -t armeabi-v7a \
    -t x86_64 \
    -o "$JNI_LIBS_DIR" \
    build --release --lib

echo "==> 2/3 Building unstripped host library for UniFFI metadata extraction..."
cargo build --lib

HOST_LIB="$RUST_DIR/target/debug/libhen_calo_core.so"
if [[ "$(uname)" == "Darwin" ]]; then
    HOST_LIB="$RUST_DIR/target/debug/libhen_calo_core.dylib"
fi

echo "==> 3/3 Generating Kotlin UniFFI bindings..."
cargo run --bin uniffi-bindgen -- generate \
    --library "$HOST_LIB" \
    --language kotlin \
    --config "$RUST_DIR/uniffi.toml" \
    --out-dir "$KOTLIN_BINDINGS_DIR"

echo "==> Done! Native libs and Kotlin bindings are ready in android-app/app/src/main/"
ls -lh "$JNI_LIBS_DIR"/*/*.so
