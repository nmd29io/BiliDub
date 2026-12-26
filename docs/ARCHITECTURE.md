# BiliDub architecture

Current implementation at v0.12.56. For historical changes see [CHANGELOG](../CHANGELOG.md); source takes precedence over this map. Java files below are in `android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/`.

## Entry and lifecycle

```text
Explore / history / share / paste / browser intent
  -> MainActivity -> MediaOpenCoordinator -> BiliSource / StreamCache or XSource
  -> PlaybackService -> PlaybackSession -> MPV or narration clock
                     -> deferred subtitles / optional ASR -> Playback -> translation -> TTS
  -> PlayerOverlay (observer, same session across presentation changes)
```

| Area | Source entry points | Responsibility |
| --- | --- | --- |
| Navigation and gestures | MainActivity, BrowsePanel, NativeTabs, SwipePager, CollapsingHeaderLayout, PullRefreshLayout, GesturePolicy | One retained browse root; presentational tabs, header, refresh and scroll. |
| Media opening | VideoId, VideoOpenRequest, MediaOpenCoordinator, BiliSource, XSource, StreamCache | Canonical video/part/episode, short-link resolution, account/quality-scoped stream descriptors, explicit resume/restart, stale-open cancellation. |
| Native playback | PlaybackService, PlaybackSession, PlaybackController, VideoSurfaceState, VideoOutputHealth, PlaybackStatePublisher | Service-owned session, serialized MPV worker, generation-bound surface, seek/quality/rate/audio focus and MediaSession. |
| Player UI | PlayerOverlay, PlayerContentTabs, PlayerSheet, RelatedPanel, CommunityPanel, FollowControl, SeriesInfo, SeriesTitles, SeekFeedback, TranscriptWordPopup, WordSelection | Single overlay, mini/portrait-full/landscape-full/PiP, shared sheets, lazy comments and channel uploads, transcript selection and seek feedback; no independent MPV ownership. |
| Account and sources | BiliAccountStore, BiliLogin, BiliCookie, BiliPlaySession, BiliWbi, BiliSubtitle, BiliCommunity, TrackInfo | Keystore-protected credentials, native session/signing, catalogue/track validation. |
| Narration | Playback, AdaptiveDubScheduler, SpeechSync, AudioOutput, Softsub, CueContext, AndroidTtsFiles, PiperRuntime | Cue buffering, translation, WAV synthesis/playback, measured-duration scheduling, independent user rate. |
| Settings and text | HomePanel, Settings, TranslationOptions, TtsChoices, SpeechTextRules, TextRuleConfig, SpeechTextOptions | Translation profile, voice/volume, immutable raw text, display replacement and speech-only omissions. |
| Browse/history | FeedPanel, BiliFeed, FeedCache, CoverLoader, TitleRepository, HistoryPanel, HistoryViewModel, HistoryRepository, HistoryRecorder, HistorySync | Shared title/cover caching, retained pages, scoped SQLite history and optional sync. |
| Runtime/models | RuntimeModule, RuntimeManagerActivity, RuntimeAccess, MpvRuntime, MpvRuntimeDownload, PiperNativeDownload, PiperModels, PiperCatalog, AsrModelsActivity | Verified independent native runtime/model packages, gated mutations, preview and cancellation. |
| Diagnostics | BridgeLog, CrashLog, PlaybackDiagnostics, SessionTrace | Local logs, bounded counters and opt-in diagnostics; redact credentials and signed URLs. |

MainActivity handles all four PiP layout configuration changes directly; unexpected Activity recreation can reconnect to the service-owned live session and initializes chrome from its actual PiP/ready/position state; process-death playback restoration is not implemented. Explicit close/task removal ends the session except the intentional PiP audio-only handoff. Surface detach preserves the independent DASH audio track. When the selected external audio is ready, disable forced window and suspend only the video track; reselect its exact ID after attaching the new Surface with the previous GPU driver, avoiding a VO-option-triggered global seek. Other streams retain the fallback output-only path. Do not seek/reopen media merely to animate a view. PiP on Android 12+ uses early auto-enter parameters and video bounds; resize after entry. Surface retirement invalidates the generation immediately and queues exact-generation detach without an Activity-thread wait; true native window teardown is asynchronous. PiP suppresses source-hint updates during transition and refreshes after normal layout; presentation, Surface resize and MPV VIDEO_RECONFIG reset watchdog observation. PlaybackTiming preserves the last stable clock while seeking, identifies explicit seek completion or actual discontinuity, and keeps TTS audio/cue during ordinary interruptions. The existing MediaSession remains shared with native PiP; native RemoteActions expose audio-only, play/pause and seek (limited by system slot count). Explicit PiP audio-only finishes the Activity while retaining the session; notification/launcher reattach. Regular PiP dismissal still closes playback. Tracked native dialogs dismiss before PiP and on pause; late settings results cannot open in PiP. New Surface attachment waits for valid first geometry before GPU reconfiguration.

