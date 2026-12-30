#!/usr/bin/env bash
# Optional CI input acquisition from upstream release metadata and pinned source revisions.
set -euo pipefail
: "${DEPS:?Pinned Base dependencies required}"
: "${ANDROID_NDK_HOME:?NDK required}"
out=${1:?Specify output directory}
mkdir -p "$out"; out=$(cd "$out" && pwd)
root=$(cd "$(dirname "$0")/.." && pwd)
download(){ curl --fail --location --retry 2 --connect-timeout 15 --max-time 300 "$1" -o "$2"; }
# Verified release asset digest; fail closed if the upstream asset is replaced.
url=https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar
digest=1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc
download "$url" "$out/sherpa-shared.aar"
echo "$digest  $out/sherpa-shared.aar" | sha256sum -c
unzip -p "$DEPS/sherpa.aar" jni/arm64-v8a/libsherpa-onnx-jni.so > "$out/sherpa-static-jni.so"
unzip -p "$out/sherpa-shared.aar" jni/arm64-v8a/libsherpa-onnx-jni.so > "$out/sherpa-shared-jni.so"
readelf="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
python3 - "$readelf" "$out/sherpa-static-jni.so" "$out/sherpa-shared-jni.so" <<'PYABI'
import re,subprocess,sys
def jni(path):
    return set(re.findall(r'Java_com_k2fsa_sherpa_onnx_[A-Za-z0-9_]+',subprocess.check_output([sys.argv[1],'--dyn-syms','--wide',path],text=True)))
old,new=jni(sys.argv[2]),jni(sys.argv[3])
# This pinned JNI exports named Java_* functions. A new registration-based ABI
# requires reviewing the retired wrapper shrink rules before signing an APK.
symbols=subprocess.check_output([sys.argv[1],'--dyn-syms','--wide',sys.argv[3]],text=True)
assert not re.search(r'\bJNI_OnLoad\b',symbols), "Unexpected JNI_OnLoad: review Sherpa wrapper reachability"
assert old and not old-new, f'Sherpa wrapper ABI missing: {old-new}'
PYABI
ORT_REV=33ca9628233dc8f002435e868d4c2e9f82766ca1
SPM_REV=31646a467d2051eb904e0b45de3a73e91fe1c1e3
# Exact Android ONNX distribution used by Sherpa v2.0.4, from its
# cmake/onnxruntime-android-aarch64.cmake. Headers match the shared library.
download https://github.com/csukuangfj/onnxruntime-libs/releases/download/v1.28.2/onnxruntime-android-1.28.2.zip "$out/ort.zip"
echo "01518867f78241138b6aa25925802e843a4fa9085af8d303d49e35bbb52aff4d  $out/ort.zip" | sha256sum -c
mkdir -p "$out/ort" "$out/spm"
python3 - "$out/ort.zip" "$out/ort/headers" <<'PYHEADERS'
import pathlib, sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    matches=[n for n in z.namelist() if n.endswith("headers/onnxruntime_cxx_api.h")]
    assert len(matches)==1, "Missing or ambiguous ORT headers"
    prefix=matches[0].removesuffix("onnxruntime_cxx_api.h")
    dest=pathlib.Path(sys.argv[2])
    dest.mkdir(parents=True,exist_ok=True)
    for n in z.namelist():
        if not n.startswith(prefix) or n.endswith("/"): continue
        rel=pathlib.PurePosixPath(n[len(prefix):])
        assert len(rel.parts)==1 and rel.suffix==".h", f"Unexpected header path {n}"
        (dest/rel.name).write_bytes(z.read(n))
PYHEADERS
test -s "$out/ort/headers/onnxruntime_cxx_api.h"
download "https://raw.githubusercontent.com/microsoft/onnxruntime/$ORT_REV/LICENSE" "$out/ort/LICENSE"
download "https://raw.githubusercontent.com/microsoft/onnxruntime/$ORT_REV/ThirdPartyNotices.txt" "$out/ort/ThirdPartyNotices.txt"
download "https://codeload.github.com/google/sentencepiece/tar.gz/$SPM_REV" "$out/spm.tar.gz"
tar -xzf "$out/spm.tar.gz" -C "$out/spm" --strip-components=1
unzip -p "$DEPS/mpv.aar" jni/arm64-v8a/libc++_shared.so > "$out/mpv-cpp.so"
SHERPA_SHARED_AAR="$out/sherpa-shared.aar" SHERPA_SHARED_SHA256="$digest" ORT_HEADERS="$out/ort/headers" \
  SPM_SOURCE="$out/spm" MPV_CPP_LIB="$out/mpv-cpp.so" bash "$root/tools/build-shared-ort-pack.sh" "$out/pack"
mkdir -p "$out/pack/notices"
cp "$out/ort/LICENSE" "$out/pack/notices/ONNX-Runtime-LICENSE.txt"
cp "$out/ort/ThirdPartyNotices.txt" "$out/pack/notices/ONNX-Runtime-ThirdPartyNotices.txt"
cp "$out/spm/LICENSE" "$out/pack/notices/SentencePiece-LICENSE.txt"
download https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/v2.0.4/LICENSE "$out/pack/notices/Sherpa-ONNX-LICENSE.txt"
printf 'Sherpa release v2.0.4 AAR sha256 %s\nORT %s\nSentencePiece %s\n' "$digest" "$ORT_REV" "$SPM_REV" > "$out/pack/notices/source-revisions.txt"
