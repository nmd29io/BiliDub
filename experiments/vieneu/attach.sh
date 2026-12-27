#!/usr/bin/env bash
# Apply ONLY to the experimental checkout of the pinned Sherpa source.
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
dst="$1/sherpa-onnx/jni"
test -f "$dst/CMakeLists.txt"
cp "$root"/{nano.h,nano-jni.cc} "$dst/"
grep -Fq 'target_sources(sherpa-onnx-jni PRIVATE nano-jni.cc)' "$dst/CMakeLists.txt" ||
  printf '\ntarget_sources(sherpa-onnx-jni PRIVATE nano-jni.cc)\ntarget_compile_features(sherpa-onnx-jni PRIVATE cxx_std_17)\n' >> "$dst/CMakeLists.txt"
