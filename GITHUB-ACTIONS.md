# GitHub Actions — BiliDub Base 0.12.9

This workflow uses the compact build, pins and verifies dependency hashes, and excludes native runtimes and voice models. The Android package remains io.nmd29.bilidub. A GitHub Actions build does not yet exist until a repository is created and this source is committed.

Configure these repository Actions secrets through a trusted authenticated GitHub session:
- BILIDUB_KEYSTORE_B64: base64 of the original signing PKCS12 file.
- BILIDUB_KEYSTORE_PASSWORD: its original password.

Never commit the signing key, password, or their base64 encoding. Version 0.12.9 includes a one-time locally signed bootstrap APK. CI independently builds Base and publishes it only if APK payload entries match and the prior signing certificate verifies. For later versions without a matching bootstrap, missing secrets mean CI uploads an unsigned artifact but will not publish a release. If a different signer is supplied, verification fails rather than publishing an incompatible APK. Releases include APK, source ZIP and SHA-256, and never overwrite an existing version. A public repository makes releases downloadable without login.

On an authenticated local terminal holding the original private key:
```sh
base64 -w0 /secure/path/bilidub.p12 | gh secret set BILIDUB_KEYSTORE_B64 --repo OWNER/BiliDub
gh secret set BILIDUB_KEYSTORE_PASSWORD --repo OWNER/BiliDub < /secure/path/password-file
```
Do not send these values in chat. After setting secrets, run the BiliDub Base workflow again or push a fresh version. Workflow release job uses GITHUB_TOKEN only for its own repository.
