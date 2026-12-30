# GitHub Actions — BiliDub Base

CI builds the compact Android Base (package `io.nmd29.bilidub`), verifies pinned dependencies and packaging, and keeps native runtimes and voice models separate.

## Current release signing identity
The release certificate was rotated to a new PKCS12 key, alias `bilidub`, SHA-256:
`adee18c609d4c2145628ebc75c82845b1fbdb9da4cf9afafb69d5b74662c4bde`

APKs signed with the earlier certificate cannot be upgraded in place to this identity. Back up data before uninstalling the old app. Keep the new key for all future releases.

Configure these encrypted repository Actions secrets in an authenticated GitHub CLI session:
- `BILIDUB_KEYSTORE_B64`: base64 of the new PKCS12 file.
- `BILIDUB_KEYSTORE_PASSWORD`: password of the new PKCS12 file.

```bash
gh auth status
base64 -w0 BiliDub-release-new.p12 | gh secret set BILIDUB_KEYSTORE_B64 --repo nmd29io/BiliDub
gh secret set BILIDUB_KEYSTORE_PASSWORD --repo nmd29io/BiliDub
gh workflow run build-base.yml --repo nmd29io/BiliDub --ref main
```

The second `gh secret set` command prompts securely for the password. Never commit the key, its base64 encoding, or its password. CI verifies the expected signer before publishing. If signing secrets are missing, the release build fails rather than offering an unsigned APK as an installable update. CI uploads separate APK and source artifacts: `BiliDub-X.Y.Z-APK` (signed Base APK only) and `BiliDub-X.Y.Z-source` (exact source ZIP only). Only an explicit version tag triggers the release job; ordinary main pushes and dispatches upload artifacts without a GitHub Release. The release job downloads both by name, verifies their SHA-256 hashes, then publishes the APK, source ZIP and checksums without overwriting an existing version.

## Build
Canonical [workflow](.github/workflows/build-base.yml) uses JDK 17, Gradle 8.13, AGP 8.13.2, SDK 36 and SDK 34 tools. [Compact script](tools/build-compact-base.sh) stages pinned Sherpa/eSpeak inputs, runs Gradle/R8 and verifies JNI, packaging and signature. Version is in Gradle; MPV, Sherpa and voice model packages stay separate. Media3 Session is retained for system controls, without ExoPlayer. Review branches build without publishing. Markdown-only pushes: no dispatch, version bump, tag or release.


## Fast code verification before APK packaging
Pushes to `feature/unified-model-manager` trigger [BiliDub code verification](.github/workflows/verify-packages.yml); the full APK job is skipped unless explicitly requested with the build marker. This runs reusable JVM policy tests, ASR/VAD and cache regressions, module/native UI audits, JavaScript handoff tests, and the existing Gradle compile-only path. It does not generate or sign an APK, compile the native shared pack, or verify Android device playback. Continue editing after a successful code check; use a versioned full build only when a test APK is needed.

On the integration branch, explicitly dispatch `build-base.yml` or, only with build approval, put `[build-apk]` in the head commit message for a full build. Full builds now always generate the shared ONNX pack and embedded verification manifest, with the runtime ZIP uploaded as a separate artifact. The pinned static AAR is still used solely for extracting compatible JVM wrapper classes and comparing the upstream JNI ABI during build, not as an application runtime.
