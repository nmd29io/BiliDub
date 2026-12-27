# BiliDub

Native Android player for Bilibili and supported public X/Twitter videos with Vietnamese subtitle translation and synchronized text-to-speech narration.

**Latest release:** [Download signed Base APK](https://github.com/nmd29io/BiliDub/releases/latest) · Android 8.0+ · ARM64

## Navigation

Tap the fixed bottom navigation to switch between Khám phá · Theo dõi (Bilibili) · Thư viện · Cá nhân. Horizontal swipes stay inside the current destination. Cá nhân shows recent Bilibili videos and shortcuts to history, likes and saved videos. Open Cá nhân → Giao diện for system, light, dark or AMOLED mode. Reopen the app to apply. Explore defaults to two columns when no layout is saved.

## Features

- Jetpack Media3 ExoPlayer video playback, Explore, search, related videos, series and watch history.
- Portrait/landscape fullscreen (hold the fullscreen button to choose), mini-player, picture-in-picture and background audio.
- Video information and read-only comments tabs, uploader video list, and account follow/unfollow.
- Long press titles, comments, captions or transcript words for copy and dictionary lookup. Install a dictionary supporting Android PROCESS_TEXT. Its app controls overlay behavior. Swipe the transcript to pause automatic following and tap Follow to resume. Drag up on portrait video info to collapse and down at the top to expand. Fling floating mini sideways to dock or pinch to resize. Drag down until the video reaches the bottom of the app and release to close.
- In the transcript, toggle original, translation and Pinyin independently. Pinyin uses offline system ICU on Android 10+ and stays off the video. Tap an ASR error in the transcript to retry. Open a channel to see available follower counts and toggle translated upload titles.
- Validated Bilibili soft subtitles (Chinese/Vietnamese, including available AI tracks), searchable transcript and word selection. Optional audio recognition when native subtitles are absent: Sherpa-ONNX offline or a manually selected OpenAI-compatible ASR API, processed in bounded windows ahead of playback.
- Translation: editable built-in Index Translate (35B/9B), Sáng Tác Việt or a separate custom OpenAI-compatible endpoint. API profiles can fetch model IDs via GET /models or accept a manual ID.
- Android system TTS or optional offline Sherpa-ONNX with Piper voices and imported/downloaded voice models.
- Adaptive dubbing, independent original/narration volume, optional ducking and text rules. General settings own persistent options; quick player controls keep mode, speed, quality and volume.
- Independent subtitle, translation, audio and browsing caches. Selected installed Piper/ASR/VAD models warm in the background, remain resident between videos and can be released from Settings → Data and storage → Models in RAM.

## Get started

1. Install the signed Base APK from [Releases](https://github.com/nmd29io/BiliDub/releases).
2. ExoPlayer is included. No external video runtime is required. Older MPV files are left untouched.
3. Open a video from Explore, paste a Bilibili/b23.tv link, or share a video to BiliDub. Regular videos, multipart videos and supported Bangumi episodes are accepted. Public X/Twitter video-post links use X guest or account-session GraphQL directly, then play a validated MP4. Tap the Explore title to switch to X. Sign in on the official X page for video-only For You/Following, keyword video/account search and @handle profile videos (subject to API availability). X session is encrypted locally, separate from Bilibili. No intermediary, posting, likes, comments or private-video support.
4. If needed, sign in via **Tài khoản và nền tảng** (Bilibili or X). Access and quality depend on the account and video; the app does not bypass restrictions.
5. Select **Dịch thuật → Bộ dịch**, then **Giọng đọc → Bộ máy TTS / Giọng đọc**. Use **Thử dịch** / **Thử TTS** to check them.
6. For offline Piper narration, install Sherpa-ONNX 2.0.4 and eSpeak pronunciation data from the runtime manager, then choose a compatible model in **Giọng đọc** (Piper) or the runtime/model manager. Android TTS remains an alternative.
7. For videos without soft subtitles, open **Nhận dạng âm thanh (ASR)** and select an installed compatible model/language and the separate Sherpa runtime, or explicitly configure a transcription API. See [ASR/X scope and limits](docs/ASR-X.md).

Optional browser handoff: install [BiliDub.user.js](BiliDub.user.js) in a userscript manager. **Mở bằng BiliDub** opens the native app using the video URL, not a local bridge server.

## Troubleshooting

- No accessible soft subtitles: the original video still plays. ASR is optional; configure it in **Nhận dạng âm thanh (ASR)**. If recognition falls behind or fails, expired cues are skipped rather than blocking playback. ASR timing is segment-level, not word alignment. OCR is not implemented.
- Bilibili Explore shows CC availability on visible cards, reuses fresh account/video/part status and preloads up to two prioritized raw tracks.
- Test subtitle APIs independently from a Bilibili video using **Cài đặt trình phát → Kiểm tra API phụ đề**; copy the safe latency/status/catalogue report, including actual CDN download and validated cue counts.
- Playback or subtitle failure: check **Settings → Chẩn đoán → Nhật ký**; include video/part, account state, quality and error category when reporting.
- To refresh stored subtitles, use **Dữ liệu và bộ nhớ → Bộ nhớ cache → Xóa cache phụ đề gốc**. Other caches have separate controls.
- Updates signed with the current release identity retain compatible runtime/model files and app data. Do not uninstall simply to resolve a signing mismatch; see [signing guidance](GITHUB-ACTIONS.md).

## Development

- [AGENTS.md](AGENTS.md) — development rules and task-specific reading guide.
- [Architecture](docs/ARCHITECTURE.md) — current modules, flows and invariants.
- [Build and signing](GITHUB-ACTIONS.md) — compact Base CI and release identity.
- [Changelog](CHANGELOG.md) · [Release reports](docs/releases/).

Base includes a small ARM64 eSpeak phonemizer. Sherpa inference and model weights stay separate. The current Gradle version is authoritative; the release workflow prepares pinned runtime inputs and runs Gradle assembleRelease with R8.

## Upstream and notices

- [Jetpack Media3](https://github.com/androidx/media) (Apache 2.0).
- Previous releases only: [MPV Android wrapper](https://github.com/abdallahmehiz/mpv-android), [mpv](https://github.com/mpv-player/mpv), [FFmpeg](https://ffmpeg.org/).
- [Piper native provenance and third-party notices](PIPER-NOTICES.md).
- [Sherpa-ONNX](https://github.com/k2-fsa/sherpa-onnx) (Apache 2.0; pinned upstream AAR and license in assets); downloaded models retain their own licenses.


### Nguồn web (0.12.62)

Trong Khám phá, chạm tên nền tảng → Web · RSS / HTML → Thêm. Nhập tên nguồn và URL HTTPS công khai; tùy chọn CSS selector cho mục video, tiêu đề, liên kết và ảnh. Để trống selector mục để tự đọc RSS/Atom/Media RSS hoặc metadata HTML. Danh sách và vị trí cuộn được lưu trong cache Android. Chạm video Bilibili/X để phát như cũ; với website khác, chọn tập hoặc luồng media công khai → Phát Media3. Nếu chưa tìm thấy, chọn Phát hiện media qua WebView, chạm phát trên trang và chọn luồng được nhận diện. Chỉ hỗ trợ HTTPS công khai, MP4/WebM và HLS/DASH VOD không mã hóa trong phạm vi xác minh; không hỗ trợ đăng nhập, DRM, blob hay mọi website.

### X · Tương tác (0.12.63)
Chạm tên hoặc ảnh tác giả trong player để xem hồ sơ, video, đang theo dõi và người theo dõi. Tài khoản X đã đăng nhập có nút Thích, Lưu, Theo dõi; trạng thái được xác nhận lại từ máy chủ. Khi chưa xác nhận được, chạm kiểm tra lại. Nút Tài khoản trong Khám phá mở danh sách tài khoản và quản lý phiên. API web X có thể đổi; không tự gửi lại thao tác hoặc chuyển cookie sang CDN.

### VAD offline (0.12.63)
Trong Cá nhân → Nhận dạng âm thanh / ASR, tải Silero VAD (629 KiB) và giữ bật tùy chọn VAD. Dùng runtime Sherpa hiện có, một luồng CPU; áp dụng từ video tiếp theo, cả ASR offline lẫn API nếu runtime đã cài. Bỏ cửa sổ không phát hiện tiếng nói, giữ mốc thời gian và khoảng nghỉ trong lời thoại. Khi thiếu model/runtime hoặc VAD lỗi, dùng ASR như cũ. Không lọc âm thanh Media3, không tách nhạc hoặc bảo đảm phân biệt hát/nói.

### Piper migration (0.12.71)
Keep installed voice files and pronunciation data. If only Piper 1.1 was installed, also install Sherpa in the shared runtime manager. Conversion runs once per compatible voice when idle or on first use. Allow free space equal to one model plus 8 MiB. A successful speech probe replaces the installed ONNX atomically. Import sources outside the app are untouched. If native verification was interrupted, use voice preview to retry. Standard VITS pairs with one ID per phoneme are supported. Choose an English model for English narration. A Vietnamese voice cannot reliably pronounce arbitrary English words. For short mixed passages, use text replacements for names.
The eSpeak NG phoneme helper is built from [1.52.0 source](https://github.com/espeak-ng/espeak-ng/tree/4870adfa25b1a32b4361592f1be8a40337c58d6c) with [build instructions](tools/phones/build.sh) and [JNI source](tools/phones/bridge.c). The APK includes the upstream GPLv3 license at assets/espeak-ng-COPYING.txt.
