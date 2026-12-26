#!/usr/bin/env bash
# Offline build: supply the previously used Android SDK 34, build tools and jars.
# No credentials or model/runtime binaries are embedded.
set -euo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
: "${DEPS:?Directory with ECJ/R8/OkHttp/Okio/Kotlin/coroutines/atomicfu/MPV AAR}"
: "${ANDROID_JAR:?Path to SDK android-34/android.jar}"
: "${BUILD_TOOLS:?Path to SDK build-tools containing aapt2, zipalign, core-lambda-stubs.jar}"
: "${OUTPUT:?Absolute output path for unsigned APK}"
BUILD="$(mktemp -d)"; trap 'rm -rf "$BUILD"' EXIT
APP="$ROOT/android-tts-bridge/app"
VERSION_CODE="$(awk '$1=="versionCode"{print $2; exit}' "$APP/build.gradle")"
VERSION_NAME="$(awk '$1=="versionName"{gsub(/\047/,"",$2);print $2;exit}' "$APP/build.gradle")"
[[ "$VERSION_CODE" =~ ^[0-9]+$ && "$VERSION_NAME" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]
mkdir -p "$BUILD/classes" "$BUILD/dex"
bash "$ROOT/tools/phones/build.sh" "$BUILD"
unzip -p "$DEPS/mpv.aar" classes.jar > "$BUILD/mpv.jar"
python3 - "$BUILD" <<'PY'
import zipfile,sys
from pathlib import Path
b=Path(sys.argv[1])
# Same wrapper classes; omit the unrelated AndroidX UI helpers from the AAR.
with zipfile.ZipFile(b/'mpv.jar') as original,zipfile.ZipFile(b/'mpv-slim.jar','w') as out:
 for n in original.namelist():
  if n.endswith('.class') and n.startswith('is/xyz/mpv/') and not n.split('/')[-1].startswith(('BaseMPVView','KeyMapping')):
   out.writestr(n,original.read(n))
PY
sed 's/<manifest /<manifest package="io.nmd29.wvttsbridge" /' "$APP/src/main/AndroidManifest.xml" > "$BUILD/AndroidManifest.xml"
"$BUILD_TOOLS/aapt2" compile --dir "$APP/src/main/res" -o "$BUILD/res.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$BUILD/AndroidManifest.xml" --java "$BUILD" --min-sdk-version 26 --target-sdk-version 34 --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" --rename-manifest-package io.nmd29.bilidub -A "$APP/src/main/assets" -o "$BUILD/base.apk" "$BUILD/res.zip"
python3 "$ROOT/tools/prepare-sherpa.py" "$DEPS/sherpa.aar" "$BUILD/sherpa.jar"
# Use the Java 8 root classes of jsoup, not its JDK 11 multi-release HTTP backend.
python3 - "$DEPS/jsoup.jar" "$BUILD/jsoup-android.jar" <<'PYJS'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as src,zipfile.ZipFile(sys.argv[2],'w') as dst:
 for n in src.namelist():
  if n.startswith('org/jsoup/') and n.endswith('.class'): dst.writestr(n,src.read(n))
PYJS
JARS=("$BUILD/jsoup-android.jar" "$BUILD/sherpa.jar" "$BUILD/mpv-slim.jar" "$DEPS/okhttp.jar" "$DEPS/okio.jar" "$DEPS/kotlin23.jar" "$DEPS/coroutines.jar" "$DEPS/coroutines-android.jar" "$DEPS/atomicfu.jar")
CP="$(IFS=:; echo "${JARS[*]}")"
find "$APP/src/main/java" "$BUILD/io" -name '*.java' > "$BUILD/sources"
java -jar "$DEPS/ecj.jar" -1.8 -proc:none -nowarn -bootclasspath "$ANDROID_JAR:$BUILD_TOOLS/core-lambda-stubs.jar" -cp "$CP" -d "$BUILD/classes" @"$BUILD/sources"
if [[ -n "${BILI_TEST_JSON_JAR:-}" ]]; then
  TEST_CP="$BILI_TEST_JSON_JAR:$BUILD/classes:$CP:$ANDROID_JAR"
  mkdir -p "$BUILD/testclasses"
  javac -cp "$TEST_CP" -d "$BUILD/testclasses" "$ROOT/tests/BiliPlaySessionTest.java" "$ROOT/tests/BiliAccountTest.java" "$ROOT/tests/BiliSourceTest.java" "$ROOT/tests/SeriesInfoTest.java" "$ROOT/tests/BiliCommunityTest.java" "$ROOT/tests/XSourceTest.java" "$ROOT/tests/XSessionTimelineTest.java" "$ROOT/tests/XActionsTest.java" "$ROOT/tests/TitleLanguageTest.java" "$ROOT/tests/BiliLibraryTest.java" "$ROOT/tests/AsrApiTest.java" "$ROOT/tests/WebSourceTest.java" "$ROOT/tests/WebStreamResolverTest.java" "$ROOT/tests/VadWindowTest.java" "$ROOT/tests/PiperOnnxTest.java" "$ROOT/tests/VoiceCommitTest.java" "$ROOT/tests/ViSpeechTest.java" "$ROOT/tests/PiperTokensTest.java"
  for test in BiliPlaySessionTest BiliAccountTest BiliSourceTest SeriesInfoTest BiliCommunityTest XSourceTest XSessionTimelineTest XActionsTest TitleLanguageTest BiliLibraryTest AsrApiTest WebSourceTest WebStreamResolverTest VadWindowTest PiperOnnxTest VoiceCommitTest ViSpeechTest PiperTokensTest; do
    java -cp "$BUILD/testclasses:$TEST_CP" "io.nmd29.wvttsbridge.$test"
  done
fi
(cd "$BUILD/classes" && zip -qr "$BUILD/app.jar" .)
java -cp "$DEPS/r8-new.jar" com.android.tools.r8.R8 --release --min-api 26 --lib "$ANDROID_JAR" --pg-conf "$ROOT/tools/compact.pro" --output "$BUILD/dex" "$BUILD/app.jar" "${JARS[@]}"
python3 - "$BUILD" "$DEPS" <<'PY'
import zipfile, sys, shutil
from pathlib import Path
b,d=map(Path,sys.argv[1:])
shutil.copy(b/'base.apk',b/'unaligned.apk')
with zipfile.ZipFile(b/'unaligned.apk','a',compression=zipfile.ZIP_DEFLATED,compresslevel=9) as out:
 out.write(b/'dex/classes.dex','classes.dex')
 out.write(b/'libbilidub_g2p.so','lib/arm64-v8a/libbilidub_g2p.so')
 out.write(b/'espeak/COPYING','assets/espeak-ng-COPYING.txt')
 with zipfile.ZipFile(d/'mpv.aar') as aar: out.writestr('assets/cacert.pem',aar.read('assets/cacert.pem'))
 for prefix in ('kotlin','okhttp3','META-INF/services'):
  for f in (b/'dex'/prefix).rglob('*'):
   if f.is_file():out.write(f,f.relative_to(b/'dex').as_posix())
PY
"$BUILD_TOOLS/zipalign" -f 4 "$BUILD/unaligned.apk" "$OUTPUT"
"$BUILD_TOOLS/zipalign" -c 4 "$OUTPUT"
