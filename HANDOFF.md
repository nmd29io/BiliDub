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
