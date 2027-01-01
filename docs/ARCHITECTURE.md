# BiliDub architecture

Module overview, historical details consolidated; current source is authoritative. For historical changes see [CHANGELOG](../CHANGELOG.md); source takes precedence over this map. Java files below are in `android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/`.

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
| Navigation and gestures | MainActivity, BrowsePanel, PlayerContentTabs (ViewPager2/TabLayoutMediator), BrowseHeader (AppBarLayout), SwipeRefreshLayout, GesturePolicy | One retained browse root; presentational tabs, header, refresh and scroll. |
| Media opening | VideoId, VideoOpenRequest, MediaOpenCoordinator, BiliSource, XSource, StreamCache | Canonical video/part/episode, short-link resolution, account/quality-scoped stream descriptors, explicit resume/restart, stale-open cancellation. |
| Native playback | PlaybackService, PlaybackSession, PlaybackController, VideoSurfaceState, VideoOutputHealth, PlaybackStatePublisher | Service-owned session, serialized MPV worker, generation-bound surface, seek/quality/rate/audio focus and MediaSession. |
| Player UI | PlayerOverlay, PlayerContentTabs, PlayerSheetHost (BottomSheetBehavior), PlatformVideoPanel, CommunityPanel, AuthorPanel, SocialControls, SeriesInfo, SeriesTitles, SeekFeedback, native selection ActionMode | Single overlay, mini/portrait-full/landscape-full/PiP, shared sheets, lazy comments and channel uploads, transcript selection and seek feedback; no independent MPV ownership. |
| Account and sources | BiliAccountStore, BiliLogin, BiliCookie, BiliPlaySession, BiliWbi, BiliSubtitle, BiliCommunity, TrackInfo | Keystore-protected credentials, native session/signing, catalogue/track validation. |
| Narration | Playback, AdaptiveDubScheduler, SpeechSync, AudioOutput, Softsub, CueContext, AndroidTtsFiles, PiperRuntime | Cue buffering, translation, WAV synthesis/playback, measured-duration scheduling, independent user rate. |
| Settings and text | HomePanel, Settings, TranslationOptions, TtsChoices, SpeechTextRules, TextRuleConfig, SpeechTextOptions | Translation profile, voice/volume, immutable raw text, display replacement and speech-only omissions. |
| Browse/history | ExplorePanel, PlatformVideoPanel, StreamList, PlatformCatalog, BiliFeed, FeedCache, CoverLoader, TitleRepository, HistoryPanel, HistoryViewModel, HistoryRepository, HistoryRecorder, HistorySync | Shared title/cover caching, retained pages, scoped SQLite history; Bilibili auto-sync when signed in, X uses device history. |
| Runtime/models | RuntimeModule, RuntimeManagerActivity, RuntimeAccess, MpvRuntime, PiperNativeDownload, PiperModels, PiperCatalog, AsrModelOptions | Verified independent native runtime/model packages, gated mutations, preview and cancellation. |
| Diagnostics | BridgeLog, CrashLog, PlaybackDiagnostics, SessionTrace | Local logs, bounded counters and opt-in diagnostics; redact credentials and signed URLs. |

- PlaybackService owns the session and MPV worker; MainActivity/PlayerOverlay observe it. Surface generations prevent stale attach/detach; navigation never seeks or reopens media. PiP, MediaSession and audio-only handoff retain the session; explicit close ends it. Process-death playback restoration is not implemented. MPV is the only media clock; the removed manual modes do not create separate audio or synthetic TTS transports. The background action and voice/original volume controls work independently.

