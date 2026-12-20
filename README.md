# BiliDub 0.12.39 (ARM64)

**0.12.39:** Subtitle retrieval with alternate tracks, legacy catalogue fallback, safe diagnostics, and independent bounded raw subtitle cache. Obsolete video range cache removed; MPV buffer and dubbing scheduler unchanged. See [release report](docs/releases/v0.12.39.md).

**0.12.28:** Compact About with one recycled scroll list, transport-only video controls, a shared lower-video sheet for episodes and transcript, and improved Android MediaSession cover, author, seek and session activity. MPV/runtime remain unchanged.

**0.12.27:** Native browse UI, dedicated search, swipe navigation, video metadata and series episodes, draggable transcript and series panels, and video-only system PiP. Keeps the 0.12.26 playback configuration.

**0.12.26:** Uses the verified public Bilibili web API profile (HTTP/2-capable client, server-issued guest BUVID, WBI, full DASH format request and account permission caps), and the tested media User-Agent/Referer. Selects FFmpeg HTTP directly with bounded initial and subsequent Range requests; cache/demuxer defaults are untouched. The pinned ARM64 AAR already contains the relevant FFmpeg options (binary hash verified); no runtime replacement, relay, disk-range cache or automatic CDN fallback. Guest HTTP tests passed 7/7; actual Android playback and authenticated HD require device verification.

**0.12.25:** Leaves all MPV cache/demuxer buffer options unset, removes the custom video-buffer preference, preserves the HTTP 1 MiB request limits and network timeout. Quality menu uses actual DASH IDs from the current response, intersected with advertised formats when present and explicit permission flags; no hardcoded options in the resolved menu, no stale merged variants. Explicit retry requests remain available if there is no resolved API list. Refresh requests the highest account-permitted quality without changing playback. Live CDN behavior remains unverified.

**0.12.24:** Auto selects the highest granted primary quality within the verified account's limit; ordinary video guests request up to 480p, normal accounts 1080p, verified VIP up to API-supported maximum. Piper native model stays process-owned across videos; memory callbacks trim only when playback/handoff and recent synthesis are idle, and unload reasons are logged. Playback initialization prewarms only a selected cold model. MPV setup unchanged. Device playback and actual memory-pressure behavior still need review.

**0.12.23:** Request the selected Bilibili quality directly (Auto requests 720p, guest/non-VIP caps, VIP only when verified), scope in-memory stream descriptors by requested quality, request a fresh API stream on manual quality changes, and allow explicit quality reselection/reopen after playback failure. Preserves the 0.12.22 MPV configuration and does not add CDN retries. Live CDN playback remains a device test.

**0.12.22:** Restores the 0.8.1 MPV native buffer (cache enabled, 15 seconds, 32 MiB forward + 8 MiB backward by default) and 1 MiB HTTP request limits for curl/lavf. The user may still override the native RAM buffer size. Retains bounded startup/5-second network timeout, TLS and direct primary URLs. No media relay, disk range caching or CDN fallback. Runtime support and live CDN playback must be checked on device.

**0.12.21:** Restores the 0.8.1 source-selection policy (one primary URL per selected representation, AVC preferred, highest audio bitrate, automatic 720p capped by granted quality, mobile playback headers). No CDN probing, alternate-codec/bitrate retries or automatic playurl refresh on media failure. Manual quality selection may restore the previous selected quality after a failed switch. Keeps WBI account validation, TLS, native MPV cache settings, background subtitles, history, TTS and diagnostic summaries.
BiliDub is a standalone Bilibili video player with native MPV, subtitle translation and text-to-speech narration, derived from Voice Bridge 0.2.19.

## Use
1. Install the signed ARM64 APK (Android 8.0+).
2. Install BiliDub.user.js in Violentmonkey or an equivalent userscript manager.
3. On a Bilibili video page, choose **Mở bằng BiliDub**. It opens the app via an Android intent and carries only the video URL and optional part number.
4. Alternatively share a Bilibili video to BiliDub from the Android sharesheet, or paste a Bilibili/b23.tv link inside BiliDub.
5. Select the desired translation provider and TTS voice in the app.

The userscript does not request subtitles, media streams, bridge tokens, or localhost. The Android app resolves the URL and performs the existing MPV, translation and narration workflow. The legacy HTTP listener and token UI are removed. A browser must allow external intent links. Video playback still requires public video metadata, supported media ; narration additionally requires accessible vi/zh soft subtitles. Android TTS requires a compatible engine and Vietnamese language data; Microsoft TTS has been removed in 0.5.0.

## Build
Application ID: io.nmd29.bilidub; versionCode 25; minSdk 26; targetSdk 34. Source namespace stays io.nmd29.wvttsbridge.
Build with Android SDK 36 and compatible Gradle/AGP: `gradle :app:assembleRelease` from android-tts-bridge, then sign with your private key. ARM64 MPV native libraries come from io.github.abdallahmehiz:mpv-android-lib-android:0.2.1 (MIT wrapper; native components retain upstream licenses). The delivered APK uses Android 34 SDK stubs, ECJ, D8, AAPT2, stored/aligned ARM64 native libraries and the same signing certificate as 0.3.2. This is a separate app from Voice Bridge and does not replace it. The signing key is not included in this source archive.

## Checks
Run `node --test tests/native-handoff-test.mjs` for URL, part, and rejection checks. BiliSource Java tests cover share URL parsing and redirect restrictions. On-device intent launch, live playback and narration need manual validation.

Upstream MPV wrapper: https://github.com/abdallahmehiz/mpv-android
MPV: https://github.com/mpv-player/mpv ; FFmpeg: https://ffmpeg.org/

## 0.3.1
Accepts localized video paths (e.g. /en/video/BV1v3y6zAEnF) from b23.tv redirects, pasted links and userscript. The supplied short link was confirmed to redirect to that localized path.

## 0.3.2
- No manual waiting/Bridge controls. The service starts after resolving a video, or temporarily for Android TTS preview, and stops when no active media or operation remains.
- Tap video once to toggle controls; double tap left/right to seek +/-10 seconds, center to play/pause. Hold to temporarily play at 2x while playing, release to restore speed. The voice follows the MPV timeline.
- Rotate button toggles portrait/landscape manually; long-press the rotate button to go back to system rotation. Landscape hides Android system bars. Rotation does not recreate the player activity.
- APK uses the same app ID and signing certificate as 0.3.1. The existing 0.3.1 userscript remains compatible.

## 0.4.0
- Full-window video with overlay controls; auto-hide while playing; safe-area insets.
- Horizontal swipe previews a seek and commits on release; vertical swipe on left adjusts brightness, right adjusts device media volume; pinch to zoom.
- Dịch menu includes separate original audio and voice volume and caption size; no subtitle means original video only.
- Pause on leaving the foreground or losing audio focus; resume manually.
- Rendering tasks cancelled on seek/settings changes; per-session bounded audio LRU, automatic retry with backoff and failed-cue skipping. Asynchronous MediaPlayer preparation. Captions are cleared outside native cue boundaries.
- On a load error, tap the status message to resolve the original video URL again.
- JVM regression tests and handoff tests pass; actual Android rendering, network playback, audio focus, and translation/TTS providers require device testing. No OCR or ASR has been added.

## 0.4.1
- Accept Bangumi season /bangumi/play/ssID (first main episode) and exact episode /bangumi/play/epID, including short-link redirects.
- Resolve native PGC stream via public Bilibili metadata and playurl APIs; no bypass of DRM, preview, login or regional restrictions.
- Keep exact episode route for reopen; subtitle unavailable falls back to original playback.
- Bili Mobile Lite 2.0.5 floating button supports Bangumi without changing the site's Bangumi player. Menu userscript also updated.
- Tested actual ss118920 API responses: ep4368400, duration 737.082s, 281 Chinese cues. Device playback remains untested.