Narration resume/rate changes must not restart a completed MediaPlayer. Portrait fullscreen is an explicit presentation flag. Community comments use the retained swipe pager beside information and Series; uploader opens a managed sheet.

Fullscreen title opens the retained content panel; handle drag translates only the panel until settlement. Comments translate only committed visible rows with an isolated provider/profile-scoped cache key and a narration-readiness gate. Transcript rows carry immutable rule span metadata; one anchored toolbar and two draggable selection handles edit original rule identity. Recognized interjection omission entries expand repetition/elongation, ordinary terms remain literal.

## Video and subtitles

- The media path is short-link/metadata → verified account or guest BUVID → authorized playurl (WBI/PGC) → primary validated video/audio URLs. Select actual response qualities, prefer AVC for a quality and highest audio bitrate. Auto observes account permissions. MPV uses direct FFmpeg HTTP, 1 MiB request settings and native-default cache/demuxer buffering; no loopback relay, disk range store, CDN probing or automatic video CDN alternatives. Manual quality switching may roll back.
- Subtitles start on a cancellable independent worker as soon as the CID/episode identity is known, concurrent with playurl (stream-cache hit starts immediately). Transfer the same job to the service; no duplicate download and MPV never waits for it. Cache hit first; reuse the opening session WBI key when available; otherwise signed `/x/player/wbi/v2` → legacy `/x/player/v2` → existing JSON `/x/v2/dm/view`. Preserve bvid/aid/cid/part and episode identity; rank viable vi/zh tracks. Accept `body` or `data.body`, normalize each cue (discard invalid or wholly outside the video, clamp the end to metadata duration, sort; reject empty tracks) and attach cues without restarting MPV.
- Uploader UID comes from validated UGC video metadata; channel uploads use WBI space archive, replies use video aid/type 1. Follow/unfollow requires the current saved session and CSRF; relationship state is re-read after the POST; if readback fails after confirmed code 0, retain the acknowledged result. Unknown relation requires explicit follow confirmation or read-only retry. The Following feed refreshes on next activation only for the changed account. Community lists are transient, bounded and lazy; no background media/network dependency. Comments are read-only.
- Subtitle-only bounds: six unique CDN URLs, 30 s network deadline (6 s per API call, 12 s per CDN call, capped by remaining deadline), up to three HTTPS requests per redirect chain. Never forward account cookies beyond exact HTTPS API origin. Failed/login-restricted tracks are not cached; original video still plays. No verified protobuf decoder or OCR fallback. Optional ASR starts only after a successful explicit catalogue confirms absence of a supported track; an invalid/missing catalogue, login requirement or track-download failure is not absence.
- Signed URLs and session cookies are not diagnostics. The source catalogue may change; fixture tests alone cannot prove live connectivity.

## Translation, TTS and text rules

```text
Original cues -> raw translation (profile/context/cache) -> display replacements -> transcript/caption
                                                       -> speech text rules -> WAV cache/synthesis -> scheduler
```

- Index Translate is a built-in editable API profile, independent of the existing custom profile. Both use the same OpenAI-compatible chat/completions transport and optional GET /models discovery, with endpoint-bound encrypted keys in separate slots. Existing Index model selections and default endpoint cache identities are retained; endpoint/model edits isolate cache entries. Contextual title, neighboring cues, glossary and style are shared; STV uses its own transport and optional STV-only Cloudflare DoH.
- One narration voice uses measured WAV durations: `AdaptiveDubScheduler` looks at up to 10 ready cues, targets 500 ms delay, bounds speech at 1.30× and video correction at 0.85× relative to user speed. Use gaps; do not expire started narration at cue end. Excess queued narration can drain after EOF; failures remain errors. Seek/session/provider reset invalidates stale audio.
- Text edits preserve raw translations and only invalidate affected synthesized speech, with no forced reset of the active voice. Unified omissions are speech-only; nonempty replacements affect display and speech. Music filtering is conservative text/metadata detection.
- Piper runtime/model loading is process-owned and retained across handoffs. Memory trim is conditional on playback, warming and recent synthesis activity. ASR models are downloadable files only.

