# Hachimi2 / shared ONNX runtime checkpoint

- Branch: `feature/unified-model-manager`. Local base `2ca198e` (ML Kit revert).
  Verified remote head before/through work: `c08f2311a8d9d35f6a645594b3140e502be7a544`
  (same intended revert, retains branch CI trigger). Direct git fetch was blocked
  by the environment TLS certificate chain; reconcile remote history with a fresh
  checkout/cherry-pick rather than force-pushing.
- Scope: Hachimi2 INT8 first, installed translation model registry in subtitle
  selector, separate model/runtime packages. No ML Kit, Hirashiba, MPV binary,
  user-data format or signing change; no build number change in this checkpoint.
- Source implemented: verified Hachimi2 catalog/download/remove, registry,
  subtitle adapter and isolated cache, model-specific T2S and JNI greedy decoder,
  optional shared runtime installer/loader/build scripts, model hub and memory/
  storage UI. Shared runtime uses existing MPV C++ library, no dual ONNX regime.
- Local evidence: independent JVM API/STV/context/network and offline-provider
  test, HachimiTextTest, existing independent policy JVM suite, Java parse,
  native-UI/module/static audits, SQLite/history checks, shell syntax.
- **Not verified:** optional runtime build (no local Android NDK/CMake toolchain),
  actual model output/tokenizer parity, ELF/linker/library compatibility, Android
  full compile/signing, device inference, RAM/CPU/thermal behavior, real playback
  regression and APK size. Optional runtime must not be published as stable.
- Next: reconcile remote head, obtain explicit push/build approval, bump version
  for actual functional build. Dispatch BiliDub Base with `shared_ort=true`;
  verify build/readelf ABI and APK signed identity, use separate runtime artifact
  (not embedded). Import the matching runtime ZIP, download Hachimi2, restart
  process, test zh input with airplane mode, long files, cancellation/seek,
  switching back to existing providers, and MPV/Piper/ASR/VAD/PiP. Compare
  upstream greedy outputs and collect PSS/latency/CPU on Pixel 4a. Only then
  consider stable release or automatic runtime downloading.

## Follow-up verification
- Remote branch remains c08f2311a8d9d35f6a645594b3140e502be7a544; local implementation checkpoint 102a8eb.
- Verified upstream Sherpa shared AAR release metadata and its Android aarch64 CMake dependency: ORT 1.28.2; pinned the exact AAR SHA and official Android distribution SHA. CI now uses headers from that distribution rather than downloading the entire ORT repository.
- C++17 syntax and warning-as-error verification passed for bridge.cpp with actual ONNX Runtime 1.28.2 commit headers, SentencePiece 0.2.1 commit header and OpenJDK 21 JNI headers. Synthetic ZIP extraction passed for root and wrapped header directories.
- Still requires NDK link, device inference, signed APK and regression tests. No claim of native runtime or CPU/RAM measurements.

## Build 179 consolidation
- Base remote: db2c89df65515f47495546469999823c070d6609. User approved branch push and Build 179 only.
- See docs/releases/v0.13.39.md for staged scope, local evidence, compatibility and remaining device checks. Build 178 Hachimi2 test on Pixel 4a succeeded; user reported BadTokenException in UI.

## Shared runtime only / code-only CI checkpoint (Build 179 base)
- Base: local `4aaffa8`, verified remote `3fdbf651c91739be432139970e263edaaf251bf1`, branch `feature/unified-model-manager`.
- Approved: retire static Sherpa, CED and Zipformer; keep one verified shared ONNX native pack, MPV, SenseVoice, Silero VAD, explicit remote ASR API, selected-language settings and existing user data. The old model/runtime files are preserved on disk (no automatic file deletion); they are no longer available in the registry or inference path. Old cache identities remain isolated; no data/cache format changed. No new Rich Transcription processing.
- The branch's next push will run code verification (JVM, source audits, compile-only Gradle), not the signed APK workflow. Full build requires explicit dispatch and its trusted runtime manifest; native runtime/MPV binary sources unchanged. Gradle version and signing untouched.
- Local regression evidence: 25 JVM test programs, explicit history restoration test, 7 JS handoff tests, Java syntax parse of 227 source files, module/native UI/static regression and SQLite tests all passed. Workflow YAML parses; shell syntax/diff whitespace checks pass.
- Pending: remote compile-only CI not run (no push approval); no full Android compilation, APK packaging/signing or Pixel 4a runtime/playback test in this checkpoint. Before distributing, bump version and verify full signed build, native pack compatibility, and on-device upgrade, TTS/ASR/VAD/translation, pause/seek/PiP and UI. Roll back through the prior Build 179 source checkpoint if necessary, without deleting installed model/cache data.

