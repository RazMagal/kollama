#!/usr/bin/env bash
#
# Cross-compile llama.cpp's `llama-server` for Android arm64 and drop it into the app as
# the bundled inference binary (libllamaserver.so). Run this before ./gradlew assembleDebug.
#
# Requirements:
#   - Android NDK (r26+). Set ANDROID_NDK_HOME (or ANDROID_NDK) to its path.
#   - cmake, git.
#
# Usage:
#   ANDROID_NDK_HOME=/path/to/ndk ./scripts/build-llama-server.sh [llama.cpp-git-ref]
#
set -euo pipefail

REF="${1:-master}"
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK:-}}"
if [[ -z "$NDK" || ! -d "$NDK" ]]; then
  echo "ERROR: set ANDROID_NDK_HOME to your Android NDK directory." >&2
  exit 1
fi

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/.build-llama"
DEST="$ROOT/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$DEST"

if [[ ! -d "$WORK/llama.cpp" ]]; then
  git clone https://github.com/ggml-org/llama.cpp "$WORK/llama.cpp"
fi
cd "$WORK/llama.cpp"
git fetch --all --tags --quiet || true
# If REF is a remote branch, reset the local branch onto it so re-runs with an existing
# clone actually pick up new upstream commits; tags/commits are checked out directly.
if git rev-parse --verify --quiet "refs/remotes/origin/$REF" >/dev/null; then
  git checkout --force -B "$REF" "origin/$REF"
else
  git checkout --force "$REF"
fi

cmake -B build-android \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-29 \
  -DCMAKE_BUILD_TYPE=Release \
  -DBUILD_SHARED_LIBS=OFF \
  -DGGML_OPENMP=OFF \
  -DLLAMA_CURL=OFF \
  -DLLAMA_BUILD_TESTS=OFF \
  -DLLAMA_BUILD_EXAMPLES=OFF

cmake --build build-android --target llama-server -j"$(nproc)"

# The server target lands under build-android/bin (name may be llama-server).
BIN="$(find build-android -type f -name 'llama-server' -perm -u+x | head -n1)"
if [[ -z "$BIN" ]]; then
  echo "ERROR: llama-server binary not found after build." >&2
  exit 1
fi

# Android only extracts & marks executable files named lib*.so from jniLibs.
cp "$BIN" "$DEST/libllamaserver.so"

# Strip symbols — a Release static llama-server keeps a large symbol/debug table
# (100+ MB). Stripping shrinks it by ~5-10x, shrinking the APK and on-device footprint.
STRIP="$(ls "$NDK"/toolchains/llvm/prebuilt/*/bin/llvm-strip 2>/dev/null | head -n1)"
if [[ -n "$STRIP" ]]; then
  "$STRIP" "$DEST/libllamaserver.so" || echo "WARN: strip failed, shipping unstripped binary"
fi
echo "OK: installed $(du -h "$DEST/libllamaserver.so" | cut -f1) -> $DEST/libllamaserver.so"
echo "Now build the app:  ./gradlew assembleDebug"
