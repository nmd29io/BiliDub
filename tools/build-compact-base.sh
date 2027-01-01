#!/usr/bin/env bash
# Prepare pinned native/JVM inputs and run the optimized Gradle release.
# No credentials or model/runtime binaries are embedded.
set -euo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
: "${DEPS:?Directory with pinned runtime AARs and network jars}"
: "${ANDROID_JAR:?Path to SDK android-34/android.jar}"
: "${BUILD_TOOLS:?Path to SDK build-tools containing aapt2, zipalign, core-lambda-stubs.jar}"
if [[ "${COMPILE_ONLY:-0}" != 1 ]]; then : "${OUTPUT:?Absolute output path for unsigned APK}"; fi
BUILD="$(mktemp -d)"; trap 'rm -rf "$BUILD"' EXIT
APP="$ROOT/android-tts-bridge/app"
VERSION_CODE="$(awk '$1=="versionCode"{print $2; exit}' "$APP/build.gradle")"
VERSION_NAME="$(awk '$1=="versionName"{gsub(/\047/,"",$2);print $2;exit}' "$APP/build.gradle")"
[[ "$VERSION_CODE" =~ ^[0-9]+$ && "$VERSION_NAME" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]
if [[ "${COMPILE_ONLY:-0}" != 1 ]]; then bash "$ROOT/tools/phones/build.sh" "$BUILD"; fi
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
python3 "$ROOT/tools/prepare-sherpa.py" "$DEPS/sherpa.aar" "$BUILD/sherpa.jar"
# Use the Java 8 root classes of jsoup, not its JDK 11 multi-release HTTP backend.
python3 - "$DEPS/jsoup.jar" "$BUILD/jsoup-android.jar" <<'PYJS'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as src,zipfile.ZipFile(sys.argv[2],'w') as dst:
 for n in src.namelist():
  if n.startswith('org/jsoup/') and n.endswith('.class'): dst.writestr(n,src.read(n))
PYJS
runtime="$APP/build/runtime"
rm -rf "$runtime"
mkdir -p "$runtime/libs" "$runtime/assets" "$runtime/jni/arm64-v8a"
# Trusted manifest from separately verified shared-runtime build. No model/runtime binaries
# are packaged here. Only compile-only checks can run without a manifest.
if [[ "${COMPILE_ONLY:-0}" != 1 ]]; then : "${SHARED_ORT_MANIFEST:?Verified shared-runtime manifest required for APK build}"; fi
if [[ -n "${SHARED_ORT_MANIFEST:-}" ]]; then
  cp "$SHARED_ORT_MANIFEST" "$runtime/assets/shared-ort-manifest.json"
fi
if [[ "${COMPILE_ONLY:-0}" != 1 ]]; then
  : "${VIETTINY_RUNTIME_MANIFEST:?Verified optional VietTiny QuickJS manifest required for APK build}"
  cp "$VIETTINY_RUNTIME_MANIFEST" "$runtime/assets/viettiny-quickjs-sha256.txt"
  : "${SPEECH_RUNTIME_DIR:?Verified optional speech runtime manifests required}"
  for id in tinyasr donglao; do cp "$SPEECH_RUNTIME_DIR/$id-runtime-sha256.txt" "$runtime/assets/"; done
fi
cp "$BUILD"/{jsoup-android,mpv-slim,sherpa}.jar "$DEPS"/{okhttp,okio}.jar "$runtime/libs/"
python3 - "$runtime/libs/mpv-slim.jar" "$runtime/libs/sherpa.jar" <<'PYKOTLIN'
import sys,zipfile
for jar in sys.argv[1:]:
    with zipfile.ZipFile(jar) as z:
        classes=[z.read(n) for n in z.namelist() if n.endswith('.class')]
        for prefix in (b'kotlin/',b'kotlinx/coroutines/',b'kotlinx/atomicfu/'):
            print(jar.rsplit('/',1)[-1],prefix.decode(),sum(prefix in c for c in classes),'class references')
PYKOTLIN
if [[ "${COMPILE_ONLY:-0}" == 1 ]]; then
  gradle -p "$ROOT/android-tts-bridge" --build-cache :app:verifyReleaseDependencyGraph :app:compileReleaseJavaWithJavac :app:testDebugUnitTest --tests '*.PlatformMediaSessionTest' --tests '*.AppearanceControlsTest' --tests '*.HuggingFaceModelsTest'
  exit
fi
cp "$BUILD/libbilidub_g2p.so" "$runtime/jni/arm64-v8a/"
cp "$BUILD/espeak/COPYING" "$runtime/assets/espeak-ng-COPYING.txt"
unzip -p "$DEPS/mpv.aar" assets/cacert.pem > "$runtime/assets/cacert.pem"
gradle -p "$ROOT/android-tts-bridge" --build-cache :app:verifyReleaseDependencyGraph :app:testDebugUnitTest --tests '*.PlatformMediaSessionTest' --tests '*.AppearanceControlsTest' --tests '*.HuggingFaceModelsTest' :app:assembleRelease :app:releaseTestClasspath
# R8 can inline ServiceLoader lookups. Keep the original provider declarations
# for runtime discovery and verify the registered classes before signing.
cp "$APP/build/outputs/apk/release/app-release-unsigned.apk" "$BUILD/unsigned.apk"
python3 - "$BUILD/unsigned.apk" "$DEPS/coroutines-android.jar" <<'PYPROVIDERS'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1],'a') as apk,zipfile.ZipFile(sys.argv[2]) as jar:
    dex=b''.join(apk.read(n) for n in apk.namelist() if n.endswith('.dex'))
    for name in jar.namelist():
        if not name.startswith('META-INF/services/') or name.endswith('/'):continue
        data=jar.read(name)
        for line in data.decode().splitlines():
            provider=line.split('#')[0].strip()
            if provider:assert ('L'+provider.replace('.','/')+';').encode() in dex,provider
        if name not in apk.namelist():apk.writestr(name,data,compress_type=zipfile.ZIP_DEFLATED)
        else:assert data.strip() in apk.read(name),name