## Direct model/settings menus checkpoint
- Based on local shared-runtime checkpoint `ff99e69`, remote remains `3fdbf651c91739be432139970e263edaaf251bf1`. Approved scope: avoid intermediate model pages and fullscreen form transitions in the supplied screenshots.
- Piper/ASR model operations now reuse host-owned controllers and open their existing menus, import/sample sheets and download/confirmation dialogs directly from Runtime and model. Removed the two internal Activity declarations and duplicate model lists. Keep file picker request codes/URI state, model action and cancellation behavior, ASR language/source/VAD, and runtime guards. Custom API and text-rule editors use in-place native dialogs; API placeholder and floating label are separate. No change to model files, data formats, runtime binaries, playback, Gradle version or signing.
- Local evidence: 25 JVM programs, history restore, 7 JS handoff tests, Java syntax parse (227 sources), module/native UI/static and SQLite checks passed. Remote compile-only CI, keyboard/IME layout, picker lifecycle, dialog interactions, device regressions and full APK still unverified. No push or build authorized for this checkpoint.

## Global editable input component checkpoint
- Base local `a7be80a`; verified remote remains `3fdbf651c91739be432139970e263edaaf251bf1`. Consolidated all editable native text construction into `UiStyle.input` / `UiStyle.outlinedInput`, including search, preview, source editing, API, dictionary and settings forms. Material TextInputLayout owns the floating label and placeholder; never set a second child hint. ASR and translation share the outlined factory, common errors route through layout when present, and text/hint/focus/disabled/stroke/cursor colors rebind through the existing palette path. Keep compact search shapes and native keyboard/selection behavior. No changes to saved values, model/runtime files or playback.
- Local checks: 25 JVM programs, history restoration, 7 JS tests, Java parsing (227 sources), resource XML parsing, module/native UI/static/SQLite audits passed. New source guard rejects input constructors outside UiStyle. Actual Android compilation, IME and visual checks in light/dark/AMOLED and large font/landscape require code CI and device verification. No push/build performed.

## Build 180 review checkpoint
- See docs/releases/v0.13.40.md. User approved branch push and build 180; discarded uncommitted Rich Transcription prototype, no event/emotion processing. Version 0.13.40 (180); ordinary pushes still code-only, explicitly approved [build-apk] commit triggers full signed build.
- Local regressions passed; actual device behavior and signed CI remain release gates. Keep APK, source and shared runtime independent.

## Build 180 CI and footprint optimization — local checkpoint
- Remote base `52b37650f07bd2f7fcf24f52b49c840b1e17e6a2`, branch `feature/unified-model-manager`, tree `6f37095bae2fbe007db322a8ec54b8c33f620f5b`. TLS prevented a normal clone; the local snapshot was reconstructed from authenticated repository blobs and verified against the complete remote tree (724 files). Local history is not remote history; apply the checkpoint patch onto the matching remote commit, not by pushing the reconstructed repository.
- Build 180: Base #190 and package verification #5 both triggered on the same branch push. Both failed the Java compile at `UiStyle.java` (wrong Material `colorError` attribute); no new signed APK. Last successful Build 179 APK: 3,824,316 bytes (compressed DEX 1,732,089). See `docs/releases/build-180-optimization.md` for scope and gates.
- Implemented locally: correct attribute; one exclusive verify/build workflow, one release APK assembly, stable signing and separate APK/source/runtime artifacts; Android platform MediaSession projection (no Media3 player/session dependency), preserve MPV single clock; exact-hash native cache and JNI-boundary checks, conservative shrink rules, dependency audit, retired CED asset removal, 221 icon entries backed by 178 byte-identical unique SVGs, shared model download dialog and pure transcript offset policy.
- Verified locally: 26 independent JVM test programs, 7 JS tests, Java 17 syntax parse (229 files), module/native UI audits, full static regression, SQLite/history restoration, icon equivalence, native cache tampering tests, CI-mode tests, shell syntax, YAML and diff whitespace. No Android SDK/Gradle; full Android compile, Robolectric platform-session test, R8 and APK packaging/signing, actual cache hit, APK size/time measurements and Pixel 4a regression remain required. Keep native wrappers and Kotlin dependencies where required; no broad player UI rewrite without device evidence.
- Approved optimization scope only, **no push, merge, release or new tag**. Package/signature/version untouched. Apply only after rechecking HEAD, then obtain approval for one signed branch CI build. Bump version for a functional release when approved. Check upgrade without uninstall, notifications/headset/lock screen/PiP/background/seek, model/runtime import & existing cached data, translation/Piper/Sherpa/VAD, icon packs and transcript/gesture behavior. Roll back by reverting optimization commits on the actual remote branch, not deleting user files or resetting history.

