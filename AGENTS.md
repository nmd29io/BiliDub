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
- One narration voice; no cue-boundary expiry. Seek/provider/track changes and close invalidate stale audio. Separate user speed from temporary correction; preserve timing/cache behavior (except approved device-specific MPV demuxer byte caps).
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

## Native UI contract (Build 158+)
- Java Views + AndroidX + Material 3 are the only UI implementation baseline. Use `UiDialogs.menu/sheet` (real Material BottomSheetDialog) for quick choices, and `UiDialogs.alert` (MaterialAlertDialogBuilder) for confirmations, warnings and inputs. Never simulate a bottom sheet with an AlertDialog window gravity.
- Persistent player panels use `PlayerSheetHost` with CoordinatorLayout and BottomSheetBehavior; do not write another drag/snap/interception engine. AppBarLayout owns the browse header, ViewPager2 + TabLayoutMediator owns horizontal pages, and SwipeRefreshLayout owns refresh. Keep committed-page data loads, cache-only previews, and session ownership independent.
- Use theme attributes/DynamicColors, Material widgets and drawable resources rather than hard-coded palettes, hand-painted generic controls or custom selection handles. Use native text selection and ActionMode; retain transcript freeze, UTF-16 selection and text-rule semantics. Retain AMOLED preference, exact existing glyph meanings and the app-specific separated subtitle cache badges (round or rounded-square).
- Exceptions: MPV surface/seek transport (fine-grained seek, hidden rail), floating/in-app mini, video resize/fullscreen/hold, subtitle cache status and player-specific motion remain app-specific. Do not migrate them to ExoPlayer/Media3 transport, Compose, or replace them with duplicate default controls. Existing system PiP/MediaSession, TTS/ASR, storage and signing are invariant.
- Removed legacy UI classes must never return (including renamed copies): PlayerDialogs, PlayerSheet, PullRefreshLayout, SwipePager, TabRail, NativeTabs, CollapsingHeaderLayout, BottomTabIcon, TranscriptWordPopup, WordSelection, PageSwipePolicy. The CI native-UI audit checks forbidden implementations and official component wiring; do not weaken or bypass it to fix a build. Add a new exception only after explicit approval with a regression test and reason.

- Do not restore the removed manual playback-mode selector or a synthetic TTS-only media clock. MPV is the single playback timeline; existing background audio/PiP and original/TTS volume controls are independent. Legacy saved mode values are ignored; migrate removed player UI actions without resetting other custom settings.
- Keep CC display and ASR processing separate: show the mic when original CC is unknown, confirmed missing, or ASR is explicitly selected. Unknown CC permits manual ASR only; automatic ASR requires confirmed absence. CC visibility never starts/stops recognition; ASR never runs alongside a selected native CC. Both player and transcript reflect source, loading and disabled state.

- Transcript sync is a text-only action driven by actual visible cue geometry, independent of follow mode and pause status; keep selection freeze, filter restoration, and the ASR marker offset. Protect the build 166/167 UI contract with the regression assertions.
- For a multi-DURL response, validate and order every segment against the CID total, give MPV explicit EDL lengths, and preserve the same offsets for ASR. Do not re-request a segmented source to resolve a timeline mismatch. Reject incomplete/contradictory segment metadata instead of assuming the first piece is the full video. Preserve independently verified nonsegmented identity recovery.

- A single progressive DURL with playurl duration matching CID may carry an advisory piece length; hand its URL to MPV for real duration verification. Never accept a genuinely short container or retry an identical progressive source on an MPV timeline mismatch. Sheet body must fit the visible viewport at every drag offset; silent transcript gaps may target the preceding cue without changing playback.

## Cross-account checkpoint and regression protocol
- GitHub is the shared source of truth across accounts and environments. Before editing, fetch remote refs, inspect branch/HEAD and working-tree status, read this section and relevant recent commits, release notes and checkpoint records. Never start from an old ZIP or chat snapshot when a newer remote exists.
- Preserve dirty work; do not blindly pull over it. Integrate remote changes with a clean branch or explicit conflict resolution. Never force-push, reset away work, revert another account's fix, or overwrite whole files from stale snapshots. Re-fetch and compare remote HEAD immediately before pushing; stop and reconcile if it moved.
- Keep one active integration branch per approved task. Record branch, base SHA, approved scope, pending items, changed files, test evidence and blockers in the checkpoint commit message or a concise HANDOFF.md. Use TASKS.md and REGRESSION.md if needed; do not duplicate existing release records. Mark implemented, CI-verified and device-verified separately.
- Commit small coherent checkpoints after each verified stage; push checkpoints only within user authorization. Before switching accounts, preserve unfinished changes on the authorized branch or explicitly report that they remain local. Never claim a checkpoint was pushed without a remote SHA.
- Before merging, compare against latest main and the active branch, review prior fixes in affected modules, run relevant regression tests and add a targeted assertion for each recurring bug where feasible. A successful build is not proof of device behavior.
- Current handoff priorities (2026-12-29; verify against source, not assumed fixed): disabled title translation and Pinyin colors; duplicate/misaligned icons and stable speed-control width; theme color consistency; watched and X thumbnail durations; exclusive Bilibili preview detection and accurate preview/full timeline. Preserve MPV, Sherpa ASR/TTS, signing and data. Do not merge or release until authorized and required checks pass.
