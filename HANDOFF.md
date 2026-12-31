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
