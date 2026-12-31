# BiliDub

Native ARM64 Android 8.0+ player for Bilibili, supported X videos and public web sources, with subtitle translation and synchronized narration.

[Signed APK releases](https://github.com/nmd29io/BiliDub/releases/latest) · [CI artifacts](https://github.com/nmd29io/BiliDub/actions)

## Features
- Native MPV playback (Android platform MediaSession for system media controls); mini-player, fullscreen, PiP, background audio, history, search, series and related videos.
- Bilibili/X accounts, feeds and supported public media; web RSS/HTML sources with optional WebView media detection. No access restriction bypass or DRM support.
- Validated soft subtitles, transcript search/selection, dictionary lookup, original/translated text and offline Pinyin (Android 10+).
- Optional Sherpa offline ASR/VAD or explicitly configured transcription API when subtitles are absent.
- Index Translate, Sáng Tác Việt and custom OpenAI-compatible translation; Android TTS, Sherpa/Piper or optional VietTiny-TTS offline voices.
- Adaptive narration, independent volumes, ducking, text rules, separate caches and model RAM management.

## Setup
1. Install the signed Base APK. MPV runtime is separate; reuse an existing verified MPV runtime or install it using Runtime Manager.
2. Open Explore, paste/share a supported link, or use [BiliDub.user.js](BiliDub.user.js) for Bilibili / [BiliDub.web.user.js](BiliDub.web.user.js) for an explicitly selected public HTTPS page (optional). Tap the Explore platform title to switch sources.
3. Sign in if needed through official platform login. Quality and access depend on account and video.
4. Configure translation and TTS; use their preview buttons. For offline Piper, install the shared ONNX Runtime and eSpeak data, then a compatible voice. For VietTiny (Vietnamese/English, 24 voices), open Runtime and models → TTS, download the optional ~7.8 MB pack (including letters.onnx), then import the matching inner BiliDub-viettiny-quickjs-arm64.zip from the build artifact under Runtime → QuickJS VietTiny. Select a voice; official VietTiny G2P runs offline in QuickJS, with the same shared ONNX Runtime and no eSpeak. For ASR, use SenseVoice with Silero VAD or an explicit API.
5. Existing Piper voices may migrate once to Sherpa-compatible format; allow one model plus 8 MiB free. External imports are untouched. Retry interrupted verification with voice preview.

## Troubleshooting
- Missing subtitles: optional ASR. Segment timing only; no OCR or guaranteed realtime.
- Use the subtitle API test and diagnostics log; report video/part, quality, account state and safe error category.
- Clear only the affected cache in Data and storage. Do not uninstall to fix signature mismatch; consult signing guidance.

## Development
[Agent rules](AGENTS.md) · [Architecture](docs/ARCHITECTURE.md) · [Build/signing](GITHUB-ACTIONS.md) · [ASR/X](docs/ASR-X.md) · [Changelog](CHANGELOG.md) · [Release reports](docs/releases/).

Gradle defines the version; CI builds and signs compact Base with R8. Sherpa inference and model weights remain separate.

## Upstream and licenses
[Sherpa-ONNX](https://github.com/k2-fsa/sherpa-onnx), [Piper notices](PIPER-NOTICES.md), [VietTiny-TTS](https://github.com/quzanh1130/VietTiny-TTS) (Apache 2.0, bundled NOTICE), [QuickJS-ng](https://github.com/quickjs-ng/quickjs) (MIT). Player: [MPV wrapper](https://github.com/abdallahmehiz/mpv-android), [mpv](https://github.com/mpv-player/mpv), [FFmpeg](https://ffmpeg.org/).
The bundled eSpeak NG helper uses [1.52.0 source](https://github.com/espeak-ng/espeak-ng/tree/4870adfa25b1a32b4361592f1be8a40337c58d6c), [build instructions](tools/phones/build.sh), [JNI source](tools/phones/bridge.c) and GPLv3 notice in assets/espeak-ng-COPYING.txt. Downloaded models retain their licenses.