PYPROVIDERS
"$BUILD_TOOLS/zipalign" -f 4 "$BUILD/unsigned.apk" "$OUTPUT"
CP="$(cat "$APP/build/test-classpath.txt")"
if [[ -n "${BILI_TEST_JSON_JAR:-}" ]]; then
  TEST_CP="$BILI_TEST_JSON_JAR:$CP:$ANDROID_JAR"
  mkdir -p "$BUILD/testclasses"
  javac -cp "$TEST_CP" -d "$BUILD/testclasses" "$ROOT/tests/BiliPlaySessionTest.java" "$ROOT/tests/BiliAccountTest.java" "$ROOT/tests/BiliSourceTest.java" "$ROOT/tests/SeriesInfoTest.java" "$ROOT/tests/BiliCommunityTest.java" "$ROOT/tests/XSourceTest.java" "$ROOT/tests/XSessionTimelineTest.java" "$ROOT/tests/XActionsTest.java" "$ROOT/tests/TitleLanguageTest.java" "$ROOT/tests/BiliLibraryTest.java" "$ROOT/tests/AsrApiTest.java" "$ROOT/tests/WebSourceTest.java" "$ROOT/tests/WebStreamResolverTest.java" "$ROOT/tests/WebMediaResolverV2Test.java" "$ROOT/tests/VadWindowTest.java" "$ROOT/tests/PiperOnnxTest.java" "$ROOT/tests/VoiceCommitTest.java" "$ROOT/tests/PiperTokensTest.java" "$ROOT/tests/UseCaseFlowTest.java" "$ROOT/tests/HistoryViewModelTest.java" "$ROOT/tests/ResumePolicyTest.java"
  for test in BiliPlaySessionTest BiliAccountTest BiliSourceTest SeriesInfoTest BiliCommunityTest XSourceTest XSessionTimelineTest XActionsTest TitleLanguageTest BiliLibraryTest AsrApiTest WebSourceTest WebStreamResolverTest WebMediaResolverV2Test VadWindowTest PiperOnnxTest VoiceCommitTest PiperTokensTest UseCaseFlowTest HistoryViewModelTest ResumePolicyTest; do
    package=$(sed -n 's/^package \(.*\);/\1/p' "$ROOT/tests/$test.java")
    java -cp "$BUILD/testclasses:$TEST_CP" "$package.$test"
  done
fi
"$BUILD_TOOLS/zipalign" -c 4 "$OUTPUT"

