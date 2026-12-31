#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
pack=${1:?QuickJS build directory required}
: "${JAVA_HOME:?JDK required}" "${RUNNER_TEMP:?JVM test classes required}"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
deps="${VIETTINY_DEPS:-$pack/inputs}"; mkdir -p "$deps"; deps=$(cd "$deps" && pwd)
download(){
    local url=$1 file=$2 sha=$3
    if [[ -f "$file" ]] && printf '%s  %s\n' "$sha" "$file" | sha256sum -c --status; then return; fi
    curl --fail --location --retry 2 --connect-timeout 15 --max-time 120 "$url" -o "$file.part"
    printf '%s  %s\n' "$sha" "$file.part" | sha256sum -c
    mv "$file.part" "$file"
}
GH=https://raw.githubusercontent.com/quzanh1130/VietTiny-TTS/d52da446866f915357a6bcd8a1fb6a180da6a971/web
HF=https://huggingface.co/anhnq1130/VietTiny-TTS/resolve/ec4e2dd8c2af1948273f7c7b7a4974f5f7541d8d/sherpa-onnx
download "$GH/lexicon.txt.gz" "$deps/lexicon.txt.gz" 78784c017d306f233d32cf63510d6dcb3b894f35903ecb7b6eef8eefe99bb145
download "$GH/letters.onnx" "$deps/letters.onnx" cd0529547052dd051baf0457110ed0cf284ee1051b2961c11af564a80d1bc8aa
download "$HF/tokens.txt" "$deps/tokens.txt" de65c6226d5cd4df080cfdc091938b48ad9df13ad34fd58baa272b2456e1d05d
download https://github.com/microsoft/onnxruntime/releases/download/v1.28.2/onnxruntime-linux-x64-1.28.2.tgz "$deps/ort-host.tgz" d7209b8751b27b862b0c76332c2e20e203396edb5dab700ecf4bb485cf147415
tar -xzf "$deps/ort-host.tgz" -C "$tmp"
gcc -std=gnu11 -D_GNU_SOURCE -Os -fPIC -shared -I"$pack/quickjs" -I"$pack/ort" -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
    "$pack/quickjs/quickjs-amalgam.c" "$root/tools/viettiny/frontend.c" "$root/tools/viettiny/bridge.c" -lm -ldl -pthread -o "$tmp/libbilidub-viettiny-host.so"
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.runtime.VietTinyTextTest \
    "$tmp/libbilidub-viettiny-host.so" "$root/android-tts-bridge/app/src/main/assets/viettiny/g2p.js" "$deps/lexicon.txt.gz" "$deps/tokens.txt" \
    "$tmp/onnxruntime-linux-x64-1.28.2/lib/libonnxruntime.so" "$deps/letters.onnx"
