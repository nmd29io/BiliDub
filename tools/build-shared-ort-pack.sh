#!/usr/bin/env bash
# Developer build: supply verified, matching upstream source headers and ARM64 shared
# Sherpa 2.0.4 AAR (not the static AAR). Never download/execute a mutable build helper.
set -euo pipefail
: "${ANDROID_NDK_HOME:?Android NDK required}"
: "${SHERPA_SHARED_AAR:?verified Sherpa 2.0.4 shared AAR required}"
: "${SHERPA_SHARED_SHA256:?trusted AAR SHA-256 required}"
: "${ORT_HEADERS:?matching ONNX Runtime C/C++ header directory required}"
: "${SPM_SOURCE:?verified SentencePiece source checkout required}"
: "${MPV_CPP_LIB:?existing pinned MPV libc++_shared.so required}"
root=$(cd "$(dirname "$0")/.." && pwd)
out=${1:-"$root/build/shared-ort"}
mkdir -p "$out"; out=$(cd "$out" && pwd)
echo "$SHERPA_SHARED_SHA256  $SHERPA_SHARED_AAR" | sha256sum -c
mkdir -p "$out/libs"
for lib in libonnxruntime.so libsherpa-onnx-jni.so; do
    unzip -p "$SHERPA_SHARED_AAR" "jni/arm64-v8a/$lib" > "$out/libs/$lib"
    test -s "$out/libs/$lib"
done
# Do not install or preload a second C++ STL; keep MPV's existing binary.
cpp_sha=$(sha256sum "$MPV_CPP_LIB" | cut -d' ' -f1)
case "$cpp_sha" in
  847810e36da84d5f3c4e5feb6bb7e5c83218cb6f38869093317c9211f5a66053|7466ed097631a564ed6bff0b47768caa76bf03270d2047b5a65c03f497b824df) ;;
  *) echo "Unsupported MPV C++ runtime" >&2; exit 1;;
esac
cmake -S "$root/tools/offline-mt" -B "$out/native" -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_shared -DCMAKE_BUILD_TYPE=Release \
  -DORT_LIB="$out/libs/libonnxruntime.so" -DORT_HEADERS="$ORT_HEADERS" -DSPM_SOURCE="$SPM_SOURCE"
cmake --build "$out/native" --target bilidub-mt --parallel 2
cp "$out/native/libbilidub-mt.so" "$out/libs/"
readelf="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
# Reject missing dynamic dependencies and a statically linked Sherpa.
for lib in "$out"/libs/*.so; do
  "$readelf" -h "$lib" > "$out/$(basename "$lib").elf-header"
  grep -q AArch64 "$out/$(basename "$lib").elf-header"
done
for lib in libsherpa-onnx-jni.so libbilidub-mt.so; do
  "$readelf" -d "$out/libs/$lib" > "$out/$lib.dynamic"
  grep -q 'Shared library: \[libonnxruntime.so\]' "$out/$lib.dynamic"
done
python3 - "$out" "$readelf" "$MPV_CPP_LIB" <<'PY'
import hashlib,json,pathlib,zipfile,sys,subprocess,re
out=pathlib.Path(sys.argv[1]); libs=out/'libs'
names=('libonnxruntime.so','libsherpa-onnx-jni.so','libbilidub-mt.so')
system={'libc++_shared.so','libandroid.so','liblog.so','libdl.so','libm.so','libc.so','libz.so','libatomic.so','libjnigraphics.so'}
for n in names:
    needed=set(re.findall(r'Shared library: \[([^]]+)\]',subprocess.check_output([sys.argv[2],'-d',str(libs/n)],text=True)))
    if needed-set(names)-system: raise SystemExit(f'Missing dependency {n}: {needed-set(names)-system}')
def symbols(path):
    entries=subprocess.check_output([sys.argv[2],'--dyn-syms','--wide',str(path)],text=True)
    exported=set(); undefined=set()
    for line in entries.splitlines():
        m=re.match(r'\s*\d+:\s+\S+\s+\d+\s+\S+\s+(GLOBAL|WEAK)\s+\S+\s+(\S+)\s+(\S+)',line)
        if m:
            name=m[3].split('@')[0]
            if m[2]=='UND':
                if m[1]=='GLOBAL': undefined.add(name)
            else: exported.add(name)
    return exported,undefined
cpp,_=symbols(sys.argv[3])
all_exports=set(cpp)
for name in names:all_exports.update(symbols(libs/name)[0])
for name in names:
    missing={s for s in symbols(libs/name)[1]-all_exports if s not in {'__cxa_atexit','__cxa_finalize','__cxa_thread_atexit_impl'} and s.startswith(('_ZNSt','_ZTINSt','_ZTVNSt','_ZNKSt','__cxa_','_Zdl','_Znwm','_Znam'))}
    if missing:raise SystemExit(f'Incompatible MPV C++ STL for {name}: {sorted(missing)}')
manifest={'abi':'sherpa-2.0.4-mt-v1','files':{n:hashlib.sha256((libs/n).read_bytes()).hexdigest() for n in names}}
(out/'shared-ort-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
with zipfile.ZipFile(out/'BiliDub-shared-ort-arm64.zip','w',zipfile.ZIP_DEFLATED) as z:
    for n in names:z.write(libs/n,n)
print('Runtime ZIP and signed-APK manifest generated separately. Do not publish before device compatibility tests.')
PY
