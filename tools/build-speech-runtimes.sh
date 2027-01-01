#!/usr/bin/env bash
# Independent optional ARM64 speech engines: no extra native libraries in the base APK.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
out=${1:?Output directory required}
: "${ANDROID_NDK_HOME:?Android NDK required}"
mkdir -p "$out"; out=$(cd "$out" && pwd)
work=${SPEECH_RUNTIME_DEPS:-$out/work}
mkdir -p "$work"; work=$(cd "$work" && pwd)
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$bin/aarch64-linux-android26-clang"
export CC_aarch64_linux_android="$CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"
export AR_aarch64_linux_android="$bin/llvm-ar"
export CARGO_PROFILE_RELEASE_DEBUG=0
target=aarch64-linux-android
# Rust stable supports upstream's 2024 edition; install target before building.
rustup target add --toolchain stable "$target"
checkout(){
  local repo=$1 sha=$2 dir=$3
  if [[ ! -d "$dir/.git" ]]; then mkdir -p "$dir"; git -C "$dir" init -q; fi
  git -C "$dir" fetch --depth 1 "https://github.com/$repo.git" "$sha"
  git -C "$dir" checkout --detach --force FETCH_HEAD
  test "$(git -C "$dir" rev-parse HEAD)" = "$sha"
}
checkout dkaraush/tinyasr 82df8aaa266baacd80f54f80459028dd24e55b31 "$work/tinyasr"
checkout DongLaoAI/donglao-tts fb4094bdf7621174ca3f630803187eb8ca365fdc "$work/donglao"
checkout pnnbao97/sea-g2p dae5ca83ea45f356c43bdb70a1bcd42e8729ff16 "$work/sea"
# Independent native bridges: only JNI entry points visible.
echo '{ global: Java_io_nmd29_wvttsbridge_subtitle_1asr_TinyAsrRuntime_native*; local: *; };' > "$work/tiny.map"
echo '{ global: Java_io_nmd29_wvttsbridge_runtime_DongLaoRuntime_native*; local: *; };' > "$work/dong.map"
(
  cd "$work/tinyasr"
  if [[ ! -f Cargo.lock ]]; then cargo +stable generate-lockfile --offline; fi
  cargo +stable build --locked --release --target "$target" --features c-api
)
mkdir -p "$out/tinyasr" "$out/donglao"
"$bin/aarch64-linux-android26-clang" -O2 -shared -fPIC -fvisibility=hidden -I"$work/tinyasr/include" \
  "$root/tools/speech-runtimes/tinyasr.c" "$work/tinyasr/target/$target/release/libtinyasr.a" \
  -Wl,--version-script,"$work/tiny.map",--gc-sections,-z,defs,-z,relro,-z,now,-z,max-page-size=16384 \
  -lm -ldl -llog -o "$out/tinyasr/libbilidub-tinyasr.so"
"$bin/llvm-strip" --strip-unneeded "$out/tinyasr/libbilidub-tinyasr.so"
vad="$work/silero_vad.onnx.gz"
vadsha=4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13
if ! printf '%s  %s\n' "$vadsha" "$vad" | sha256sum -c --status; then
  curl --fail --location --retry 2 --connect-timeout 15 --max-time 180 https://huggingface.co/TelegramMessenger/TinyASR/resolve/444b8ff30da9237f4b0e9532bf483d158dde40cb/models/silero_vad.onnx.gz -o "$vad.part"
  printf '%s  %s\n' "$vadsha" "$vad.part" | sha256sum -c
  mv "$vad.part" "$vad"
fi
gzip -dc "$vad" > "$out/tinyasr/silero_vad.onnx"
(
  cd "$work/sea"
  # Same source and official dictionary; expose the official no-normalization English stage.
  sed -i 's/crate-type = \["cdylib", "rlib"\]/crate-type = ["staticlib", "rlib"]/' Cargo.toml
  cat "$root/tools/speech-runtimes/sea-raw.rs" >> src/capi.rs
  cargo +stable build --locked --release --target "$target" --no-default-features --features capi
)
cat >> "$work/donglao/cpp/CMakeLists.txt" <<'CMAKE'

add_library(bilidub-donglao SHARED "${BILIDUB_BRIDGE}" src/dtts_c.cpp)
target_include_directories(bilidub-donglao PRIVATE "${SEA_INCLUDE}")
target_link_libraries(bilidub-donglao PRIVATE dtts "${SEA_STATIC}" log dl m)
set_target_properties(bilidub-donglao PROPERTIES CXX_VISIBILITY_PRESET hidden VISIBILITY_INLINES_HIDDEN ON)
target_link_options(bilidub-donglao PRIVATE "-Wl,--version-script,${BILIDUB_EXPORTS},-z,defs,-z,relro,-z,now,-z,max-page-size=16384")
CMAKE
cmake -S "$work/donglao/cpp" -B "$work/dong-build" \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release \
  -DGGML_NATIVE=OFF -DGGML_CPU_ARM_ARCH=armv8-a -DGGML_LLAMAFILE=OFF -DGGML_OPENMP=OFF \
  -DBILIDUB_BRIDGE="$root/tools/speech-runtimes/donglao.cpp" -DSEA_INCLUDE="$work/sea/include" \
  -DSEA_STATIC="$work/sea/target/$target/release/libsea_g2p_rs.a" -DBILIDUB_EXPORTS="$work/dong.map"
cmake --build "$work/dong-build" --target bilidub-donglao --parallel 2
cp "$work/dong-build/libbilidub-donglao.so" "$out/donglao/"
"$bin/llvm-strip" --strip-unneeded "$out/donglao/libbilidub-donglao.so"
dict="$work/sea/python/sea_g2p/sea_g2p.bin"
voices="$work/donglao/src/donglaotts/voices/voices.npz"
test "$(git hash-object "$dict")" = 411df0016be7f665514db544bc2b76fd3a97b785
test "$(git hash-object "$voices")" = c26e92b435cb03112c0020dc729ffd3560ed0765
cp "$dict" "$out/donglao/sea_g2p.bin"
python3 "$root/tools/speech-runtimes/extract-voice.py" "$voices" "$out/donglao/bich-tinh.f32"
cp "$work/tinyasr/LICENSE" "$out/TinyASR-LICENSE.txt"
cp "$work/donglao/LICENSE" "$out/DongLao-LICENSE.txt"
cp "$work/sea/LICENSE" "$out/SEA-G2P-LICENSE.txt"
cp "$work/donglao/cpp/third_party/ggml/LICENSE" "$out/GGML-LICENSE.txt"
python3 "$root/tools/verify-speech-runtimes.py" "$out" "$bin/llvm-readelf" --pack
