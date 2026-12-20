# BiliDub development

- Keep the compact Base APK pipeline (tools/build-compact-base.sh) and existing signing workflow. No new dependencies without confirming build/resource packaging and APK size.
- Prefer Android SDK gesture detection, nested scrolling, ListView recycling, property animations; evaluate AndroidX/Material when the build supports their transitive AAR resources.
- Keep navigation animation presentation-only. Previews must not trigger network requests. Preserve cache scope/epoch, scroll position, and history revision guards.
- Keep the MPV surface/session, translation, subtitle resolver, playback and TTS service lifecycles independent of navigation and gesture transforms.
- Do not animate settings, list rows, or thumbnail loads. Do not add advanced gesture settings.
- Run native policy tests and the existing signed GitHub Actions build. Device checks must cover pull-to-refresh cancellation, nested scroll header, tab swipe cancellation, mini/full gestures, MPV rendering and audio, rotation, PiP and accessibility. Report unverified device behavior explicitly.
