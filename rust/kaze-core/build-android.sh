#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
JNI_LIBS_DIR="${PROJECT_ROOT}/app/src/main/jniLibs"

NDK_HOME="${ANDROID_NDK_HOME:-$(ls -d "${ANDROID_HOME:-/opt/android-sdk}/ndk/"* 2>/dev/null | sort -V | tail -n1)}"
if [[ -z "${NDK_HOME}" || ! -d "${NDK_HOME}" ]]; then
    echo "ERROR: Android NDK not found. Set ANDROID_NDK_HOME or install via sdkmanager." >&2
    exit 1
fi

TOOLCHAIN="${NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
API_LEVEL=23

export AR="${TOOLCHAIN}/llvm-ar"
export RANLIB="${TOOLCHAIN}/llvm-ranlib"

build_target() {
    local rust_target="$1"
    local abi="$2"
    local clang_prefix="$3"
    local cc_bin="${TOOLCHAIN}/${clang_prefix}${API_LEVEL}-clang"
    local env_target
    env_target="$(echo "${rust_target}" | tr '[:lower:]-' '[:upper:]_')"

    echo "=== Building kaze-core for ${abi} (${rust_target}) ==="
    mkdir -p "${JNI_LIBS_DIR}/${abi}"

    # 16 KB ELF alignment for Android 15+/16 compliance + NDK clang linker
    local rustflags="-C link-arg=-Wl,-z,max-page-size=16384"

    env \
        "CC_${rust_target//-/_}=${cc_bin}" \
        "AR_${rust_target//-/_}=${TOOLCHAIN}/llvm-ar" \
        "CARGO_TARGET_${env_target}_LINKER=${cc_bin}" \
        "CARGO_TARGET_${env_target}_AR=${TOOLCHAIN}/llvm-ar" \
        "CARGO_TARGET_${env_target}_RUSTFLAGS=${rustflags}" \
        cargo build --manifest-path "${SCRIPT_DIR}/Cargo.toml" --release --target "${rust_target}"

    local out_so="${SCRIPT_DIR}/target/${rust_target}/release/libkaze_core.so"
    cp "${out_so}" "${JNI_LIBS_DIR}/${abi}/libkaze_core.so"
    "${TOOLCHAIN}/llvm-strip" --strip-unneeded "${JNI_LIBS_DIR}/${abi}/libkaze_core.so" || true
    ls -lh "${JNI_LIBS_DIR}/${abi}/libkaze_core.so"
}

build_target "aarch64-linux-android"   "arm64-v8a"   "aarch64-linux-android"
build_target "armv7-linux-androideabi" "armeabi-v7a" "armv7a-linux-androideabi"
build_target "x86_64-linux-android"    "x86_64"      "x86_64-linux-android"
build_target "i686-linux-android"      "x86"         "i686-linux-android"

echo "=== Built all Android ABIs for libkaze_core.so ==="
ls -lh "${JNI_LIBS_DIR}"/*/libkaze_core.so
