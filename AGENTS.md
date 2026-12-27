# BiliDub agent rules

Read only task-relevant source, symbols, docs and logs. Current code wins over historical reports.

## Workflow
- Implement only approved scope; reuse existing code and verified results. No unrelated refactors, dependencies or redundant builds.
- Keep tool output and reports concise; search before reading large files. Poll CI about every 60 seconds; inspect targeted failures.
- Read [README](README.md) for setup, [architecture](docs/ARCHITECTURE.md) for implementation, [CI/signing](GITHUB-ACTIONS.md) for builds, [ASR/X](docs/ASR-X.md) for source-specific work. Read changelog/release reports only when relevant.
- Push or publish only with user authorization.

## Invariants
- Preserve package, signing identity, user data, runtime/model compatibility and existing player, Piper/Sherpa/ONNX behavior unless explicitly approved. Check APK size for new dependencies.
- Keep playback/session/surface, subtitles, translation and TTS independent of navigation. UI previews never fetch; preserve cache scopes, epochs, scroll/history and gesture behavior.
- One narration voice; no cue-boundary expiry. Seek/provider/track changes and close invalidate stale audio. Separate user speed from temporary correction; preserve timing/buffer defaults.
- Raw translations immutable; display replacements and speech omissions separate. Invalidate only changed effective spoken text; preserve voice and disk keys. Let translation finish; discard stale synthesis.
- Preserve shared sheet corners, transcript UTF-16 selection, follow/revision freeze, timestamp seek and side-specific coalesced feedback. Keep legacy text-rule migrations idempotent and controls unique.
- For subtitle changes inspect reference source first; preserve CID/part/session checks, HTTPS/cookie boundaries and validated raw-track cache separation. No invented protocols or credential/signed-URL logs.

## Verification and release
- Run relevant JVM/JS/static tests, error/migration cases and compact signed CI for functional releases. Do not skip security, compatibility or signing gates.
- Scheduler changes: test slack/catch-up, dense speech, WAV, rate, pause/resume/seek, EOF and provider failures.
- Relevant device regressions: navigation/refresh, mini/full/rotation/PiP, accessibility, playback/audio/TTS, account/cache migration. Report unverified behavior; no unmeasured timing claims.
- Functional release only: bump Gradle version, verify signing/CI, separate APK and source artifacts; no release on failed gates.
- Record concise changelog and release evidence (base, changes, tests, risks, rollback) in docs/releases.
- Markdown-only changes: no code/version changes, build, tag or release. Keep docs nonduplicative and preserve license notices and historical evidence in Git.
