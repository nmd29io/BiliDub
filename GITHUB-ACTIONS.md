# GitHub Actions — BiliDub Base

CI builds the compact Android Base (package `io.nmd29.bilidub`), verifies pinned dependencies and packaging, and keeps native runtimes and voice models separate.

## Release signing identity from 0.12.10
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

The second `gh secret set` command prompts securely for the password. Never commit the key, its base64 encoding, or its password. CI verifies the expected signer before publishing and uploads an unsigned artifact without releasing if secrets are missing. The old 0.12.9 bootstrap APK is historical and is no longer a signing fallback for the new identity. Releases include signed APK, source ZIP and SHA-256 checksums and do not overwrite an existing version.
