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