## Sources and subtitles
- BiliSource resolves canonical BV/aid/CID/part/episode and authorized playurl; select actual qualities. Separate DASH audio/video are loaded by MPV. Android platform MediaSession projects system controls without another transport. No automatic CDN probing.
- BiliSubtitle starts independently when identity is known; cache first, WBI then DM if unresolved. Validate, sort and clamp cues. Legacy player API is diagnostic only. Automatic ASR requires confirmed CC absence; lookup failure leaves CC unconfirmed and permits only manual ASR.
- Visible feed CC probes: two concurrent metadata requests; account/part scope, 2 MiB persistent status metadata, positive 24 h/confirmed negative retained until refresh or storage clear; preload up to two validated tracks. Subtitle fetch: three CDN candidates, 22 s overall, HTTPS redirects bounded. Never forward credentials to CDN or log signed URLs.
- XSource/XTimeline/XSessionStore handle X; WebSourcePanel/WebStreamResolver handle public web sources. See [ASR/X](ASR-X.md). Explicit account mutations require verified state and readback; no automatic POST retry.
- Public web playback carries only a validated document origin (HTML or explicitly observed WebView Referer) in the in-memory prepared stream; restrictive policies and direct URLs can yield no referrer. Probe, HLS sub-playlists, MPV and direct-file ASR use the same origin and app media UA. Never forward cookies, authorization, URL paths/queries, or synthesize an origin for an unobserved browser header. Respect HTTP 401/403; no access-restriction bypass.
- Web Media Resolver v2 separates discovery hints from validation: HTML URL/type declarations and WebView URL/explicit Accept hints identify HLS, DASH and file candidates; generic requests and transport fragments are not candidates. A same-origin breadth-first queue inspects at most six additional HTML frame requests at depth three, checking origin before each redirect. WebView retains at most 24 deduplicated candidates per top-page navigation; queued observations and stale selections are fenced by an epoch. Conflicting referrer contexts are cleared. WebView exposes no exact frame identifier or response MIME in this callback; cross-origin public frame requests are only observed when the page itself loads them. The optional Web userscript transfers a user-selected public page via the existing intent; it does not intercept requests or forward browser state. Existing VOD validation remains mandatory. The probe requests complete manifest documents for known HLS/DASH candidates and playlist children, checks complete responses within the existing byte cap, and uses a bounded prefix request for file candidates. Hints never replace format verification. Denials stop the request and show only stage, host, referrer presence and redirect count; no alternate credentials or automatic denial retry.

## Narration and models
- Raw cues → profile/context-scoped translation → display replacements or speech rules → WAV synthesis/cache → AdaptiveDubScheduler. Raw translations remain immutable.
- Scheduler: one voice, up to 10 ready cues, target 500 ms delay, speech correction up to 1.30×, video down to 0.85× user rate. No cue-end expiry; seek/provider changes invalidate stale audio; EOF may drain. Group up to four close cues for synthesis only.
- PiperRuntime, AsrRecognizer and AsrVad share verified Sherpa 2.0.4; independent serialized TTS/ASR workers. eSpeak helper produces phonemes. Voice migration stages and probes ONNX before atomic replacement; preserve source digest, tokens, speaker and original imports.
- Load native inference models on demand; explicit voice selection may warm that single voice. ASR/VAD are worker/job-owned, with the recognizer released when the final window is processed and re-opened only for an uncached seek. Piper/VietTiny and offline translation retain during short handoffs, release after idle grace or severe pressure when unused, and never delete installed files. MPV keeps its default cache timing/seek policy; packet byte caps depend on device RAM (per demuxer). Existing diagnostics log includes async per-process PSS and memory categories.

## Cache and persistence

| Store | Implementation / scope | Defaults and invalidation |
| --- | --- | --- |
| Stream descriptors | StreamCache; account/quality + canonical media identity | RAM only, up to 16 entries, max 5 min or earlier signed expiry; invalidated by scope, clear or actual errors. |
| Raw subtitles | SubtitleCache; session + route/aid/cid/part + language/track | 32 MiB default, max 128 MiB / 512 entries, 7-day TTL; validated original cues, LRU, clear epoch. |
| Translations | DiskCache; SQLite profile + cue identity / source timeline | 32 MiB logical default; separate from speech cache and original cue cache. |
| WAV TTS / preview | DiskCache; final spoken text and voice/model identity | 128 MiB TTS and 32 MiB Piper samples by default; audio TTS limit adjustable, other cache policies retained without limit controls. |
| Explore / title / cover | FeedCache, TitleRepository, CoverLoader | Account/mode/query or translator-profile scope; retained scroll, epoch and generation guards. Compressed thumbnail variant with original URL fallback and bounded attached-view retry. |
| Watch history | HistoryRepository, HistoryRecorder | Scoped by account UID/session plus device history, bounded SQLite rows; optional sync. |

