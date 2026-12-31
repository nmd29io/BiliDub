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
Canonical [workflow](.github/workflows/build-base.yml) uses JDK 17, Gradle 8.13, AGP 8.13.2, SDK 36 and SDK 34 tools. [Compact script](tools/build-compact-base.sh) stages pinned Sherpa/eSpeak inputs, runs Gradle/R8 and verifies JNI, packaging and signature. Version is in Gradle; MPV, Sherpa and voice model packages stay separate. Android platform MediaSession projects system controls; MPV is the only playback engine. Review branches build without publishing. Markdown-only pushes: no dispatch, version bump, tag or release.


## One CI workflow, two exclusive modes
[build-base.yml](.github/workflows/build-base.yml) handles both verification and full APK builds. A normal integration push on `feature/unified-model-manager` (or the historical `review/v0.13.8-packages` branch) uses verify mode. The integration head commit marker `[build-apk]` selects build mode only with approval. Other existing build branches and version tags retain their build behavior. Markdown-only pushes do not build. Manual dispatch accepts `mode=verify` or `mode=build` (default: build).

Common gates run once: JVM policy, module/native UI, storage, icon, JS handoff, cache-integrity and mode checks, SDK/Gradle and pinned dependencies. Verify mode compiles release Java and runs platform MediaSession unit tests; it does not assemble, sign or build native runtime. Build mode preserves the complete standalone and app-class regression suite, runs the same platform session test, assembles release once, verifies package/version/native ABI, signs with the existing release identity, checks the signed DEX and matching embedded manifest, and uploads separate APK, source, shared runtime and optional VietTiny QuickJS artifacts. No release job runs unless a successful signed build is on an explicit version tag.

The shared runtime cache key includes the NDK and all pinned/native inputs. Cache hits are accepted only when the exact three native-library hashes and manifest match the existing preapproved signed compatibility manifest (`shared-ort-compat-178.json`); otherwise CI rebuilds with the original pinned ABI checks. Cache is saved only after successful signing and artifact export. A new native pack with different bytes is not reusable until its compatibility evidence is deliberately reviewed. The runtime ZIP remains separate.

The Gradle release dependency audit prints resolved modules and rejects Media3. The wrapper class-reference audit reports Kotlin/coroutines/atomicfu usage. R8 retains the native JNI bindings, reflection and active Sherpa API; conservative shrinking of unreachable app and retired wrapper classes requires signed APK/device regression before release.

VietTiny QuickJS: the full build compiles its arm64 JNI extension once from QuickJS-ng 0.19.0 release SHA and ORT 1.28.2 pinned headers, checks ELF/JNI and ZIP integrity, and runs a host JNI smoke test with the exact lexicon/letters/token files. Only the resulting SHA-256 manifest and unmodified frontend script enter the Base APK. The binary is exported independently; imports do not replace the shared runtime. Source downloads may be cached but their hashes are always rechecked. The normal release-tag publishing policy is unchanged; the optional runtime is a review artifact until separately approved for distribution.