## Runtime overhead follow-up (local, same Build 180 base)
- Rechecked GitHub `feature/unified-model-manager`: still `52b37650f07bd2f7fcf24f52b49c840b1e17e6a2`. Continue from verified local checkpoint `c121687`; no external writes.
- Network: reuse transport-local idle TLS connections for X, Bilibili history and ASR HTTP Range, with a fresh dispatcher per operation so cancelling an old source cannot cancel another. Keep exactly the prior URL/credential boundaries, timeouts, redirects, range validation and injected X client behavior. No protocol, query or user-data changes. Add concurrent scope isolation and redaction parity tests to existing full CI network test.
- RAM/CPU: thumbnail cache trims decoded references (half of the 8 MiB limit for moderate UI/background/low-memory events, all for critical/low-memory), never recycles visible bitmaps or invalidates disk/epoch. Two thumbnail workers retain the existing bounded queue and expire after 30 seconds idle. Reuse UI renderer for one configuration, formatter, displayed seconds/rate and static glyph keys/tint; skip unchanged sheet headings and accessibility/tint/visibility writes. Preserve 250 ms MPV sampling, scheduler, subtitle/ASR/TTS behavior, custom themes and gesture/selection invariants. Consolidate error redaction with precompiled identical rules. Invoke debug regression and release assembly in one Gradle command; separate variants and all gates remain.
- Local evidence: 26 independent JVM regressions, clock output parity across over 8,700 boundary/random inputs, 7 JS, Java 17 parse 230 files including new/updated tests, module/native UI/static and SQLite/history/cache/icon/CI tests pass. Actual Android compilation, signed R8, scope concurrency and log parity tests using real pinned OkHttp/Android classpath, PSS, frame allocations, battery, network request/handshake counts, CI wall time and on-device regression are pending. Cache trim bounds are policy limits, not measured PSS. No further deletion of libraries, model/cache data, or deep PlayerOverlay rewrite without verified evidence; no push, merge or release.

## Build 181 review authorization
- User approved one signed review CI build on `feature/unified-model-manager` only, based on verified remote `52b37650f07bd2f7fcf24f52b49c840b1e17e6a2` and the complete two-stage optimization checkpoint. Bump to 0.13.41/181 and use `[build-apk]` once; no main merge, tag, publication or automatic retry. See `docs/releases/v0.13.41.md`.

- Startup safety gate: removed pre-existing automatic legacy video-range deletion and two obsolete preference removals; retain those files/values on upgrade, with existing MPV behavior, cache quotas and migrations preserved.

## Build 181 CI result and approved retry
- Remote feature branch confirmed at `6746edf778ffe6e3444c6267e8e95473b4782127` (tree `fd49f8f884f0041e496ab12f3338c83c2cb92b42`). Authorized single push produced exactly one workflow, BiliDub CI #191, run `52835500990`; no release job executed.
- All independent JVM, static/module/UI/storage/integrity, native pack and specialized network/ASR/TTS/translation/catalog/playback tests passed, including pooled-request cancellation and redaction parity. Gradle release dependency graph and debug Java compile passed. Failed at Robolectric `PlatformMediaSessionTest`: `MediaController.getMetadata()` returned null because its shadow has independently stored state, not MediaSession IPC delivery. No signed APK, so R8 output, package identity, APK bytes and device behavior remain unverified.
- Test-only retry: preserve production platform session; custom test-only MediaSession shadow records actual published metadata/state and installed main-loop callback, retains transport, clear, live/seek and state assertions, adds metadata ID/artist and active state checks. No fake expected values injected into controller, no skip. Java syntax and static regression pass; actual Gradle test pending. User approved one further feature-branch signed CI run only. Keep version 181; no main merge, tag, release or subsequent retry without approval.

