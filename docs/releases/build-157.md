# Build 157 · 0.13.17

Base: main 38c2265998c3469f8adb9756bbbc9614f2e26eeb (Build 156).
Scope: DURL/EDL timeline checks and bounded playurl retry, subtitle source/track switching, translation cache progress, shared player controls, following channel pagination, personal source selector, themed audio/TTS and subtitle menus, sheet drag header.

Verification: targeted JVM fixtures and static repository gates retained in CI; signed APK and exact source are independent CI artifacts. Local executor does not have Android SDK or javac; device regression (EDL seek and ASR continuity, source switch, theme, PiP and scrolling) remains unverified. No tag/release. Roll back by reverting this commit, preserving user data and package/signing identity.