ASR cache: 16 MiB/8192 files/7 days, exact media/account/model/language/window scope, in private files (migrated from Android cache; explicitly clearable). WAV/preview cache lives in cacheDir/tts-cache-v1 with idempotent legacy migration. Model/runtime/history are persistent, not disposable caches.

## UI
- Build 158: UiDialogs wraps real Material modal sheets and alert dialogs with the existing Activity/PiP lifetime guard. PlayerSheetHost uses a persistent Material behavior; AndroidX owns refresh and page swipes. Native selection ActionMode exposes translation replacement/omission/lookup while retaining transcript follow freeze. AGENTS.md and tools/audit-native-ui.py prohibit restoring the retired custom UI engines. MPV seek/surface, mini and player-only gestures remain special-purpose.
- Material bottom navigation tap-only; inner pager owns swipes. Retain scroll, logical anchors and committed-page loading; cached previews never fetch.
- PlayerOverlay owns presentation only: mini/full/PiP, shared sheets, transcript selection and seek feedback. Floating mini supports drag/dock/pinch; close at bottom on release.
- Transcript original/translation/Pinyin independent; selection freezes follow/revision. History checkpoint every 30 s plus pause/EOF; optional scoped Bilibili sync.
- HomePanel owns persistent preferences; quick player controls act on current session. Keep existing preference keys and migrations.

## Build
Application ID io.nmd29.bilidub; namespace io.nmd29.wvttsbridge; minSdk 26. Gradle defines version and SDK configuration. See [CI/signing](../GITHUB-ACTIONS.md) and [agent rules](../AGENTS.md). JVM/packaging tests do not prove device behavior.