## VietTiny-TTS optional model — local checkpoint
- Verified source base matches remote f6926fe99437758e3a3f72394334bfaf32acd70b (Build 181 v0.13.41, Base #192 passed, signed APK 3,379,900 bytes). Local snapshot tree 13ba32a94afe04b214af4ffdf48a5b4f2c6bc15a; apply patch to actual remote history, never push reconstructed history.
- User requested VietTiny integration only. Implemented pinned optional ~7.1 MB pack, Java bilingual dictionary adapter, 24 voices, model hub download/remove/verify, shared Sherpa TTS worker, preview/narration, isolated cache and storage accounting. No application identity, version, native runtime, existing data or player changes. No push/build/release authorized.
- Local tests passed; Android/device/native inference, exact remote token download and G2P parity remain unverified. Details and rollback/device gates in docs/releases/viettiny-integration.md.

## VietTiny official QuickJS follow-up
- User approved QuickJS. Replaced handwritten G2P with exact d52da44 upstream web/g2p.js and actual letters.onnx via shared ORT 1.28.2 C API. Exact token hash corrected after actual HF download. MPV/Sherpa/Piper and ViSpeech unchanged; optional independent QuickJS ZIP, model 7,794,297 bytes, no new native binary in Base APK. Details in docs/releases/viettiny-integration.md.
- Host QuickJS JNI + real Sherpa 2.0.4 waveform tests passed; Android NDK/Gradle, signed packaging and Pixel 4a playback still unverified. No version bump, push, build or release authorized. Apply full final patch to real base f6926fe, not synthetic local history.

## Build 182 authorization
- User approved Build 182 (0.13.42) only. Remote head verified f6926fe99437758e3a3f72394334bfaf32acd70b, exact base tree 13ba32a94afe04b214af4ffdf48a5b4f2c6bc15a. Apply VietTiny official QuickJS checkpoint as a single fast-forward with [build-apk]; no main merge, tag, or release. Host regression evidence already recorded; signed CI and device verification remain pending.

## Build 182 CI success — local evidence
- Authorized fast-forward on feature/unified-model-manager: remote commit 0e01c0b55660e9449407bdefaa7b12f7cd4b2ddb, tree 300f1e7aa1b73694d0942c8f1bd4ab548350f90c. BiliDub CI #193 (run 53004460919) succeeded; exactly one build, release job skipped.
- Signed APK 3,417,126 bytes, package io.nmd29.bilidub, versionCode 182, versionName 0.13.42; expected existing signing SHA-256 verified. Native QuickJS/letters JNI arm64 826,016 bytes, separate ZIP artifact. All packaging, R8, host JNI and regression gates passed.
- Artifacts: APK 18346078277, VietTiny QuickJS 18346272431, shared ORT 18346332302, source 18347045112. Android device and subjective speech/latency tests still pending. No main merge, tag, or release. This post-CI evidence is local only; no further remote push authorized.


## RAM optimization — local checkpoint
- Active branch feature/unified-model-manager, actual remote base 0e01c0b55660e9449407bdefaa7b12f7cd4b2ddb (Build 182, CI #193 passed). User approved scoped RAM optimization, reuse of UI components. Local synthetic history must never be pushed.
- Implemented demand-based native residency, ASR worker cleanup, idle-based TTS/MT session trim, RAM-tiered MPV packet caps and diagnostics in existing log UI; no model/runtime or user-file deletion. See docs/releases/build-182-ram-optimization.md for evidence, limits, rollback and device validation.
- Local tests pass; no version bump, Android CI or device measurements. Ask before push/build; no main merge or release.


## Thumbnail UI correction — local checkpoint
- User approved continuous watched track and optional progress styles; reuse thumbnail/appearance components. Added on top of RAM checkpoint 472ed0b; remote base remains Build 182 0e01c0b. Source changes confined to existing shared UI and appearance profile.
- See docs/releases/build-182-thumbnail-ui.md; local appearance migration, static UI/module and syntax checks passed. Physical device/Android CI pending. No new build or push authorized.


## Gesture spring refactor — local checkpoint
- User approved presentation-only spring, raw VelocityTracker release, elastic bounds and immediate touch interruption. Remote remains Build 182 0e01c0b. Existing gesture thresholds, floating mini fling policy, relative seek, playback, native sheets/pager/refresh and all runtime/data remain unchanged.
- Shared NativeMotion.Spring/TouchVelocity, GesturePolicy geometry, PlayerOverlay custom drag channels. Reuse dynamicanimation 1.1.0 already transitive via Material 1.13.0; no new resolved dependency expected. See docs/releases/build-182-gesture-spring.md.
- Local 29 JVM programs, single-activity source checks, module/native UI audits and Java parse passed. Real Android compile/signing, APK bytes, gesture frame pacing and Pixel 4a test remain pending. No version bump, push, build, merge or release authorized. Apply combined patch to actual remote base, never push synthetic local history.


## Separated subtitle badge styles — local checkpoint
- User approved the 2x2 square/round × ring/pie demo. Based on local spring checkpoint 4c02e55, verified remote remains Build 182 0e01c0b. Shared SubtitleBadge/PlayerIconButton and appearance profile only; no fetching, runtime, package, signature or playback changes.
- Default round/pie; previous numeric/icon-only mode migrates to pie, chosen ring/pie preserved. One matching outline for perimeter and pie; no duplicated renderer. See build-182-thumbnail-ui.md follow-up. Profile JVM test, 83 static checks, module/native UI audits, Java parse pass. Actual Android build/Canvas/device verification pending. No push/merge/release authorized.


## Global palette and search UI correction — local checkpoint
- User reported inconsistent purple buttons under the chosen orange palette, filled search back/delete actions and absent clear X on Build 182. Approved global application of the existing appearance palette. Base remote verified unchanged 0e01c0b; local badge checkpoint 100b808.
- Use existing UiStyle/UiAppearance and PlayerIconButton; route app-created MaterialButton, MaterialSwitch and MaterialCheckBox through shared palette factories. Apply palette on creation, changes and retained/recycled view attachment. Shared clearable native input used by explore, history, transcript, settings and filters; keep navigation/cache/search history and IME semantics. No runtime, data, application identity, signature or build version changes.
- Local 29 JVM programs, appearance profile test, 84 static regressions, module/native UI, all 231-source Java parse and resource XML checks passed. Actual Material/Android type compile and rendering in all themes require Android CI/device; see docs/releases/build-182-palette-search.md. No push, build, merge or release authorized.


## Build 183 authorization
- User requested signed APK. Remote feature branch verified unchanged at Build 182 0e01c0b55660e9449407bdefaa7b12f7cd4b2ddb; exact base tree 300f1e7aa1b73694d0942c8f1bd4ab548350f90c. All approved RAM, thumbnail/badge, spring and palette/search checkpoints consolidated as above. Version 0.13.43, code 183.
- Single fast-forward on feature/unified-model-manager with [build-apk], no separate manual dispatch or tag/release/main merge. Keep CI full signing/test gates; device verification pending.

## Build 183 follow-up — player palette, floating inertia, list metadata
- Verified feature/unified-model-manager remote 2c1e1a96a81f732526173e58637b22ccf14ae42d (Build 183, CI #194 success); local synthetic base b768472 has exact tree cff8d347999654e057161c545ecf6f723270445f.
- Applied existing accent roles to player actions, speed/quality and preview; keep inactive/crossed semantics, white playback time/captions and neutral share matching social controls. In-app floating dock projects release velocity within bounds and settles via separate existing NativeMotion.Spring axes; actual drag thresholds still own hide/dismiss.
- Preserve publication timestamp in PlatformSnapshot's optional trailing field (legacy rows still decoded); compact Bilibili list view counts K/M/B and place views/date before truncated author; old rows that never stored timestamps require ordinary refresh. No extra fetch, package, native runtime, playback or signing changes.
- Local 27 PASS JVM checks, 85 source regression checks, module/native UI audit, 231 application and 95 test Java source parses passed. Added PlatformSnapshotTest CI roundtrip, popular timestamp and count fixtures; full Android/CI and real-device checks still pending. No version bump/push/build/merge/release authorized for this follow-up.

## Build 183 follow-up — Runtime/model theme, native icon controls, focused previews
- Scope approved: fix theme mismatch across Runtime/model and icon-only playback speed, quality, Pinyin; replace full-screen preview with focused per-option component samples. Remote base Build 183 remains 2c1e1a96a81f732526173e58637b22ccf14ae42d (CI #194); prior local checkpoint 6acf1b4 remains included.
- Correct shared Material theme resolution and surface contrast without rewriting stored palettes; retain/rebind Runtime manager theme including status/navigation bars. Keep installed models, runtimes, active tasks and app identity unchanged.
- Native MaterialButton icon/text renders one glyph, retains the real value and accessibility; bundled vector fallbacks. Local candidate preview contexts use the real components and do not change active settings until selection/apply. No full app/player preview or extra network/session work. Presets use only compact palette/icon samples. Existing pre-drawn off glyphs have fixed slash geometry, and stroke width applies only to stroked artwork.
- Local static regression (85 checks), 27 JVM policies + appearance profile, icon assets, native UI/module audits and Java parse passed. Added AppearanceControlsTest to the existing unit-test command (resource-aware Robolectric) for all nine button modes and light/dark/legacy card contrast. Android compilation, Robolectric run and device rendering remain pending; no Android SDK locally. No version change, push, build, merge or release authorized.

## Build 183 follow-up — actual Bilibili following channels
- Remote feature/unified-model-manager verified unchanged at 2c1e1a96a81f732526173e58637b22ccf14ae42d; prior local checkpoints 6acf1b4 and 6fcc182 preserved. User reports missing channels in Theo dõi.
- Prior author strip only inferred up to 50 channels from dynamic video results. Added an on-demand Kênh picker using the existing PlatformVideoPanel/StreamList, Material sheet and shared avatar rendering. Own authenticated UID only, HTTPS /x/relation/followings, 50 records per request (bounded to 10,000), dedupe by channel UID, cancellation and account/epoch fences. Keep recent-filter strip and existing channel video list; show selected channel up front. No background roster download, no title/ASR/history work for account rows, no private roster persisted on disk. Existing playback/runtime/cache/signing/data unchanged.
- Added BiliCommunity request/parse fixtures (silent channels, duplicates, invalid IDs, pagination, empty and mismatched/error responses) to existing CI test; full fixture/Android compile and real signed-in API/UI test pending due to missing Android/OkHttp build classpath locally. 86 static and 27 JVM policy checks, native UI/module and icon audits and Java syntax parse passed. No push, build, merge or release authorized.

## Build 183 follow-up — miniplayer on stream failure / expiry
- Remote feature/unified-model-manager verified unchanged at 2c1e1a96a81f732526173e58637b22ccf14ae42d. Prior local fixes through 4c11baf preserved. User reports that expired/failed streams switch mini presentation and lose animation.
- Initialize the existing floating-mini preference at opening; share bar/floating bounds, edge handle, touch/velocity and spring settling across resolver, connected and failed UI. Preserve the rendered pose across resolver handoff. Failure does not force expansion or reset motion; mini transport exposes a retry action and disables stale seek. Explicit same-video retry carries the current minimized/expanded state, dock, hidden state, scale and portrait hint, through the existing validated open policy (new videos unchanged). Queue terminal error UI notification before asynchronous service teardown; retain only local/recovery actions after the listener detaches.
- Regression: 87 static groups, 27 JVM policies, native UI and exact module dependency audits, all 328 Java source syntax parses and diff checks passed. Android type compile, APK signing and device tests (resolver/MPV failure, retry, both mini styles, in-flight drag, portrait and PiP) remain pending; no SDK locally. No version bump, runtime, package, signing or persisted-user-data change; no push/build/merge/release authorized.

## Build 183 follow-up — Bilibili following and video-card views
- Remote feature/unified-model-manager verified unchanged at 2c1e1a96a81f732526173e58637b22ccf14ae42d; all previous local checkpoints through 167b2f7 retained. User asked about missing following view counts and abbreviated video card counts.
- Decode numeric and abbreviated dynamic archive stat.play (万/萬, 亿/億) through the shared BiliFeed count parser. Reuse the existing K/M/B compact label across video cards; exact numeric counts are preserved, upstream display strings yield approximate counts. Include saved/library cnt_info.play or available stat/play; missing/invalid counts stay unknown rather than zero. No extra request, cache schema, user data, sign/package, playback/runtime or app version changes. Previously cached rows with unknown counts require ordinary refresh.
- 88 source regression groups, 27 isolated parser/format cases on JVM, all 328 Java source syntax parses, exact module/native UI audit and diff checks passed. Added real following JSON, snapshot roundtrip, unknown data and saved metadata fixtures to existing CI suite; full JSON/HTTP classpath, Android compile, actual account feed and device UI remain unverified locally. No push, build, merge or release authorized.

## Build 183 follow-up — intrinsic thumbnails and portrait metadata
- Remote feature/unified-model-manager verified unchanged at 2c1e1a96a81f732526173e58637b22ccf14ae42d; local checkpoints through ddc79fd retained. Approved UI: keep List/Large/Grid and their widths, columns and order; only size thumbnail height to its actual drawable ratio. Keep List metadata beside the thumbnail; move all existing title, translation action and metadata onto portrait thumbnails in Large/Grid only. Landscape and square metadata remain outside.
- Reuse VideoRows.Card, AspectCover, ThumbnailStatus and progress. FIT_CENTER and exact intrinsic frame bounds avoid UI zoom/crop/letterboxing; retain 16:9 placeholder until a drawable is available, restore metadata when loaded images change or a recycled card clears. Account avatars retain square layout. No duplicated metadata/renderer, masonry or new preferences/network/cache/runtime changes. Black stripes already embedded in source pixels remain intact (no automatic content crop).
- 90 static regression groups, JVM VideoLayoutTest (portrait/landscape/square/wide/null/aspect and logical scroll), all 328 Java syntax parses, native UI/module audit and diff checks passed. Added portrait/landscape recycling geometry test to existing CI AppearanceControlsTest. Android compilation/Robolectric and actual device layout/scroll/color still pending locally; no SDK. No push, build, merge or release authorized.

## Build 183 follow-up — inline view count glyph and portrait viewport spring
- Remote feature/unified-model-manager verified unchanged at 2c1e1a96a81f732526173e58637b22ccf14ae42d; local checkpoints through 31b0836 retained. User requests replacing the view-count wording with a preceding icon and animating portrait viewport collapse/expansion.
- Shared VideoRows metadata uses the existing play glyph (current icon pack with bundled fallback), compact count and matching text tint for List/Large/Grid, including portrait overlays. Unknown values stay omitted; original accessibility wording and metadata/date ordering remain; recycled cards clear old spans. No additional API, data or layout mode.
- Portrait content drag and release use one existing interruptible spring channel, pixel-space height and release velocity; video viewport, content boundary and inline rail move together. Keep original gesture thresholds, aspect-fit video, overscroll resistance, system animation preference and touch interruption; clear spring override on incompatible presentation changes. No MPV, runtime, application identity, signing, user data or version changes.
- 91 static regression groups, full local JVM policy script, 328 Java syntax parses, module/native UI audits and diff checks passed. Added targeted existing Robolectric suite coverage for count glyph accessibility and recycled cards, and JVM portrait target tests. Android SDK compilation, Robolectric and device animation/surface behavior remain pending; no push, build, merge or release authorized.

## Build 184 — X recommendations and consolidated UI
- Approved: push the accumulated local checkpoints and build signed APK on feature/unified-model-manager only, no main merge, tag or release. Exact remote base Build 183 2c1e1a96a81f732526173e58637b22ccf14ae42d. Synthetic local baseline tree verified identical to GitHub.
- X related videos use the actual read-only ImmersiveMedia GraphQL operation, post/handle seed, the existing session/transport, native video filtering and opaque cursor. Source references: THEYAKUZI/x-related-video-feed src/xapi.js and rohit267/reels-for-x reel.js (MIT); response variants based on their timeline handling and Vibe Scroll's public source. Lazy operation lookup is first-party-only and cached; the historical fallback may be stale. Stop on rate limits, no automatic denial retry or unrelated feed substitution. No X-related disk cache or private video support.
- Consolidate all local changes since the prior remote build (runtime/palette, previews, mini recovery/inertia, follow channels, compact counts, thumbnail ratio/overlay and portrait resize animation). Bump version once to 0.13.44 / 184. Preserve signing/package, player and runtime/model/user data.
- Local checks: 92 static groups, complete independent JVM policy script (29 outputs), Java syntax, module/native UI audits, CI mode and whitespace checks. New related request/response fixtures are part of existing CI gates. Full Android compile/signing, fixture execution with OkHttp/JSON, live X account response and device testing remain CI/device pending. Trigger one existing CI via [build-apk], separate APK/source artifacts.
