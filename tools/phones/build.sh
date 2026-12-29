#!/usr/bin/env bash
set -euo pipefail
work="$1"
tools="$(cd "$(dirname "$0")" && pwd)"
src="$work/espeak"
rev=4870adfa25b1a32b4361592f1be8a40337c58d6c
cache="${PHONE_CACHE:-$work/compiled}"
mkdir -p "$cache"
if [[ -f "$cache/libbilidub_g2p.so" && -f "$cache/host.so" && -f "$cache/COPYING" ]]; then
    mkdir -p "$work/host-phones" "$src"
    cp "$cache/libbilidub_g2p.so" "$work/"
    cp "$cache/host.so" "$work/host-phones/libbilidub_g2p.so"
    cp "$cache/COPYING" "$src/"
    echo 'Reuse cached eSpeak JNI libraries'
else
git init -q "$src"
git -C "$src" fetch -q --depth 1 https://github.com/espeak-ng/espeak-ng.git "$rev"
git -C "$src" checkout --quiet --detach FETCH_HEAD
test "$(git -C "$src" rev-parse HEAD)" = "$rev"
# No playback, sonic, tests, data generation or external CMake downloads.
sed -i '/^include(cmake\/deps.cmake)/d; /^include(cmake\/data.cmake)/,$d' "$src/CMakeLists.txt"
cp "$tools/bridge.c" "$src/bridge.c"
cat >>"$src/CMakeLists.txt" <<'CMAKE'
add_library(bilidub_g2p SHARED bridge.c)
target_link_libraries(bilidub_g2p PRIVATE espeak-ng m)
if(ANDROID)
  target_link_options(bilidub_g2p PRIVATE -Wl,-z,max-page-size=16384 -Wl,--exclude-libs,ALL)
else()
  target_include_directories(bilidub_g2p PRIVATE "$ENV{JAVA_HOME}/include" "$ENV{JAVA_HOME}/include/linux")
endif()
CMAKE
ndk="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
if [[ ! -f "$ndk/build/cmake/android.toolchain.cmake" ]]; then
    ndk=$(find "$ANDROID_HOME/ndk" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
fi
args=(-DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DBUILD_SHARED_LIBS=OFF
      -DUSE_LIBSONIC=OFF -DUSE_LIBPCAUDIO=OFF -DUSE_MBROLA=OFF -DUSE_SPEECHPLAYER=OFF -DUSE_ASYNC=OFF)
cmake -S "$src" -B "$work/android-phones" "${args[@]}" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 \
  -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_STL=none
cmake --build "$work/android-phones" --target bilidub_g2p -j 3
cp "$work/android-phones/libbilidub_g2p.so" "$work/"
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded "$work/libbilidub_g2p.so"
readelf -Ws "$work/libbilidub_g2p.so" | grep Java_io_nmd29_wvttsbridge_PiperPhones_ipa
# Exercise JNI with the same Vietnamese and English data that the Android app installs.
cmake -S "$src" -B "$work/host-phones" "${args[@]}"
cmake --build "$work/host-phones" --target bilidub_g2p -j 3
cp "$work/libbilidub_g2p.so" "$src/COPYING" "$cache/"
cp "$work/host-phones/libbilidub_g2p.so" "$cache/host.so"
fi
java_src="$tools/../../android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge"
python3 "$tools/check-data.py" "$work" "$java_src/runtime/PiperNativeDownload.java"
javac -d "$work/host-phones" "$java_src/PiperPhones.java" "$java_src/narration/ViSpeech.java" "$java_src/narration/NghiLexicon.java" "$java_src/narration/NghiTransliterator.java" "$tools/../../tests/PiperPhonesTest.java"
java -Djava.library.path="$work/host-phones" -cp "$work/host-phones" io.nmd29.wvttsbridge.PiperPhonesTest "$work/assets/espeak-ng-data" "$tools/../../android-tts-bridge/app/src/main/assets/nghitts"
