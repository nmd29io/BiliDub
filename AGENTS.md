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

- Transcript selection uses a single clickable TextView, UTF-16 word boundaries, one span and PopupWindow. Never allocate a View per word; freeze list revision/follow while selecting and resume on dismissal. Preserve timestamp seek and parent scroll interception.
- Merge legacy interjection filter and omissions once; migrate empty replacements to omissions. Keep disabled legacy rules recoverable without activating them. One newline-delimited omission list, no duplicate controls. Test migrations and exact/reverse rule editing.


- Before changing subtitle retrieval, inspect actual current BiliDub and reference source, preserve CID/part/session validation and HTTPS/cookie boundaries. Do not invent undocumented binary protocols or add a WebView to recover subtitles. Log safe endpoint/stage/status/error categories, never credentials or signed URLs. Keep raw subtitle cache separate from translation/TTS; cache only validated successful tracks and respect clear/limit/account boundaries.
- Every functional release requires a versioned docs/releases/vX.Y.Z.md report with base revision, source evidence, before/after pipeline, changed files/functions, tests, known risks, unverified device behavior and rollback instructions. GitHub Actions must pass required regressions and existing signature verification before publication.
