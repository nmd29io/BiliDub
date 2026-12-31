#!/usr/bin/env bash
# Build one optional QuickJS/letters native extension, not a new ONNX Runtime.
# Downloads are pinned by digest from the upstream release / existing ORT revision.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
out=${1:?Output directory required}
: "${ANDROID_NDK_HOME:?Android NDK required}"
mkdir -p "$out"; out=$(cd "$out" && pwd)
deps=${VIETTINY_DEPS:-$out/inputs}
mkdir -p "$deps"; deps=$(cd "$deps" && pwd)
download(){
  local url=$1 file=$2 sha=$3
  if [[ -f "$file" ]] && printf '%s  %s\n' "$sha" "$file" | sha256sum -c --status; then return; fi
  curl --fail --location --retry 2 --connect-timeout 15 --max-time 120 "$url" -o "$file.part"
  printf '%s  %s\n' "$sha" "$file.part" | sha256sum -c
  mv "$file.part" "$file"
}
download https://github.com/quickjs-ng/quickjs/releases/download/v0.19.0/quickjs-amalgam.zip "$deps/quickjs.zip" 755a7a2f1c432402e31d7b7e903be09ce30d73a3be6ed4c9f219e1c0621946c7
# Extract only the two known build inputs from the verified archive.
mkdir -p "$out/quickjs" "$out/ort"
for f in quickjs-amalgam.c quickjs.h; do unzip -p "$deps/quickjs.zip" "$f" > "$out/quickjs/$f"; done
ORT=https://raw.githubusercontent.com/microsoft/onnxruntime/33ca9628233dc8f002435e868d4c2e9f82766ca1/include/onnxruntime/core/session
download "$ORT/onnxruntime_c_api.h" "$deps/onnxruntime_c_api.h" b69a133143c0da61782b2b02cc8a620d21ac139231fd211719776d10385135c1
download "$ORT/onnxruntime_ep_c_api.h" "$deps/onnxruntime_ep_c_api.h" db86df0f846b8d3bdbf429a5c76c5805293196575ca3c475878612591cd18e51
download "$ORT/onnxruntime_error_code.h" "$deps/onnxruntime_error_code.h" 5ce3b054e798eced8d14f5b86e98692fd33470463f96194ce0700a2d53dd8721
for f in onnxruntime_c_api.h onnxruntime_ep_c_api.h onnxruntime_error_code.h; do cp "$deps/$f" "$out/ort/"; done
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
lib="$out/libbilidub-viettiny.so"
"$bin/aarch64-linux-android26-clang" -std=gnu11 -D_GNU_SOURCE -Os -fPIC -shared -fvisibility=hidden -ffunction-sections -fdata-sections \
    -I"$out/quickjs" -I"$out/ort" "$out/quickjs/quickjs-amalgam.c" "$root/tools/viettiny/frontend.c" "$root/tools/viettiny/bridge.c" \
    -Wl,--gc-sections,-z,defs,-z,relro,-z,now,-z,max-page-size=16384 -Wl,-soname,libbilidub-viettiny.so \
    -Wl,--version-script,"$root/tools/viettiny/exports.map" -lm -ldl -pthread -o "$lib"
"$bin/llvm-strip" --strip-unneeded "$lib"
python3 - "$out" "$bin/llvm-readelf" "$root" <<'PY'
import hashlib, pathlib, re, subprocess, sys, zipfile
out,root=pathlib.Path(sys.argv[1]),pathlib.Path(sys.argv[3])
lib=out/'libbilidub-viettiny.so'
readelf=lambda *args:subprocess.check_output([sys.argv[2],*args,str(lib)],text=True)
assert 'AArch64' in readelf('-h'), 'Not arm64'
needed=set(re.findall(r'Shared library: \[([^]]+)\]',readelf('-d')))
assert needed <= {'libc.so','libm.so','libdl.so','liblog.so','libandroid.so','libatomic.so'}, needed
expected={'Java_io_nmd29_wvttsbridge_runtime_VietTinyText_native'+x for x in ('Open','Read','Close')}
symbols=set(re.findall(r'Java_io_nmd29_wvttsbridge_[A-Za-z0-9_]+',readelf('--dyn-syms','--wide')))
assert symbols==expected,(symbols,expected)
assert 0<lib.stat().st_size<=4*1024*1024
(out/'viettiny-quickjs-sha256.txt').write_text(hashlib.sha256(lib.read_bytes()).hexdigest()+'\n')
with zipfile.ZipFile(out/'BiliDub-viettiny-quickjs-arm64.zip','w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
    z.write(lib,lib.name)
(out/'QuickJS-LICENSE.txt').write_bytes((root/'android-tts-bridge/app/src/main/assets/viettiny/QUICKJS-LICENSE').read_bytes())
print(f'Verified standalone QuickJS/letters JNI: {lib.stat().st_size} bytes')
PY
python3 "$root/tools/verify-viettiny-runtime.py" "$out"
