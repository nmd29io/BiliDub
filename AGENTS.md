# BiliDub development

- Keep the compact Base APK pipeline (tools/build-compact-base.sh) and existing signing workflow. No new dependencies without confirming build/resource packaging and APK size.
- Prefer Android SDK gesture detection, nested scrolling, ListView recycling, property animations; evaluate AndroidX/Material when the build supports their transitive AAR resources.
- Keep navigation animation presentation-only. Previews must not trigger network requests. Preserve cache scope/epoch, scroll position, and history revision guards.
- Keep the MPV surface/session, translation, subtitle resolver, playback and TTS service lifecycles independent of navigation and gesture transforms.
- Do not animate settings, list rows, or thumbnail loads. Do not add advanced gesture settings.
- Run native policy tests and the existing signed GitHub Actions build. Device checks must cover pull-to-refresh cancellation, nested scroll header, tab swipe cancellation, mini/full gestures, MPV rendering and audio, rotation, PiP and accessibility. Report unverified device behavior explicitly.

- Adaptive dubbing: one narration voice, never expire on cue boundaries, measured WAV duration, 10-ready-cue lookahead, 500 ms target, 1.30x TTS / 0.85x video bounds. Explicit seeks, track/provider changes and service closure invalidate old audio. Keep MPV user speed separate from its temporary correction. No selectable sync modes.
- Tests must cover slack, catch-up, dense speech, WAV parsing, rate changes, pause/resume/seek, EOF and provider failures before release. Never claim device timing without measuring it.

- Keep raw translations immutable. Display replacement and speech-only omissions are separate; compare the effective spoken text when applying rules, invalidate only affected cue audio, and never reset the active scheduler voice. Let in-flight translation finish and discard stale synthesized output if its spoken text changed. Preserve disk keys based on final spoken text.
- Shared player sheet must cover its bottom corners; freeze transcript updates while native selection is active. Seek feedback is side-specific and coalesces successful relative seeks.
