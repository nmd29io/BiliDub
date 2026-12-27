#!/usr/bin/env bash
# Fetch exactly the dependencies used in the verified compact Base build.
set -euo pipefail
: "${DEPS:?Set DEPS to a dependency directory}"
mkdir -p "$DEPS"
central=https://repo.maven.apache.org/maven2
google=https://dl.google.com/dl/android/maven2
get(){
  local name="$1" url="$2" hash="$3"
  local dst="$DEPS/$name"
  if [[ -f "$dst" ]] && printf '%s  %s\n' "$hash" "$dst" | sha256sum -c --status; then return; fi
  local -a urls=("$url")
  if [[ "$url" == "$central/"* ]]; then
    local path="${url#"$central/"}"
    urls+=("https://repo1.maven.org/maven2/$path" "https://maven-central.storage-download.googleapis.com/maven2/$path" "https://maven.aliyun.com/repository/central/$path")
  elif [[ "$url" == "$google/"* ]]; then
    local path="${url#"$google/"}"
    urls+=("https://maven.google.com/$path" "https://maven.aliyun.com/repository/google/$path")
  fi
  local candidate
  for candidate in "${urls[@]}"; do
    echo "Fetching $name from $candidate"
    rm -f "$dst.part"
    if curl --fail --location --retry 1 --connect-timeout 10 --max-time 60 "$candidate" -o "$dst.part" &&
       printf '%s  %s\n' "$hash" "$dst.part" | sha256sum -c; then
      mv "$dst.part" "$dst"
      return 0
    fi
  done
  rm -f "$dst.part"
  echo "Failed to fetch verified dependency: $name" >&2
  return 1
}
get okhttp.jar "$central/com/squareup/okhttp3/okhttp/3.14.9/okhttp-3.14.9.jar" 2570fab55515cbf881d7a4ceef49fc515490bc027057e666776a2832465aeca0
get okio.jar "$central/com/squareup/okio/okio/1.17.2/okio-1.17.2.jar" f80ce42d2ffac47ad4c47e1d6f980d604d247ceb1a886705cf4581ab0c9fe2b8
get mpv.aar "$central/io/github/abdallahmehiz/mpv-android-lib-android/0.2.1/mpv-android-lib-android-0.2.1.aar" 2d52aae094ae873e09441f9936b381a119e38c48b7a645c63cb9a049a20dab9a
get sherpa.aar 'https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar' 0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087

get jsoup.jar "$central/org/jsoup/jsoup/1.21.2/jsoup-1.21.2.jar" f05496e255734759f0d4b5632da7b24f81313147c78c69e90ad045d096191344
get coroutines-android.jar "$central/org/jetbrains/kotlinx/kotlinx-coroutines-android/1.10.2/kotlinx-coroutines-android-1.10.2.jar" e713f1f874244115a07571065cffa0f24f5e78300e9720fea16de3af1d75fd41
