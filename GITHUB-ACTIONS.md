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

The second `gh secret set` command prompts securely for the password. Never commit the key, its base64 encoding, or its password. CI verifies the expected signer before publishing. If signing secrets are missing, the release build fails rather than offering an unsigned APK as an installable update. CI uploads two independent artifacts: `BiliDub-X.Y.Z-APK` (signed Base APK only) and `BiliDub-X.Y.Z-source` (exact source ZIP only). The release job downloads both by name, verifies their SHA-256 hashes, then publishes the APK, source ZIP and checksums without overwriting an existing version.

## Build policy

The canonical workflow is [build-base.yml](.github/workflows/build-base.yml). It runs required JVM regression tests, builds with [build-compact-base.sh](tools/build-compact-base.sh), verifies packaging and signature, then publishes only after a successful signed build. Use `tools/fetch-build-deps.sh` for pinned dependencies; the Gradle file is the source of version/application ID. Native runtime/model packages stay separate.

Markdown-only pushes are ignored by the existing workflow. Do not manually dispatch it, create a tag or bump version for documentation maintenance.

## Gradle release builds

Use JDK 17, Gradle 8.13 and AGP 8.13.2. CI provisions Android 36 for compilation and retains Android 34 for compatibility checks. The existing build script stages pinned Sherpa classes, eSpeak license and arm64 helper in app/build/runtime before Gradle resolves Media3 and assembles the unsigned release. Run the script with the workflow environment before using the Gradle project directly. Release signing stays outside Gradle. Native cache keys include runner, NDK and phonemizer sources. CI always runs host JNI verification and validates downloaded files by digest. The review branch builds and signs without publishing.