## 0.5.0
- Minimal native Android home, separate log dialog, light/dark resources.
- Android TTS only; migrate old Microsoft config to Android TTS. Discover installed TTS engines; list voices reported by the engine (Vietnamese/Chinese). A Sherpa model may be managed in its own app without appearing as a distinct voice. Existing translation providers retained.
- Full MPV player and in-app live mini-player share one Activity, SurfaceView and MPV instance. Press Back or minus to minimize; tap preview/title to expand. Mini-player can seek, pause/play and close. Leaving the app still pauses.
- Transcript accessible in full or mini layout: portrait under video, landscape beside video; native ListView, search original/translated text, follow highlighted cue, click timestamp to seek. Untranslated cues show original; not an ASR transcript.
- MPV original audio and TTS MediaPlayer gains persist independently in preferences. Right vertical swipe now adjusts video only; hardware volume adjusts Android media master. No system volume changes from the app sliders.
- Build: signed ARM64 APK uses same application id and signing certificate as 0.4.1. JVM/JS regression checks plus transcript test passed; actual UI/SurfaceView resizing, TTS engine switching, light/dark rendering and playback must be tested on device.

## 0.6.0 Review
- Opens in portrait inline 16:9, with transcript underneath; landscape immersive player, same MPV instance and in-app mini-player. Back from landscape returns portrait, Back from portrait minimizes.
- Speed and independent original/TTS volume dialogs, optional cue-based video ducking, caption size, existing gesture controls.
- Separate live translation and Android TTS preview tests. Translation elapsed time and TTS synthesis-to-file / MediaPlayer start elapsed time are measured, not estimated. First-time engine startup is not included before the test begins.
- Local watch history (200 items max), canonical video part/episode route, resume or restart, search/delete/clear and disable saving. Snapshots every 15 seconds and on exit.
- Review APK uses application ID io.nmd29.bilidub.review and a separate review certificate; install beside 0.5.0. Source default application ID remains io.nmd29.bilidub for stable release. Existing userscript explicitly targets the stable package; paste/share links to the review app.
- ARM64 only, Android 8+; same MPV binary/FFmpeg libraries. Signed APK verified and JVM/JS regressions pass. Device UI, playback, history persistence and actual API/TTS tests still require review.

## 0.6.1 Review
- STV requests use original .com endpoint first, then .vip on DNS/connection/HTTP/invalid response, retaining a working alternative for ten minutes per translator instance. Both endpoints verified with a sample POST; no TLS validation bypass or DNS override. Detailed host and error diagnostics recorded in log.
- Retry current subtitle/audio independently of changing translator. Retains earlier translated rows and existing successful audio cache, resets current cue and failure state, reports success/error; paused video stays paused.
- Separate translation and Android TTS tests accessible in player menu; test results are visible even when home panel is hidden. Translation log includes real connection error cause.
- Same review package and certificate as 0.6.0 Review, versionCode 27. Runtime tests on device remain necessary.
- Tests added: StvFallbackTest and RetryPausedTest. Existing JVM regression suite passed.

## 0.6.2 Review
- Optional Google DNS-over-HTTPS for STV only: Bộ dịch → DNS STV → Google DNS qua HTTPS. Default remains system DNS; setting persists across translator selection. Queries contain only STV hostname, never subtitles. Public IPv4 answers only, TTL-bounded cache, no certificate bypass, no system-wide DNS or VPN changes.
- Confirmed Google DNS resolves both STV domains to public IPs; simulated response tests verify rejection of loopback/private IPs, caching and opt-in setting persistence. The actual Pixel connection still needs testing.
- Review APK versionCode 28, same signing key and package as Review 0.6.1.

## 0.6.3 Review
- New **Không đọc TTS lời bài hát** toggle (default enabled) on home and player audio/translation dialog. Keep translations in subtitles and transcript; explicit music cues never synthesize narration or trigger video audio ducking. Recognizes note symbols, bracketed/standalone music/lyrics labels, and explicit music metadata if provided by the subtitle source. Unmarked song lyrics mixed with ordinary dialogue are not reliably detectable without audio analysis; this is a conservative text-based filter. Switching the preference preserves prior transcript and invalidates only music audio cache.
- Native canvas icon buttons for play/pause, translation, CC, volume, fullscreen/rotate, transcript, minimize and close. Retain accessible labels/tooltips; speed displays precise values (e.g. 1.25×). Remove duplicate overlay title in portrait. Existing controls and gestures retained.
- Preserves STV DoH preference and existing history on update, versionCode 29; same io.nmd29.bilidub.review package and certificate. New MusicCueTest plus all regression tests pass. Actual Android UI / lyrics in real video still require device validation.

## 0.7.0 Review
- Built-in Piper native ARM64 using the upstream piper1-gpl native engine and eSpeak-NG data; serial ONNX session, PCM16 WAV output through the existing subtitle audio path.
- Choose Bộ máy TTS → Piper Native, then select ONNX and original JSON independently. No name prefix, language metadata, Sherpa tokens or user JSON modification required for standard espeak/text Piper models. Piper Plus/split models and specialized phonemizers are not supported by the import UI. Multi-speaker configs can select speaker ID.
- User-imported models are copied to private app storage and listed independently of any online catalog. Select or remove inactive models from the list. Thử TTS exercises the selected engine. Android TTS remains available.
- No voice weights bundled. On first speech the compiled eSpeak data is staged in private storage; the native model is loaded lazily and reused within the service. Import checks config syntax/structure, not the ONNX inference graph; test the voice to confirm actual synthesis.
- 0.7.0 Review package io.nmd29.bilidub.review, versionCode 30, same review certificate as 0.6.3. JVM tests passed; native ARM64 synthesis and UI still require a device test.
- Build Gradle source: run `python3 android-tts-bridge/prepare-piper.py [path-to-upstream-apk]` first to stage the exact checked native libraries/assets (Python 3.9+). See PIPER-NOTICES.md for provenance and licensing. APK produced by ECJ/D8/AAPT2 and zipalign/apksigner in the review environment.

## 0.7.1 Review
- Piper native session belongs to the app process rather than playback service. Prewarm when opening the app and selecting/importing a model; release when switching to Android TTS, on major memory pressure or process exit. No permanent service solely to keep a model in RAM.
- Persistent private SQLite subtitle translation cache, scoped to track/timeline content, translation provider, model, endpoint, prompt, context and glossary; restores translated rows on reopen. TTS audio cache stores atomic WAV files scoped to actual Android voice/engine or Piper model/speaker and text. TTS-only changes retain translations; manual current-cue retry bypasses persistent and RAM caches. Defaults: 32 MB logical translation data, 128 MB WAV, separately adjustable/clearable. Cache data retained independently of history; SQLite overhead may exceed logical text quota.
- OpenAI-compatible custom endpoint (one editable configuration; optional bearer key encrypted using Android Keystore and bound to endpoint). Supports HTTPS, and HTTP on localhost/127.0.0.1 only. Custom batch 1–32 within 15-second prefetch window and 4000 source-character bound. Existing Index and STV choices retained, STV DoH unchanged.
- Index and custom translation context: video title, previous original and translated cues, following cues, subtitle duration, user glossary, style preset/custom prompt. Context can be disabled; STV cannot use prompt/context. User glossary is manually defined, not automatic character tracking. API calls send subtitles and selected context to the chosen endpoint.
- Player CC opens subtitle visibility and font size; volume opens only original/TTS volume and ducking; translation menu has provider, context/style, engine, voices, test, retry and music skip. Removed duplicate volume menu entry.
- VersionCode 31, review package/signing identity unchanged, imported models/settings/history preserved on update. Regression tests include cache hydration/reopen, TTS-only refresh, forced retry and mocked custom API authentication/context. Actual Android SQLite/Keystore, native TTS latency, player UI and third-party API behavior still require device review.

