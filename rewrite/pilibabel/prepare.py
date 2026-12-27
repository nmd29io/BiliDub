#!/usr/bin/env python3
"""Apply the BiliDub preview overlay to an exact, clean PiliBabel checkout.
Never writes to an installed app or to BiliDub's production Android project.
"""
from pathlib import Path
import argparse
import shutil
import subprocess

UPSTREAM = "89d2622b9f27dc756f4904ac3b82d79bd79344a4"
HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
CORE = ROOT / "android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge"
CORE_FILES = """
AdaptiveDubScheduler SpeechSync Playback PlaybackTiming CueContext TrackInfo
MusicCue SessionTrace SpeechTextRules TextRuleConfig SeekFeedback AudioOutput Settings
Softsub ApiModels StvDns NetworkCleanup BridgeLog
""".split()

def git(target, *args):
    return subprocess.check_output(["git", "-C", str(target), *args], text=True).strip()

def replace(path, old, new):
    text = path.read_text()
    if text.count(old) != 1:
        raise RuntimeError(f"Pin drift: {path}: expected 1 occurrence of {old[:70]!r}")
    path.write_text(text.replace(old, new, 1))

def prepare(target):
    if git(target, "rev-parse", "HEAD") != UPSTREAM or git(target, "status", "--porcelain"):
        raise RuntimeError("Use a clean checkout at the pinned upstream commit")
    java = target / "android/app/src/main/java/io/nmd29/wvttsbridge"
    java.mkdir(parents=True, exist_ok=True)
    for name in CORE_FILES:
        shutil.copy2(CORE / f"{name}.java", java)
    for name in ("FlutterDubTimeline.java", "FlutterDubChannel.java"):
        shutil.copy2(HERE / "overlay" / name, java)
    flutter = target / "lib/services/bilidub"
    flutter.mkdir(parents=True, exist_ok=True)
    shutil.copy2(HERE / "overlay/bilidub_link.dart", flutter)

    controller = target / "lib/pages/video/controller.dart"
    replace(controller, "import 'dart:async';",
            "import 'package:PiliPlus/services/bilidub/bilidub_link.dart';\nimport 'dart:async';")
    method = (HERE / "overlay/video_detail_method.dart").read_text()
    replace(controller, "  /// 路由传参", method + "  /// 路由传参")
    player = target / "lib/plugin/pl_player/controller.dart"
    replace(player, "import 'dart:async' show Completer, StreamSubscription, Timer, unawaited;",
            "import 'package:PiliPlus/services/bilidub/bilidub_link.dart';\nimport 'dart:async' show Completer, StreamSubscription, Timer, unawaited;")
    replace(player, "        await _videoPlayerController?.seek(position);",
            "        BiliDubLink.instance.beginSeek();\n        try {\n          await _videoPlayerController?.seek(position);\n        } finally {\n          BiliDubLink.instance.endSeek();\n        }")
    view = target / "lib/pages/video/introduction/ugc/view.dart"
    replace(view, "import 'package:PiliPlus/common/assets.dart';",
            "import 'dart:io' show Platform;\nimport 'package:PiliPlus/services/bilidub/bilidub_link.dart';\nimport 'package:PiliPlus/common/assets.dart';")
    replace(view, "          if (Pref.enableAiChat)\n",
            """          if (Platform.isAndroid)
            ValueListenableBuilder<bool>(
              valueListenable: BiliDubLink.instance.active,
              builder: (_, active, child) => ActionItem(
                icon: const Icon(Icons.record_voice_over_outlined),
                selectIcon: const Icon(Icons.record_voice_over),
                selectStatus: active,
                onTap: videoDetailCtr.toggleBiliDubNarration,
                semanticsLabel: 'Thuyết minh BiliDub (thử nghiệm)',
                text: 'TTS',
              ),
            ),
          if (Pref.enableAiChat)
""")
    activity = target / "android/app/src/main/kotlin/com/example/pilinara/MainActivity.kt"
    replace(activity, "    private lateinit var methodChannel: MethodChannel",
            "    private lateinit var methodChannel: MethodChannel\n    private var bilidubNarration: io.nmd29.wvttsbridge.FlutterDubChannel? = null")
    replace(activity, "        super.configureFlutterEngine(flutterEngine)",
            """        super.configureFlutterEngine(flutterEngine)
        bilidubNarration?.close()
        bilidubNarration = io.nmd29.wvttsbridge.FlutterDubChannel(
            applicationContext, flutterEngine.dartExecutor.binaryMessenger)
""")
    replace(activity, "    override fun onConfigurationChanged",
            """    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        bilidubNarration?.close()
        bilidubNarration = null
        super.cleanUpFlutterEngine(flutterEngine)
    }

    override fun onConfigurationChanged""")
    gradle = target / "android/app/build.gradle.kts"
    replace(gradle, 'applicationId = "com.example.pilibabel"',
            'applicationId = "io.nmd29.bilidub.flutterpreview"')
    replace(gradle, 'abiFilters += listOf("arm64-v8a", "armeabi-v7a")',
            'abiFilters += listOf("arm64-v8a")')
    replace(gradle, "minSdk = maxOf(flutter.minSdkVersion, 24)",
            "minSdk = maxOf(flutter.minSdkVersion, 26)")
    strings = target / "android/app/src/main/res/values/string.xml"
    replace(strings, '<string name="app_name">PiliBabel</string>',
            '<string name="app_name">BiliDub Preview</string>')
    # A single OkHttp API dependency for BiliDub's unchanged provider implementation.
    with gradle.open("a") as out:
        out.write('\ndependencies { implementation("com.squareup.okhttp3:okhttp:3.14.9") }\n')
    manifest = target / "android/app/src/main/AndroidManifest.xml"
    replace(manifest, 'package="com.example.pilinara">', '''package="com.example.pilinara">
    <queries><intent><action android:name="android.intent.action.TTS_SERVICE" /></intent></queries>''')
    print("Prepared pinned PiliBabel preview; production package and data are untouched.")

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("checkout", type=Path)
    prepare(parser.parse_args().checkout.resolve())