## Cache and persistence

| Store | Implementation / scope | Defaults and invalidation |
| --- | --- | --- |
| Stream descriptors | StreamCache; account/quality + canonical media identity | RAM only, up to 16 entries, max 5 min or earlier signed expiry; invalidated by scope, clear or actual errors. |
| Raw subtitles | SubtitleCache; session + route/aid/cid/part + language/track | 32 MiB default, max 128 MiB / 512 entries, 7-day TTL; validated original cues, LRU, clear epoch. |
| Translations | DiskCache; SQLite profile + cue identity / source timeline | 32 MiB logical default; separate from speech cache and original cue cache. |
| WAV TTS / preview | DiskCache; final spoken text and voice/model identity | 128 MiB TTS and 32 MiB Piper samples by default; audio TTS limit adjustable, other cache policies retained without limit controls. |
| Explore / title / cover | FeedCache, TitleRepository, CoverLoader | Account/mode/query or translator-profile scope; retained scroll, epoch and generation guards. Compressed thumbnail variant with original URL fallback and bounded attached-view retry. |
| Watch history | HistoryRepository, HistoryRecorder | Scoped by account UID/session plus device history, bounded SQLite rows; optional sync. |

Cache limits are preferences, not RAM guarantees. Video disk-range files/preferences are migrated away by BiliApplication/LegacyVideoCache. Model/runtime files and history are not disposable media caches.

## Build and verification

- Application ID `io.nmd29.bilidub`, namespace `io.nmd29.wvttsbridge`, minSdk 26 / targetSdk 34. Version in app/build.gradle.
- Compact Base uses pinned dependencies and SDK 34 build tools, ECJ/R8, resource/package verification; MPV 0.2.1 and Piper 1.1 ARM64 runtime packages and models are installed separately. Runtime updates are not in-process hot swaps.
- CI and signing in [GITHUB-ACTIONS.md](../GITHUB-ACTIONS.md). Tests in `tests/`; required gates defined in the workflow. JVM/static/package tests are not real Android playback tests. See [development rules](../AGENTS.md) for device verification and release reporting.


- Explore, History and Related have independent presentation-only list/large/grid preferences. Live and cached swipe preview share the row renderer; navigation anchors use logical item indices, with no feed reload on layout selection.

- Player portrait content uses a fixed 36dp information/comments/transcript/optional series tab rail, with retained transcript search and scroll. Only lower content translates; retained page lists preserve scroll. Inactive-page thumbnail previews read memory only, with normal binding after selection.
- History checkpoints use existing playback samples: first positive playing position, every 30 seconds of ongoing playback, pause/EOF and existing lifecycle saves. Opt-in account-scoped UGC web heartbeat, bounded reporting queue and one transport retry; API error codes are logged without credentials.

- Explicit history pull restores pre-request locally hidden account history; automatic pulls preserve hidden rows. Inline transport sits above the bottom-edge seek rail, a shell-level 32dp touch overlay spanning 20dp of video and 12dp of tab header. Fullscreen retains seek above transport. Relative drag starts at the live playhead, ignores tap/jitter, commits changed targets only on release; cancel/multitouch/lifecycle changes discard preview. The existing tab panel translates with the video bottom during inline minimize drag and settle, without fetching or remeasuring per frame. Transcript short tap seeks except marked text, which opens the rule editor; long press selects. center double tap toggles playback. Episode titles translate only on visible committed Series rows; transcript selection popup fits the current visible window.

## Floating mini-player and speech grouping

- The optional floating mini-player is a presentation of the same service session: drag vertically or horizontally, dock to either side, drag beyond an edge to hide, tap the edge handle to reveal. The existing horizontal mode remains the default.
- Native narration can group up to four close source cues via Auto (local density), slow/normal/fast, custom interval/span or off. Grouping applies only to synthesis, not original timeline or translation cache identity. Grouped audio is not stored under an individual cue in the in-memory cache; disk synthesis keys use final speech. The UI permits a session override or saved global default.
- An in-flight translation/synthesis of the next due cue may temporarily reduce video speed to 85% of requested speed, bounded to a four-second media-time lateness window; existing hold/EOF constraints continue to apply. No video seek/restart.


## Manual transport