## 0.7.2 Review
- MPV remains the master timeline. Use a deadline-ordered cue pipeline with an EWMA render latency / local cue-density adaptive prefetch horizon (15–45 video seconds; existing RAM bounds retained). Expired unstarted cues are discarded; retry delay from expired cues is cleared. Rendering remains serial to avoid overloading TTS/translation; this is not a parallel EDF worker pool.
- Speech can use the gap until the next subtitle; the last already-started narration can continue while the video still plays. Preserve pitch with MediaPlayer PlaybackParams; adapt speed to fit the next cue, capped at 1.5x at 1x video playback (up to 2x on fast playback).
- Persistent "Đồng bộ giọng đọc" preference on home and in player translation menu: Auto (default, max 400 ms overlap), Cut, Queue (wait max 800 ms, then replace), Overlap (max 2 voices, up to 2 s beyond normal deadline, oldest evicted at third). All grace limits in wall time at current playback speed, clamped to video end. No unbounded delayed queue. Android platform mixer uses two independently controlled MediaPlayers, with per-voice gain divided by active voice count for headroom; not a custom PCM/AudioTrack mixer.
- Cue-specific deadlines, natural audio completion tracking, pause/resume of all voices, seek/end cleanup; video ducking no longer follows the entire nominal subtitle gap after audio completes. Captions retain original timestamps. No VAD, phoneme alignment or actual lip-sync. Audio preparation delays, extreme cue lengths or overload can still cause truncation or skipped narration.
- Review package and certificate unchanged, versionCode 32. JVM sync tests use a fake audio output (mode boundaries, overlap cap, pause/resume, seeking, final cue, completion and adaptive lookahead); actual device mixing, pitch and latency remain unverified.

## 0.7.3 Review
- Portrait video has only the overlay play/pause, minimize, CC and settings buttons; seekbar, time, quality and fullscreen are outside the video. Two shortcuts (Dịch, Bản chép lời) below title. Landscape controls auto-hide; mini-player has a bottom progress bar. Ordinary play/pause status text removed; loading and error status retained. Gestures: vertical brightness/video volume only in fullscreen landscape; portrait downward swipe minimizes and horizontal seek, double tap, hold speed remain available.
- Subtitle bottom offset preference (0–35% of video height, default 5%), two-line display with ellipsis, compact background. Landscape caption rises to clear visible control overlay. Existing size and on/off settings retained.
- Native source requests the higher quality catalog with fallback to prior public 720p query on API failure. Only returned, validated CDN stream representations are offered; prefer H.264 per quality, show available codec. No login/DRM or entitlement bypass. Auto initially chooses up to 720p, drops a tier after 5 seconds of sustained buffering with a 30-second cooldown, and does not upswitch automatically. Manual quality preference persists across videos, falls back if unavailable. Single MP4 and legacy handoffs may offer only original quality.
- Stream change refreshes URLs in a background executor, without fetching subtitles, then pauses MPV and TTS, reloads video/audio, validates timeline, seeks to prior position, restores speed and previous play/pause state. Same playback session and caches retained; rollback to previous stream on failure. Reload is not seamless DASH ABR; old CDN URLs may expire and rollback may fail. New MPV path/seek state and actual Android UI need device review.
- Review package and certificate unchanged, versionCode 33. 17 JVM suites passed, including quality selection, legacy handoff and fullscreen gesture gate. No device/emulator verification.

## 0.7.4 Review
- Native account page from home/player settings. QR web login uses official Bilibili passport endpoints, bounded polling (2s / 180s), handles waiting/scanned/expired states and both legacy cookie-query and official crossDomain ticket exchange responses. QR is generated locally (fixed QR Model 2 version 10-L, byte mode, 271-byte bound); no external QR service. Scan on another device and confirm in Bilibili. No password capture or refresh-token persistence; canceled page ends the polling.
- Manual Cookie header input (SESSDATA required; bounded allowlist for remaining cookie names). Credentials are validated against Bilibili nav before storing, encrypted with an independent Android Keystore AES-GCM key, and never logged or exposed in UI. Account page secure window, password-masked input, logout clears local session/key only. Explicit check reports logged-in name/VIP or invalid session. No automatic refresh if Bilibili expires session; re-login.
- Native video metadata/list/playurl requests attach cookie only to the exact HTTPS api.bilibili.com host, never to subtitle CDN, short URLs, MPV, translation or TTS. Authenticated video playurl attempts standard WBI signed endpoint using nav keys with the prior endpoint fallback. Bangumi uses existing PGC API with cookie; actual entitlements/quality depend on account and video, no bypass. Refresh quality catalog from quality dialog after signing in without replacing active track.
- Close miniplayer via ×, horizontal-dismiss gesture or Back returns to MainActivity explicitly (including notification-launched player). Closes only the matching video session; preserves history and existing preferences.
- Review package and certificate unchanged, versionCode 34. 18 JVM suites passed, including QR matrix matched against independent encoder and cookie scope/legacy+ticket parsing/account/WBI fixtures. Real QR scan, Keystore persistence, HD availability, Activity return navigation and MPV playback not tested on device. No bundled voice models or added binary dependencies.

