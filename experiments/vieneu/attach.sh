#!/usr/bin/env bash
# Apply ONLY to the experimental checkout of the pinned Sherpa source.
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
dst="$1/sherpa-onnx/jni"
test -f "$dst/CMakeLists.txt"
cp "$root"/{nano.h,nano-jni.cc,nano-text.h,nano-text-jni.cc} "$dst/"
sea="$2"
test -s "$sea/target/aarch64-linux-android/release/libsea_g2p_rs.a"
cp "$sea/include/sea_g2p.h" "$dst/"
grep -Fq 'target_sources(sherpa-onnx-jni PRIVATE nano-jni.cc)' "$dst/CMakeLists.txt" ||
  printf '\ntarget_sources(sherpa-onnx-jni PRIVATE nano-jni.cc)\ntarget_compile_features(sherpa-onnx-jni PRIVATE cxx_std_17)\n' >> "$dst/CMakeLists.txt"

cat >> "$dst/CMakeLists.txt" <<CMAKE
target_sources(sherpa-onnx-jni PRIVATE nano-text-jni.cc)
target_link_libraries(sherpa-onnx-jni "$sea/target/aarch64-linux-android/release/libsea_g2p_rs.a" log dl m)
CMAKE