- The last manually selected mode is saved. VIDEO uses existing DASH/MP4; AUDIO opens only a validated separate DASH audio URL as the primary source (no video load or audio-add), rejects muxed-only streams. TTS releases MPV and advances a worker-owned monotonic clock only when subtitles exist and playing is allowed; no media CDN bytes for playback (optional ASR still needs the source audio). Metadata/stream catalogue and subtitle acquisition still use the existing opening flow.
- Changing between transports pauses the same Playback scheduler at the stable position; opening/seek verification and rollback use existing bounded phase deadlines, not a new track. Only explicit narration seeks set the seek flag. MPV lifecycle and surface callbacks remain separate; auto system PiP is restricted to VIDEO. Audio-only and TTS use the existing background/MediaSession policy.
- General settings (HomePanel) have an eight-entry index with static subpages (ASR opens its existing model manager). Back returns to the settings index before leaving Settings; tab switching preserves the active settings page. Account and next-video quality are grouped by platform; TTS voice/model actions depend on the selected engine, and the runtime/model manager remains accessible from Data. ASR shows local mode/language/model readiness and prevents selecting an installed model incompatible with the chosen language. General settings own persistent decoder, merge policy, adaptive slowing, captions style, ducking and mini style, and default mode/quality for the next opening. Shared preference keys are unchanged; active playback receives preference updates without replacing the session. The quick player menu exposes mode, current speed/quality, volume, PiP/background and recovery actions; CC toggles captions directly. Its General settings shortcut minimizes the current video. Merge settings now persist globally, not per-video. The single adaptive scheduler remains; disabling speed correction only disables transport slowing.

X: `XSource` gọi guest hoặc session GraphQL trực tiếp; `XGraphql` xử lý status/native media/unified card/VMAP và `XMetadata` xác thực MP4. `XTimeline` đọc feed/search/profile và phân trang; `XSessionStore` mã hóa phiên tách riêng, `XLoginActivity` chỉ WebView đăng nhập X chính thức. `XTransactionId` đọc metadata web công khai và asset X, không chuyển phiên ra CDN. `XProfilePanel` giữ hai trang khám phá X qua PlayerContentTabs/SwipePager và màn hình tìm kiếm riêng; mỗi PlatformVideoPanel giữ vị trí cuộn, cursor và request riêng; chỉ trang đang chọn được tải. Đổi phiên xóa cache danh sách; XSource dùng NetworkCleanup để hủy request/đóng TLS ngoài UI thread. `BrowsePanel` chuyển riêng `FeedPanel` / `XProfilePanel` mà không đổi player, lịch sử hoặc gesture. Ảnh X lấy từ CDN công khai pbs.twimg.com qua CoverLoader, không gửi cookie; ảnh được giữ trong lịch sử theo loại VideoId. PlatformVideoPanel dùng profile video cùng tác giả; CommunityPanel dùng TweetDetail cho bình luận công khai, tải khi tab hiển thị, hủy khi rời tab/PiP. Video X dọc có chế độ thu gọn phía trên nội dung với animation video và panel đồng bộ, không đổi gesture Bilibili. X dùng chung VideoRows và TitleRepository cho bố cục và dịch tiêu đề đa ngôn ngữ. Cài đặt chung dùng `XAccountOptions` với Khám phá; phiên X vẫn tách riêng, lựa chọn chất lượng MP4 X tốt nhất/thấp nhất có bitrate (VMAP dùng điểm kích thước) áp dụng khi mở video tiếp theo. ASR dùng `Playback.cleanAsrText` để bỏ kết quả không chứa chữ/số trước khi append cue; giữ nguyên dấu câu đi kèm lời thoại. X và ASR chạy trước: [thiết kế và giới hạn](ASR-X.md).

**Thư viện:** BrowsePanel chọn nền tảng cho LibraryPanel (Đã xem/Đã thích/Đã lưu); giữ trang, chỉ tải trang được chọn. PlatformVideoPanel/PlatformVideoRows dùng chung phân trang, dịch tiêu đề, bố cục, ảnh và hủy request. BiliLibrary đọc video thích gần đây, thư mục sưu tập và Xem sau; XTimeline đọc Likes/Bookmarks đúng phiên. HistoryRepository giữ thêm xuid riêng trên máy, vẫn lưu device history; không đồng bộ lịch sử xem X lên/xuống vì chưa có API web xác minh. Đổi nền tảng lọc lịch sử; xóa trên máy chỉ ảnh hưởng nền tảng đã chọn.