## 0.7.5 Review
- Keep the same Piper native engine. The model manager now includes Vietnamese PiperHub and NghiTTS catalogues (offline metadata snapshots from 2026-12-19, refreshable from PiperHub's public JSON and the NghiTTS API), search, download confirmation/progress/cancel, select, speaker selection, rename, listen-test, disk usage and delete. Original file import still works. No bundled model, new native engine, or token.txt conversion. Models require standard Piper config and valid ONNX; Piper+ and unusable catalog entries are filtered. Download staging uses private temp folders and size limits, validates configuration, rejects HTML/truncated files, and commits atomically. Native model compatibility must still be confirmed by voice test.
- Duplicate handling: identical source URL pair coalesces, installed models remember source aliases, and SHA-256 of ONNX plus canonical JSON config identifies exact duplicates across imports and downloads. Hugging Face X-Linked-ETag SHA-256 enables pre-download match and payload verification if available; other providers (including NghiTTS) may need one complete download before exact duplicate detection. Distinct model/config variants are retained rather than guessed from a name. Cancellation removes partial staging; resumable download/background service is not implemented.
- QR page permits screenshots so the code can be scanned from the gallery or another device. Manual cookie dialog retains FLAG_SECURE and masked field. Session account token handling remains unchanged.
- Closing video marks closing before session teardown and cancels sampler, returns to home using explicit return action, clears deferred reopen, and removes sampler's direct finish path. Ordinary in-app launch uses the current task, not NEW_TASK; only close the matching session and preserve history. Actual lifecycle/MPV native teardown on device remains to be reviewed.
- Review versionCode 35, package and signing identity unchanged. Verified both live catalog sources, downloaded NghiTTS Ban Mai model and its original config in build environment (not bundled). JVM tests include catalog snapshot parsing, safe path encoding, dedup/canonical config, SHA-256 and cancellation; no Android device/emulator test.

## 0.7.6 Review
- Keep both PiperHub and NghiTTS sources (including readable NghiTTS names). Fixed a dialog ownership race: the catalogue uses its own JobSlot; closing it no longer cancels a newly started model download. Separate download slot, explicit completion identity checks, diagnostic log entries, stage-specific JSON/ONNX errors, and retry dialog on failure. Existing downloaded/imported models and SHA/config dedup retained.
- Added independent Home > Model ASR manager, explicitly download/install/delete only; no ASR inference, no subtitle generation, no recognition runtime or bundled model yet. Four curated ONNX packs with exact Hugging Face revisions, per-file byte lengths and SHA-256 (LFS OID or fetched tokens file), from the public sherpa-onnx repositories: SenseVoice INT8 (ZH/JA/KO/EN/YUE, nonstreaming), streaming Zipformer Chinese INT8, streaming bilingual Chinese-English INT8 encoder/joiner + FP32 decoder, streaming Korean INT8 encoder/joiner + FP32 decoder. All four models are independent optional downloads, not additional APK size. Private staging, space check, aggregate progress, cancellation, hash validation, atomic directory commit, marker, delete, retry, and no model auto-loading. On process termination an interrupted staging directory can remain; resumable/background downloads not implemented.
- No change to MPV, Piper runtime, ORT, account, translation, TTS sync or cache. Review versionCode 36, same signing identity. Tests cover catalogue parsing and dialog job ownership, actual HTTP redirect/binary/progress/cancel handling and ASR metadata, path validation, hashes, marker/cancel/delete. Device review is still needed.

## 0.7.7 Review
- Cache statistics display actual cue count and B/KiB/MiB with appropriate precision. The old one-decimal MiB display could show 0.0 MB for up to about 52 KB of cached text, which does not prove a missing cache. Keep audio cache WAV and unchanged quotas.
- Translation cache SQLite schema migrates in place from version 1 to 2 (new cue_items table; no blanket deletion). New scope uses translator profile plus BVID/CID/language (route fallback for unverified tracks), with cue key from normalized original text and start position rounded to 0.2s. Independent of mutable title, track label, and insertion/removal of unrelated cues; changed text or significant timestamp shifts miss safely. Exact legacy full-track keys restore existing translations and move matched rows to the new table; unmatched legacy scopes remain until LRU eviction or clear. Context/style/model/provider profile isolation and explicit retry bypass retained.
- Log successful saved cue counts, restored cue counts, and cache write/read failure types. Save complete returned translation batches independently of a later canceled playback. Combined old/new tables share a single quota and LRU; count includes old and new rows. Cache settings still clear translation and audio separately. Native Android SQLite upgrade/device test still required; JVM cue-identity/format tests and file-backed Python SQLite schema/migration query tests pass.
- No ASR runtime, recommendation screen, audio codec, or player changes in this build. Review versionCode 37; same package and certificate.

## 0.7.8 Review
- Native discovery dialog: Bilibili account recommendations, popular videos, video search, and related videos available in player settings; selecting a result reuses the existing video resolver.
- Uses existing account credentials only on the Bilibili API origin and WBI signing for web recommendations/search. Cookie-free bounded thumbnails, cancellable requests, duplicate filtering and manual pagination; no ASR inference or WebView added.
- Includes 0.7.7 persistent per-cue translation cache migration and byte/KiB display.

## 0.7.9 Review
- Adds native Following (video-only dynamic feed) using the saved Bilibili session; cursor pagination, duplicate filtering and sign-in feedback. No account mutations. Community-documented web API may change.
- Restores all non-signature runtime resources from 0.7.7, including OkHttp's public suffix data, Kotlin builtins and coroutine service-loader definitions; uses the previous slim MPV jar and D8 debug-mode packaging. Missing resources in 0.7.8 could cause failures opening playback. Native lib/assets unchanged.
- Records only Java exception class names and stack locations locally, imported into the log after restart (does not record exception messages or native crashes). Feed opens selected video after dialog dismissal.
- Actual Android playback and authenticated feed still require device testing; no ASR inference added.

## 0.8.0 Review
- Optional "Dịch tiêu đề" toggle in all discovery tabs. Translates Chinese (Han-containing) titles with the currently selected provider in small cancellable background batches; keeps original titles for reference and displays a failure without blocking video playback. Other titles left unchanged. No cookies or watch history sent to the translator.
- Separate bounded process-memory title cache keyed by source and translation profile. Toggle preference persists; title cache not persisted to disk. Includes 0.7.9 Following and runtime resource repair.

## 0.8.1 Review
- Fix confirmed Android NetworkOnMainThreadException during Conscrypt TLS socket shutdown after dismissing Discovery. All OkHttp cancellation/pool eviction/client teardown now goes through a background cleanup executor. Closed flags and generation invalidation remain synchronous; old translation calls do not cancel new generations. Also hardens QR cancellation, main video link cancellation, STV DNS and model download cancellation.
- Improves local Java crash stack trace depth (14 frames per cause); still excludes exception messages and credentials.
- Device regression test still required; runtime assets and signing identity unchanged.

## 0.8.2 Review
- Preserve up to four validated primary/backup Bilibili CDN URLs for each native video/audio rendition (including single-file MP4). No invented hosts or entitlement bypass.
- On startup perform bounded, cookie-free range probes with matching MPV UA/referrer; prefer reachable original or returned backup. If MPV still waits for video/audio, try up to two recoveries, using another CDN, a one-time refreshed signed URL, or lower quality in Auto. Cancel recovery when closing player.
- Attach DASH audio after valid duration instead of waiting for time-pos while video-only playback is paused. MPV/category diagnostics and HTTP status/host are logged without signed query strings.
- This is a mitigation for the observed startup timeout, not confirmation of the device-specific CDN failure. Real MPV playback and Bilibili CDN behavior remain device tests.

## 0.8.3 Review
- Fix the 0.8.2 fallback bug: failed CDN probes never pass the denied URL to MPV. Explicit HTTP 401/403/404/410 are excluded for the session. Probe logs distinguish video quality from audio, and both must succeed for DASH. Matching canonical video referer for player and probe.
- Refresh the server-issued URL once, then choose an actually reachable lower rendition even when a higher quality was selected. The user's saved quality preference is not changed. Last resort requests a normal authorized single-file SD MP4 from playurl; reject DRM, previews, incompatible duration and segmented MP4. No signed URL mutation, cookies to CDN or bypass of restrictions.
- MPV 403/401/404/410 initiates recovery immediately instead of waiting for the startup timeout. If no accessible stream exists, show a clear error.
- Tests reproduce the reported two denied video URLs and a successful audio probe, including the opposite case. Real device CDN availability and MPV remain unverified.

## 0.8.4 Review
- Check saved session with /x/web-interface/nav before resolving media. A verified login uses the same authorized cookie on signed WBI playurl (or the PGC API); no silent legacy fallback for signed-in ordinary videos. Expired/missing sessions request ordinary SD for guest videos, and do not send expired cookies to playurl.
- Use canonical video/episode referer when requesting media. Log only session state, API name and granted quality codes; never cookies or signed URLs. Preserve the 0.8.3 CDN probe and fallback.
- Tests use local fixtures, not a live account. ARM64 review APK requires real-device verification.

## 0.8.5 Review (compact)
- Compressed native ARM64 libraries with Android extraction enabled. The MPV, FFmpeg, ONNX Runtime and Piper native binaries are byte-identical to 0.8.4; installation may consume more device storage because Android extracts the libraries.
- Bundle all original eSpeak data except three unusually large dictionaries (Russian, Faroese, Pashto). Existing installations retain previously extracted dictionaries. For a fresh install, import BiliDub-espeak-extra-0295dce.zip in Piper Native to restore those three. The pack is verified by filename, size and SHA-256 against original bytes, and cannot contain scripts or extra files. Vietnamese, Chinese and English data unchanged. Other models using the omitted dictionaries should install the supplemental pack before synthesizing.
- Native player panel now has two tabs, transcript and related videos. The latter uses the same authenticated Bilibili related endpoint as Explore; lazy load, click to resolve via the normal playback path, title translation follows the Explore setting. No autoplay and no added native libraries.
- Review versionCode 45, same signature. Fixture tests and packaging checks, not an Android device run.

## 0.8.6 Review
- Initial ordinary WBI stream request uses qn80 rather than qn127; exact quality selection requests the selected qn, with the same verified user session. The server decides entitlement. Preserve alternative codec renditions and authorized backup URLs at the same quality, and identify the codec actually selected.
- Before changing quality, probe video and audio while current playback continues; if the requested representation is inaccessible, keep current playback instead of loading a rejected URL. Retry one alternative on an MPV switch error, then restore prior stream. Attach DASH audio before waiting for position to become available. Refreshing the menu merges quality entries.
- Compact inline title and icon actions on a single row; selected transcript/related tab highlighted teal without disabling it, no duplicate transcript button text. Related settings action selects existing inline tab. No new native libraries or bundled models.
- Keep the 0.8.5 compact packing and optional dictionaries. Review versionCode 46. Fixture tests and package verification only; live account/device testing required.

## 0.8.7
- Direct MPV opening of authorized DASH URLs; no HTTP CDN preflight. No auto downshift merely because the player buffers. Retry candidates only after an MPV command/error event or reported audio-open failure; a long wait without an MPV error ends with an explicit status instead of another source request.
- Preserve alternate audio representations in descending bitrate order, then CDN backups; exclude only the failed video or audio URL. Log the chosen audio bitrate. Try other representations, lower quality, refreshed playurl and ordinary MP4 only following failure.
- Related videos and transcript use equally sized peer tabs, related videos first and selected by default.
- ARM64, compressed native libraries; omit the same three optional Piper dictionaries as 0.8.5 (restore via the supplemental lexicon pack). No model weights bundled. 

## 0.8.8
- Separate pure StreamRecovery and PlaybackController for recovery budget and playback-intent snapshots. Retry only following a reported MPV error; at most six retry attempts and a 45-second episode budget checked between operations. A synchronous native network command already running may complete after the budget.
- While the current DASH video remains loaded, failed audio can be removed by exact external filename and alternate audio attached independently. A terminal MPV file error still requires reopening video. Runtime recovery saves intended play/pause, position and speed; waits for restored seek before allowing narration.
- Restore tab-panel visibility after leaving mini-player. Keep two peer tabs.
- Two ARM64 flavors with the same package ID: Lite (Android TTS; no Piper native/ONNX/eSpeak runtime) and Full (Piper support). Full can replace Lite when signed with the same key. No automatic engine fallback; Lite clearly reports a persisted Piper selection as unavailable. Existing Piper model data is not deleted. This is a build-flavor split, not a separately installable runtime addon.
- Gradle: gradle :app:assembleLiteRelease and python3 prepare-piper.py && gradle :app:assembleFullRelease in android-tts-bridge.
- The verified upstream Piper Android APK (1.1, 0295dce) declares a standard android.intent.action.TTS_SERVICE. Install/configure it separately if desired, then select its Android TTS engine in Lite; no dynamic native code loader is required. The external engine path is not yet device-tested.

## 0.8.9
- Open a watch/loading screen immediately from share, history, recommendations or pasted links. Start playback service while resolving media.
- Critical path: short link if needed → video/episode identity → authorized playurl → MPV. No subtitle request, translation, TTS warmup wait, or CDN preflight before handing off the media. Bilibili authorization/WBI handling remains intact.
- Load subtitle list/track separately in a cancellable per-session worker. Attach validated cues to the same playing MPV session at its current clock; no restart, no replay from zero. Subtitle failure/no track is displayed separately and does not prevent original playback.
- Timing logs for API-ready and MPV-ready. Reuse 0.8.8 signing identity and Lite/Full flavors.
- Explore cache: per-login-session/mode/query private snapshots of all loaded pages, following cursor, tab/search selection, and scroll position. Memory-first plus disk restore; cache remains available for up to 7 days and shows an update hint after 15 minutes. Refresh replaces the list only on success; errors retain existing rows. Related shares cached rows and covers. Account change clears list cache. Cover and translated-title disk caches are bounded independently (24 MiB/1 MiB), list cache up to 4 MiB. Dedicated clear action in Cache Options; no playback URLs or credentials are written in these snapshots.
- Native navigation: Explore opens directly as the default page, with History and Settings at the same level. Paste-link entry is in the toolbar. Settings are grouped by account, translation, voice, ASR/sync, volume, and diagnostics. The mini-player uses the same navigation while keeping MPV playback visible. Feed workers close when leaving Explore and restore cached scroll and pagination on return. Related videos and transcript remain equal tabs on the watch screen.
- Native Android picture-in-picture (Android 8+) and background listening: default auto-PiP from user leave while playing, explicit PiP from player settings or long press on minimize, explicit audio-only background action, opt-out switches in Settings. During PiP only video is visible. In the background MPV retains its timeline and detaches the surface when Android destroys it; narration still follows native clock. Media playback foreground service, platform MediaSession controls, and bounded buffering wake lock provide notification/lock-screen controls. Explicit PiP dismissal while interactive, task removal, media replacement, and notification Stop terminate the session. Audio focus loss pauses playback. No dependency added.
- Background MPV is still owned by the live player activity; it is intentionally not resurrected if Android destroys the activity or process. PiP/lifecycle transitions require physical-device testing.

## 0.9.0 — independently versioned MPV runtime
- Single ARM64 base APK. Native MPV/FFmpeg libraries are excluded; the 0.8.9 Lite native bytes are packaged in BiliDub-MPV-0.2.1-arm64-runtime.zip. Upon first video open, import that ZIP from the local Android file picker. The runtime remains in private files across normal base APK updates; no remote executable download or split APK version coupling. Automatic hosted download is not configured.
- Exact library names, byte lengths and SHA-256 pinned in base source; reject unexpected entries and malformed payloads, stage atomically, lock libraries read-only, verify each file again before loading. Load pinned ELF dependencies in dependency order; the pinned MPV wrapper's private loader flag avoids the ordinary bundled library lookup. This path needs physical Android device testing; no claim of native playback runtime verification.
- Retire Full release flavor; optional separate Piper Android TTS installation via official release page, configured in Piper app. Existing imported model data is not deleted. App no longer embeds native Piper.

## 0.9.1 — Runtime manager
- Settings > Runtime manager: MPV install status/version/disk size, download, import ZIP, SHA-256 check, cancellation and delete; separate Piper app launch/install and ASR model manager entry. Delete requires closing video. App updates do not invalidate the existing compatible runtime.
- Default online source is the pinned io.github.abdallahmehiz:mpv-android-lib-android:0.2.1 Maven Central AAR. Request a single exact HTTP byte range (3068016–22267095) for ARM64 records only, ~18.31 MiB. Require 206 and exact Content-Range; never download the entire multi-ABI AAR as fallback. Authenticate the range using SHA-256, then validate each native library. The upstream unstripped libc++ is an independently pinned accepted variant; ZIP import still accepts the original compact runtime. If server ignores Range, import the 16.48 MiB ZIP.
- Local tests replay the actual pinned AAR range, verify extraction, cancellation, tamper rejection, retention and deletion; actual live Maven range response/device native loading and playback need Android testing.

## 0.9.2 — Piper model catalog restored for separate TTS engine
- Settings > Model Piper opens the existing PiperHub/NghiTTS download, cancellation, original JSON validation and dedup manager in external-engine mode. Previously downloaded/imported BiliDub models stay in their original private store.
- The read-only Android Storage Access Framework root "BiliDub · Model Piper" exposes only each model's ONNX and matching JSON file, protected by MANAGE_DOCUMENTS and narrow system picker URI grants. The official Piper app requires user-driven Settings > Import Model from Files; its import activity is not exported. Choose the model and JSON from the BiliDub root, then select a voice within Piper and select Piper in BiliDub's Android TTS options. No native Piper/ONNX dependency added back, and no change to MPV runtime identifier.
- The external Piper app owns its imported copy; deleting a downloaded model from BiliDub does not delete Piper's copy, and imported models may duplicate disk space. Android file-picker integration still needs device testing.

## 0.9.3 — Native Piper as optional independent runtime
- Settings > Runtime manager > Piper Runtime installs native Piper once into private storage with version ID independent of APK. Either download verified ARM64 and compact eSpeak byte ranges from pinned official Piper 1.1 (0295dce) release (~41.53 MiB), or import compressed 382-file runtime ZIP. No entire multi-architecture APK download fallback. Original SHA-256 checks for every file, atomic staging, cancellation, delete runtime without deleting downloaded models.
- Exact original JNI and ONNX libraries are loaded from private path in dependency order. Native session, model catalog, preview, speaker, translation and WAV cache are reused without the separate Piper app. External Android TTS engine and SAF model export remain available.
- Native runtime loading, real upstream HTTP Range responses, and synthesis on Android still need physical-device verification. Local fixture tests replay actual upstream ranges and verify every entry.

## 0.9.4 — Base-only: unified opening and runtime management

No native runtime or model format change. Install Base over 0.9.3; MPV/Piper
runtime directories, pinned payload manifests, package identity and preferences
remain unchanged. Full and standalone runtime archives are not rebuilt.

### Module responsibilities

| Module | Responsibility / pattern |
| --- | --- |
| MediaOpenCoordinator | Application flow coordinator: resolve media, acquire and release service lease, cancel stale request, transfer only the accepted session. |
| NativeVideoActivity | Player UI and lifecycle owner from first link tap to MPV ready; reuses a single watch surface container and loading indicator. MPV remains the playback clock. |
| RelatedPanel | Independent cached related-video data and rendering; no dependency on player readiness. |
| RuntimeModule | Strategy adapter for MPV/Piper storage, verification, online download, ZIP import and removal; pinned low-level implementations unchanged. |
| RuntimeManagerActivity | Common runtime controller/view: one job, progress, cancellation, confirmation, verification and repair. Models remain independently managed. |

Invariants:
- Raw link opens the player directly unless MPV is missing. The old opening
  activity and separate runtime activities are removed.
- Metadata/playurl resolve once before MPV. No CDN preflight. Related videos
  and deferred subtitles do not gate MPV startup.
- Play control is hidden before readiness; the same loading indicator is used
  across API resolution, initial MPV load and stream/quality recovery.
- Runtime mutations require a closed video. Verification never downloads
  automatically; repair is explicit. Runtime removal retains models and caches.
- Session ownership is transferred on the UI thread; cancellation closes only
  the accepted session. Existing session notification entry remains supported.
- Do not move native library paths or change signing identity in Base-only changes.

Known validation boundary: JVM fixtures and APK integrity checks are not an
Android device UI/instrumentation run. Test opening a fresh video, cancelling
during API resolution, switching videos, quality, PiP and background playback
on device before regarding the lifecycle changes as fully verified.

## 0.9.5 — Native UI and shared video titles (Base only)

- NativeTabs uses the platform selectable background and native text colors,
  with selected text bold/underlined. Both resource themes have neutral
  grayscale accents; no per-page teal pills.
- PlayerTitle owns a cancellable, asynchronous title translation for the
  same video across full player, portrait player and mini-player. Uses
  FeedTitles and its existing profile/content-keyed memory and disk cache.
  The global Dịch tiêu đề switch also controls related videos. Defaults on
  for fresh preference stores; existing explicit off remains respected.
  Original titles remain the fallback when translation is unavailable.
- Portrait video always has the two equal content tabs; no close button or
  duplicate transcript icon. Landscape retains the ability to hide the
  side panel for full-screen viewing. The discovery list displays only one
  title, with original titles available by disabling translation.
- MPV/Piper packages, models, playback logic and package signature unchanged.

UI validation: source and JVM checks, APK integrity; no actual phone rendering.

## 0.9.6 — Preserve browse state when closing player (Base only)

- BrowsePanel retains its FeedPanel/view on pause and when switching main tabs.
  FeedPanel suspends/cancels list/title jobs without clearing loaded items,
  translations or scroll. Actual disposal happens on activity destruction.
- FeedCache.Snapshot carries transient presentation/translated titles in
  process memory; persisted list schema remains unchanged. Main and mini
  browse surfaces transfer the latest snapshot (including cursor and scroll),
  and avoid restoring when the retained view owns that same snapshot.
- MainActivity no longer forces Explore on player close. A visited mini
  browse surface passes the selected page back before navigation.
- Account/session scope and cache epoch invalidate the retained panel on
  account change or explicit cache clear. Translator-profile changes invalidate
  the retained title map. An in-flight disk read cannot overwrite a newer
  memory snapshot. Only explicit reload or missing state needs a new list fetch.
- No runtime package, native model, signing or playback changes.

Tests: snapshot memory-only presentation, disk compatibility, pagination,
translation, native playback and background policies. Android activity/UI
transitions still require device verification.

## 0.10.0 — Shared application state and use-case boundaries (Base only)

Architecture:
- VideoId identifies a BV video and part, AV alias (when aid is verified),
  or episode. VideoOpenRequest separates open, resume and restart; selecting
  or resuming the current session preserves its live position, and restart
  explicitly seeks to zero. Short URLs still require source resolution.
- TitleRef is the shared title model. TitleRepository owns normalized title
  caching (existing title-cache format and translator profile), bounded batches,
  and SingleFlight sharing between Explore, History, Related, player and mini
  player. AppEvents broadcasts title preference/profile and cache changes.
  MediaSession and notifications receive the same translated display title.
- WatchEntry, HistoryRepository and HistoryRecorder separate data, persistence
  and per-session checkpoint policy from the HistoryPanel UI. History preserves
  existing preferences, searches both title languages, retains page/search state,
  suppresses the deleted active session, and updates progress every 15 seconds
  (also at explicit pause/close/failure checkpoints).
- FeedCache and cover writes use epoch checks so invalidated in-flight jobs do
  not restore data after deletion. New requests may intentionally refill cache.
- PlaybackStatePublisher handles state, rate, position and heartbeat updates.
  RuntimeAccess serializes runtime mutations against pending video opens.
  A changed loaded MPV binary requires a process restart; neither runtime
  archive nor runtime/native model storage locations change.

Regression scenarios:
- Selecting a current P1 video through another canonical URL does not restart;
  P2 remains distinct. History resume and restart are explicit use cases.
- Discover/related/history/player title subscribers share successful translations
  keyed by source text and translator profile; changing the profile invalidates
  presentation rather than overwriting the source title.
- Deleting the active history entry does not restore it at the next checkpoint.
- Closing/minimizing player preserves the retained browsing page and list.
- A pending video open blocks runtime mutation; runtime mutation blocks new
  video open. Native runtime replacement is not an in-process hot swap.

Validation: JVM fixtures and APK resource/signature checks, not an on-device
Android UI test. NativeVideoActivity still owns MPV presentation, gestures and
PiP lifecycle; this release is a targeted data/use-case refactor, not a complete
rewrite. Older stored titles that were previously truncated may require opening
the video again to obtain the full title.

## 0.11.0 — Stream reuse and history persistence (Base only)

- StreamCache keeps up to 16 private in-process stream descriptors for five
  minutes or until a known signed URL deadline minus 30 seconds. Account
  changes, explicit cache clearing and actual MPV errors invalidate entries.
  It skips repeat metadata/playurl requests without CDN probing. It does
  not keep MPV media bytes after the engine is released.
- FeedPanel skips redundant adapter refresh for equivalent snapshots; BrowsePanel
  retains attached history/settings views. CoverLoader shares a bounded worker
  pool and single-flight image fetches across Explore, Related and History,
  and avoids clearing a previously bound identical thumbnail.
- HistoryRepository stores bounded history in SQLite, partitioned by account
  UID when available or session scope otherwise. Old device-local JSON is
  migrated without attributing it to an account; use Lịch sử local to see it.
  A history row contains the watch timestamp, position, duration, cover, aid
  and cid. Updates replace only the individual row. Local deletes suppress
  reimport of older remote rows; no remote deletion is performed.
- BiliHistoryApi implements history cursor read (latest 30 records, video and
  episode only) and progress report using the existing account credential.
  After enabling the switch, history is fetched on entering the page and
  progress is sent on local checkpoints; manual pull also works independently.
  Stale queued progress is rejected, and network failures retain local history.
  Failed uploads are not replayed persistently offline. Actual authenticated
  API interaction remains unverified.
- PlayerTitle and RelatedPanel keep successful display translations across
  same-profile configuration refreshes. No duplicate media bytes or new runtime
  package are included.

Scope: This is an incremental refactor keeping the existing activity and MPV
lifecycle. It reduces unnecessary rebind/restore, not a single-activity rewrite.
Complete media byte caching and a service-owned native MPV engine are follow-up
work. JVM fixture coverage does not replace Android SQLite/UI/real-login tests.

## 0.12.0 — Single playback host and diagnostics (Base only)

- Package `io.nmd29.bilidub`, versionCode 59; namespace, native module IDs, private paths, model metadata, cache schema and account stores unchanged.
- MainActivity creates one BrowsePanel and mounts a sibling PlayerOverlay. The same browse state, video SurfaceView and MPV handle survive mini/full/transcript/tab switches. The player is no longer an Activity; notification, share, runtime-manager return and resume routes target MainActivity. Auxiliary model/runtime/account management Activities are intentionally retained.
- PlaybackSession owns the MPV handle and surface generation. A process-wide serial MPV queue orders native teardown before opening a replacement. Surface destruction posts detach to that queue; the native rendering/surface timing still needs physical-device validation.
- History checkpoints, reads, delete and clear are queued independently of the MPV worker and UI. A replacement media resolution waits for queued history work before accepting the new service session. Existing history scope and suppression guards remain.
- UI sampling is coalesced to one pending frame callback; empty transcript searches no longer acquire the Playback lock once per cue. Existing playback/quality/sync logic is retained in PlayerOverlay; full service-owned persistence across Activity destruction is not implemented.
- Logs: `Perf · cache waiting/ready`, `drop`, `decoder`, `cache`, `av`, `hw`, `MPV worker interval`, `UI queue`, and surface lifecycle. These identify hypotheses, not a proven device root cause. Compare the same video/quality with dubbing on/off, full/mini, transcript closed/open; send a log immediately after a hitch. There is still some synchronous preference/config access and transcript work on UI, and stream refresh may block the MPV worker during recovery.

### Build and upgrade

From the source project, using an Android SDK 36 and Gradle compatible with Android Gradle Plugin 8.13.2:
```sh
cd android-tts-bridge
gradle :app:assembleRelease
# Sign using the ORIGINAL application keystore and alias; never regenerate it for an update.
apksigner sign --ks /path/to/original.jks --ks-key-alias ORIGINAL_ALIAS \
  --out BiliDub-0.12.0-base.apk app/build/outputs/apk/release/app-release-unsigned.apk
apksigner verify --print-certs BiliDub-0.12.0-base.apk
```
Verify the certificate SHA-256 against the installed version or original signed APK before using `adb install -r`. Do not uninstall or clear app data to work around a signature mismatch.

The supplied unsigned Base was built offline with ECJ, D8, AAPT2 (Android SDK 34, target 34, min 26), zipalign, the existing MPV 0.2.1 Java classes and assets, and existing OkHttp/Kotlin/coroutines resources; no native .so or model is included. The Gradle project still specifies compileSdk 36. The original signing credential was not available/verified; the output is not directly installable until signed.

### Validation

36 JVM test entry points passed (including BiliSource parser without optional external JSON fixtures); 5 JS handoff tests, SQLite v1→v2 fixture and new static single-host/Base contract passed. MPV archive import and Piper native package fixture tests need the original fixture archives; no ARM64 physical-device playback, PiP, UI or stutter profiling was performed. The MPV AAR range fixture did pass.

Device regression checklist:
1. Fresh launch and upgrade signed with original key: verify old model selection, runtime availability, account and history.
2. Open regular link, share text, short link and Bangumi; cancel an in-flight open, retry a failed open, open another video.
3. Rotate, toggle transcript, mini/full repeatedly; switch Explore/History/Settings and return to active video. Verify time advances and no new MPV startup.
4. Seek from transcript/history, pause, play, change quality (including rollback), switch speed and test audio focus.
5. Background/PiP and notification play/pause/stop, return through notification; dismiss PiP; close video and reopen.
6. Test Piper preview/dubbing, Android TTS, translation, cache and persisted settings.
7. While hitching, copy log immediately, noting selected video quality, TTS engine and display mode. Cache transitions with low cache suggest I/O/network; increasing decoder/frame drops suggest decode/render pressure; UI queue or MPV worker interval spikes indicate scheduling/blocking. No single log proves causation.

### Compact Base packaging (0.12.0)

The alternate compact unsigned APK removes the unused MPV bundled subtitle font
(`subfont.ttf`); BiliDub captions use Android TextView, not the upstream
MPV Utils font-copy path. The CA bundle remains. R8 removes unreachable
dependency code with optimization and obfuscation disabled; all app classes,
MPV/MPVNode classes and Piper JNI class are kept. All 31 native method signatures
were compared with the unshrunk build and are unchanged, and the reflective
`systemLibraryLoaded` flag and coroutine service providers remain present.
No native runtime/model changes. No physical-device test has been performed.

`tools/build-compact-base.sh` reproduces the compact packaging with the previously
used local Android toolchain and jar dependencies, without requiring credentials.
Set DEPS, ANDROID_JAR, BUILD_TOOLS and OUTPUT as described in that script.
The earlier Gradle build instructions still produce the non-compact variant.

## 0.12.1 — Session ownership and UI isolation

See [REVIEW-0.12.1.md](REVIEW-0.12.1.md) for architecture, known limits, performance measurements to collect and packaging verification. Build the compact Base with the same `tools/build-compact-base.sh` procedure; version code 60.

## 0.12.2 — Service-owned playback and History

PlaybackService owns PlaybackSession. MainActivity reconnects to the live session after recreation. A detached overlay releases its Surface and listener. Explicit close and task removal end playback. Process-death restoration is not included. Old review files describe earlier releases.

History has account and device tabs. Tap a row to resume, hold to restart or remove. History settings are under Settings and in the overflow menu. Progress-only updates preserve the list. Explore's load-more action scrolls with the list.

Verification: 40 offline JVM tests, SQLite, five browser handoff tests and static ownership/package checks. Live Bilibili, original upstream Piper APK range fixture and Android device lifecycle tests were not run. Device checks: rotate while playing, recreate Activity while backgrounded, reopen from notification, switch media, exit PiP, stop via notification, scroll to the bottom under mini-player and compare TTS on/off logs.

## 0.12.3 — Source-only development snapshot

- Compact player details by swiping up across the Related / Transcript tabs. Swipe down there to restore the title and time controls. The seek bar stays full width. Tap the single-line title for all text. Related refresh is at the end of the list.
- Status is overlaid on the video. Android PiP receives caption updates and session-scoped rewind 10s, play/pause and forward 10s actions. Android decides when the action menu appears.
- Direct MPV with automatic native buffering is the default. In Settings → Cache choose a custom demuxer RAM budget for the next video. Legacy disk ranges can be deleted; no loopback relay remains.
- Watch positions and StreamCache metadata retain existing logic. Existing runtime packages and model paths are unchanged.
- JVM test VideoRangeTest uses a fake HTTPS origin and a real loopback connection. Physical-device checks remain necessary for MPV local transport, PiP subtitle visibility, system actions, touch handling and stutter. No APK built for this snapshot.

## 0.12.4 — Source-only changes

Ordinary opens (Explore, related videos and pasted links) now query the saved position on the resolver worker after media identification and pending history writes. Only the active history scope is used. An explicit restart, explicit history position or already active player takes precedence. Missing, completed, different-part and conflicting CID entries do not auto-resume.

Swipe down on the video or tap the down arrow during resolution or MPV startup to minimize. The opening task continues in the same overlay. Tap the mini view to expand or × to cancel. Test on Android with slow network, a cached link, a fast switch to another video, and a long multipart title. No APK built.

## 0.12.5 — STV Cloudflare DoH (source only)

Replaces the earlier Google DoH resolver with the Cloudflare JSON DoH endpoint (https://cloudflare-dns.com/dns-query). Bootstraps only that hostname via 1.1.1.1 and 1.0.0.1, retaining normal TLS certificate and hostname verification. The STV-only resolver is the default if no DNS preference has been saved. Existing explicit system-DNS selections remain unchanged; the prior enabled setting selects Cloudflare without migration. Other providers keep system DNS. Fixture tests cover endpoint, request headers, bootstrap, address validation, TTL and settings persistence. Real device connectivity remains unverified. No APK built.

## 0.12.6 — Frozen video with advancing audio (source only)

- Surface lifecycle snapshots bind each size change to its generation, discard stale callbacks, and coalesce reconciliation onto the serialized MPV worker. The video track is enabled on reattachment; the audio session is retained. During established playback, detaching disables video decoding and switches video output off. Reattached output restores the track and geometry without issuing a new loadfile.
- PlaybackSession checks explicitly disabled video tracks or an explicitly unconfigured output while the clock is advancing, outside seeks/buffering. At most two automatic recoveries per session, with a ten-second cooldown. Unsupported or unavailable properties alone do not trigger a recovery. This is not proof of presentation to the physical screen.
- Player settings offer manual video-output restoration and a persistent choice of auto-safe (default), MediaCodec copy, or software decoding. Restoration may briefly interrupt picture/audio while MPV reconfigures itself; no new source resolution is requested. Software decoding uses more CPU and may be too slow at high resolution.
- Perf logs include video track, VO configured, output width, codec, decoder output FPS estimate, audio clock, native warning categories, active hardware decoder, drop counters and surface generations. Actual GPU/decoder freeze with a valid configured output cannot be conclusively detected from these properties; physical-device reproduction required. No runtime or package changes. No APK built.

## 0.12.7 — Background transition continuity (source only)

- Ordinary Surface loss disables the GPU output and detaches the Surface without explicitly deselecting/reselecting video or audio tracks, pausing, seeking, or reopening the file. Geometry is submitted before restoring GPU output. Video selection is restored only if MPV disabled it, or an explicit output recovery requires it. This supersedes the unconditional track disable in 0.12.6; null VO may keep video decoding active, increasing power use, until MPV changes its own decoder state.
- Manual/error recovery remains a separate, bounded operation. It can reset the video track when audio is available; it is not triggered while the presentation is hidden.
- Presentation is published as one immutable snapshot, preventing intermediate foreground/PiP states. A hidden-pause command rechecks current permission when it runs. The explicit background-audio action grants permission before moving the Activity back. Existing pause intent and session-owned TTS remain unchanged.
- Perf logs mark presentation changes and Surface output transition duration. Actual MPV/Android reconfiguration may still introduce a short gap; device repro is required, with TTS enabled/disabled and manual background/Home/lock transitions. No APK built.

## 0.12.8 — Compact temporary 2× indicator (source only)

The long-press speed indicator is a separate small 13sp badge at the top center of the video, shown only during temporary 2× playback. It hides on release, speed change, quality/recovery transitions, background, mini and PiP. Other gesture hints retain their existing appearance. No change to hold speed, playback commands or runtime packages. No APK built.

## 0.12.9 — In-video controls and repeated CDN access errors (source only)

- Portrait and landscape share a permanent compact bottom video overlay: single-line title, translate action, time, progress slider, quality and rotate/fullscreen. Controls auto-hide; tapping the video reveals them. The title opens its full text. Captions move above the visible controls. The two content tabs begin directly below the video in portrait; no detail panel or reparenting, and no vertical tab drag for a detail panel that no longer exists. Mini and system PiP retain their previous controls. The concept image is illustrative, not a device rendering.
- After two recorded video failures with access-denied/gone HTTP status, ask the authorized playurl API for fresh DASH sources rather than exhausting all old URL variants. After four, try the existing authorized single-file MP4 fallback if not attempted. The global six-retry and 45-second recovery budgets remain; no CDN preflight or rewriting signed URLs. If refresh yields no new usable URLs, remaining old authorized unfailed candidates can still be attempted within budget. This cannot guarantee permission or connectivity; repeated 403 may have other causes.
- Source/package tests do not verify Android visual layout or live CDN access. No APK built.


## 0.12.10 — Direct API default and bounded MPV startup

- Auto uses the quality granted by the authorized playurl API (initial request still asks for qn 80), and the first valid returned representation and audio track without H.264/bitrate ranking. Within each representation, use its base URL followed by returned backups. Manual quality preferences remain supported. Response order is not a guarantee of the official client's internal ABR choice.
- Direct MPV opening remains the default, without CDN preflight. HTTP access errors and MPV failures trigger recovery; missing video, missing audio and stalled seek have independent 10s, 5s and 8s deadlines respectively. On audio-only failure, retain the verified video and try the next audio source. MPV synchronous operations are subject to its 8s network timeout; a native call may delay the Java watchdog.
- The existing six-retry/45s budget gates starting another recovery; the current attempt is not killed simply because that cumulative budget runs out. Explicitly log audio host/bitrate and resume seek without exposing signed URLs. Apply phase deadlines to quality switching too, preserving rollback behavior.
- Regression fixtures cover API response order, granted quality, backups and phase deadline boundaries. Live CDN, decoder and Android device behavior require review.


## 0.12.11 — Direct upstream GitHub runtime download

- MPV 0.2.1 uses the official GitHub release AAR as the first source. Its complete file SHA-256 and the exact 19,199,080-byte ARM64 range match the existing Maven Central artifact; on GitHub network, range or checksum failure, try the previously pinned Maven URL once. Cancellation prevents fallback.
- Piper 1.1 already downloads its verified ARM64/eSpeak ranges directly from the upstream GitHub release and remains unchanged. Neither runtime nor voice models are added to Base, and manual ZIP import remains available. No third-party binary is rehosted in the BiliDub repository.
- Confirmed the MPV GitHub release returned HTTP 206 and the exact pinned SHA-256 of the ARM64 range. Device download/playback requires review.

### v0.12.35 — Navigation and player gestures
- Native nested-scroll header with fixed content viewport; bottom and subtab gestures preserve cache/scroll state.
- Explore automatic pagination near the end of a scrolling list; manual retry retained.
- Portrait drag to mini-player, mini-player drag up, swipe up for fullscreen and down to leave, double tap seek, hold 2×, pinch zoom and lift for precision seek.
- No new gesture preferences, no new dependencies or subtitle/playback resolver changes.

### v0.12.36 — Adaptive dubbing
One narration voice, measured WAV durations, 10-ready-cue lookahead, 500 ms target, 1.30x speech and 0.85x video limits relative to the selected rate. No subtitle deadline cuts; excess work queues and may drain after EOF. Explicit seeks reset narration. Missing/failed synthesis remains an error, not a synchronization skip. UI keeps a fixed transcript footer. No engine or dependency change.

### v0.12.37 — Text rules and player polish
Shared transcript/series sheet has square bottom corners and opaque list backgrounds. Relative seek feedback uses side placement and accumulation. Native transcript selection adds replacement, omit and interjection rules. Non-empty replacements apply to display and speech; empty legacy replacements and omissions are speech-only. Raw translation cache is unchanged; invalidate only affected buffered audio. No scheduler, MPV buffer or RAM budget changes.

### v0.12.38 — Tap to select transcript words
Tap a word and expand/shrink each end using native popup controls, then replace, omit or copy. Existing matching rules can be edited/deleted. Follow pauses only while selecting. Unified omissions include active legacy interjections and empty replacement rules; inactive legacy terms can be recovered in settings. No scheduler, buffer or provider changes.

