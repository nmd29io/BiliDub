# BiliDub development

Read first; then read only task-relevant source and docs. Current code is authoritative; historical reports are not specifications.

## Reading guide

- [README](README.md): user-facing features and setup.
- [Architecture](docs/ARCHITECTURE.md): modules, flows, cache scopes and constants.
- [CI/signing](GITHUB-ACTIONS.md): compact build, signature and workflow.
- [Changelog](CHANGELOG.md) / [release reports](docs/releases/): consult only as needed.

## Token-efficient workflow

- Read only task-relevant code, docs and logs; search for relevant symbols before opening large files. Avoid repeated repository-wide scans or rereading unchanged context.
- Reuse existing implementations, caches, fixtures and verified results when their inputs and scope still match. Do not rerun unrelated tests or skip required regression, security, compatibility or signing gates.
- Use concise tool output, progress updates and final reports. Summarize results rather than dumping full files or logs; inspect additional detail only when needed.
- While waiting for GitHub Actions, poll approximately every 60 seconds unless a failure or explicit user request warrants earlier inspection. Prefer workflow/job status and targeted log excerpts; fetch full logs only when necessary for diagnosis.
- Do not start redundant builds, retries, broad refactors or unrelated changes. Keep the approved scope and follow the verification and release requirements below.

## Invariants

- Prefer Android SDK gestures, nested scrolling, ListView recycling and native animators. Evaluate AndroidX/Material only after checking compact packaging and transitive resources. No new dependencies without checking APK size.
- Navigation animation is presentation-only; previews never fetch. Preserve cache scopes/epochs, scroll and history revisions. No settings/list/thumbnail animations or advanced gesture settings.
- Keep MPV surface/session, subtitle resolution, translation and TTS independent of navigation.
- One narration voice; never expire at cue boundaries. Seek, track/provider change or close invalidates stale audio. Keep user speed separate from temporary correction. Preserve timing constants and buffer unless requested; no selectable sync modes.
- Raw translations immutable; display replacements and speech-only omissions separate. Invalidate only cue audio whose effective spoken text changes; preserve active voice and final-spoken-text disk keys. Let translation finish; discard stale synthesis.
- Shared sheet covers bottom corners. Transcript selection uses one clickable TextView/span/PopupWindow, UTF-16 boundaries; freeze follow/revision until dismissal, preserve timestamp seek/scroll interception. Seek feedback is side-specific and coalesced.
- Migrate legacy interjections and empty replacements once; retain disabled terms without activating them. One omission list, no duplicate controls.
- For subtitle changes, inspect BiliDub and reference source first. Preserve CID/part/session checks, HTTPS/cookie boundaries; no invented binary protocols or WebView. Log safe stages/status/categories, no cookies/signed URLs. Cache only validated raw tracks, separately from translation/TTS, respecting clear/limit/account boundaries.

## Verification and release

- Functional changes: run applicable JVM/JS/static regressions and compact signed CI. Test error cases and migrations.
- Scheduler regression: slack, catch-up, dense speech, WAV parsing, rate, pause/resume/seek, EOF and provider failures.
- Device checks: refresh cancellation, nested header, tab-swipe cancellation, mini/full, rotation, PiP, accessibility, MPV/audio/TTS, account/cache migration. Disclose unverified behavior; no timing claims without measurement.
- Keep package/signature/runtime/model compatibility. Bump Gradle version for functional release only; verify CI, signing and actual release; no release if required gates fail.
- Functional release: short changelog and `docs/releases/vX.Y.Z.md` (base revision, relevant source evidence, before/after, files/functions, tests, risks, unverified device behavior, rollback).
- Markdown-only maintenance: no code/version edits, build, tag or APK release. Workflow ignores Markdown-only pushes.
- Keep docs concise and nonduplicative; update architecture when behavior changes. Retain license notices (including packaged assets) and historical evidence in Git.