[Full historical architecture](https://github.com/nmd29io/BiliDub/blob/8da30b9e01674ebf4b9ca8d8a34f09c1386ff45a/docs/ARCHITECTURE.md).

Bilibili and X share discovery, video lists, author UI, social controls, comments and player sheets. PlatformCatalog and SocialProvider normalize endpoint results and account context; SocialRepository coalesces reads/writes and caches confirmed state per account/entity. X related-video requests have no verified endpoint; do not substitute author uploads.

Player UI customization: [schema v1](player-ui.md). PlayerUiConfig validates bounded profile data and dispatches registered native actions; PlayerOverlay reparents only controls and keeps MPV, seek rail and session ownership intact.

### P4 review checkpoint — narration and subtitle services
Base: `review/v0.13.7-dynamic-ui` at `e09ffc7`. The earlier local P0–P3 commit objects were lost; their logical boundaries
have now been reconstructed above this P4 checkpoint. See MODULAR-REFACTOR.md.
The combined Android build and runtime verification remain pending.

- `SubtitlePipeline` owns subtitle prefetch and ASR job lifetime; it shares
  the existing service media lock, checks exact media/worker/account identity
  and attaches cues to the same Playback instance.
- `CueTranslation` owns the translator replacement, API-key lookup and
  legacy/stable translation-cache keys. A render captures one translator
  snapshot; completed translation remains associated with its cue context.
- `NarrationRenderer` implements the existing Playback.Renderer contract and
  applies speech rules only after emitting the untranslated-to-speech raw
  translation. The scheduler, cue timing, MPV and audio output are unchanged.
- `SpeechSynthesis` owns Android TTS generation, utterance IDs, engine
  readiness, WAV cache and process-owned Piper integration. Service still
  sequences startup and shutdown; backend close does not evict Piper.
- Local JVM policy, SQLite, static and Java syntax checks passed.
  Full Android type checking, signed CI build and device tests are pending.

### P5 settings/storage boundary
Player and narration use typed PreferenceStore keys with AndroidPreferenceStore over the existing bridge XML. SpeechRuleSettings owns legacy text-rule migration. CacheOptions delegates selective disk operations to StorageAccess; persistent translation configuration, account and runtime stores retain their current formats. See MODULAR-REFACTOR.md for phase scope.

### P6 opening use case
MainActivity routes through VideoOpenPolicy and MediaOpenAccess. AndroidMediaOpenAccess creates a cancellable application-scoped MediaOpenCoordinator; MediaSourceResolver owns source and cache resolution, while the coordinator owns service/history readiness and session handoff. PlayerOverlay observes the opening job and connects through PlayerSessionAccess; it does not own API resolution.

### P7 cross-module boundaries
HistoryMedia is the live history projection; repository/recorder/sync receive the
current-session guard from their caller instead of querying playback. StoreHistoryAccess
is the composition adapter for deletion. MediaClock is shared formatting;
CoverLoader owns cached-only series previews; PiP audio-only keeps the existing
action value in PlayerSessionPort. See MODULAR-REFACTOR.md for remaining integration seams.


### Unified model hub — stage 1
`RuntimeManagerActivity` is the common entry point for TTS, translation, ASR and
runtime management. `ModelManager` aggregates immutable `ModelEntry` snapshots
from the existing voice and ASR stores; `ModelCard` presents their shared
installed/selected status. Filtering is local to the snapshot. `ModelMemory`
remains the sole existing RAM-management path and is distinct from file-install
status. Existing Piper and ASR detail activities retain catalog downloads,
imports, validated installation, selection and deletion ownership; the hub
routes to them by model ID. Runtime paths, native engines, settings and data
formats are unchanged.

### Hachimi2 offline subtitle translation — experimental stage

The runtime/model hub registers Hachimi2-30-QT INT8 (zh → vi) by immutable model ID
and revision. It downloads graph files, compact vocabulary, SentencePiece models,
traditional-to-simplified convention, and license independently from the Base.
Each file is checked against the author's published SHA-256 before atomic install;
selection filters installed models and compatible runtime packs. Titles/comments
continue using the saved online provider; subtitle/TTS consumers use the selected
subtitle provider and a distinct raw translation cache profile. No online fallback
or source truncation on local failures.

The only application runtime for offline TTS, ASR, VAD and translation is the
shared Sherpa 2.0.4 JNI, ONNX Runtime 1.28.2 and SentencePiece 0.2.1 pack.
The Base bundles neither model weights nor the native runtime. Full APK CI
generates the trusted SHA-256 manifest and separate ARM64 runtime ZIP; import the
matching ZIP via Runtime and model → Runtime → ONNX Runtime chung. The loader
uses the existing MPV C++ library and verifies the entire native pack before
loading. A failed native load requires a process restart; there is no static
fallback. Compatible Build 178/179 packs remain accepted. Legacy static/CED/
Zipformer files are retained on disk for data preservation and rollback but are
not loaded or offered. SenseVoice is the sole local ASR model, with Silero VAD
unchanged; the explicit remote ASR API remains available.

The first adapter uses the compact 11,696-ID source/target vocabulary, model-specific
T2S normalization, encoder cross-KV, decoder past-KV and greedy generation (1 cue,
2 intra-op threads, 1 inter-op, sequential, no spinning, no CPU arena). It limits
input to 511 pieces + EOS and output to 256 tokens, rejects uncapped/truncated
results, checks cancellation between token runs, loads lazily, and releases idle
sessions after 45 s. These are initial tuning choices, not measured Pixel 4a
results. Model and cache storage remain independent of RAM residency.

Upstream model: https://huggingface.co/ngocdang83/Hachimi2-30-QT/tree/a66b21fc1e132265059f860e461b06882aa9ef35
(weights and tokenizer CC BY-SA 4.0). Reference graph contract:
https://huggingface.co/ngocdang83/Hachimi2-30-QT/blob/main/onnx/README.md.
The native build and its ABI, tokenizer/decoder parity against upstream outputs,
offline inference, MPV/Piper/ASR/VAD/PiP Android regression, thermal/RAM measurement
and signed APK verification remain required. Hirashiba is not registered yet.
