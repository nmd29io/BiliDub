# 0.12.1 — PlaybackSession / Single Activity review

Baseline: provided 0.12.0 compact sources. Version code 60. Android application ID remains `io.nmd29.bilidub`. No runtime, voice model, account, history or cache format migration.

## Responsibilities

- MainActivity: application root, navigation, single BrowsePanel, overlay mounting and lifecycle callbacks.
- PlayerOverlay: layout, gestures, Surface callbacks, UI events and immutable frame rendering; no native MPV command/property calls. Mini/full use the same SurfaceView. Mini sits above bottom navigation without resizing BrowsePanel. Underlying bottom content can be covered while mini is showing.
- PlaybackSession: application Context, native MPV handle, serialized worker, playback intent, seek/rate/volume, audio focus, quality switching/rollback, stream recovery, background policy, progress and media-session publication. Surface changes are generation-tracked and repeated identical size notifications ignored. Observer is weak; UI updates are coalesced.
- Stream I/O worker: API refresh after MPV fails, not in the native serial sampler. No CDN preflight.
- Transcript worker: query/filter and materialize transcript rows off the UI thread; UI binds snapshots. History executor: database reads/writes and account scope resolution.
- Playback/TTS retains the pre-existing narration scheduler. Native sampler still calls synchronous narration sync on its own worker; its latency is now logged. Further decoupling requires device evidence to validate cue timing.

The session is independent of Activity/View types, but lifetime is still scoped to the currently mounted player: Activity destruction closes the session. It is not yet a service-owned session that survives arbitrary Activity recreation/process death. Normal full/mini/PiP transitions retain the existing instance; Android may recreate the Surface itself.

## Stutter analysis

Previous code refreshed expired stream URLs synchronously on the MPV worker, repainted both player modes, resized the browse root on mini transitions, and filtered transcript rows on UI thread. They are plausible contributors, not proof of the periodic playback stall. The old 1 MiB per-request network bound and 15 s demux cache are retained pending measurements.

Open Settings → Nhật ký → Xem after reproduction. Play for 30–60 seconds with TTS off and on, noting the stutter time. Copy the `Perf ·` lines near it.

- cache waiting/ready + clock stalled with cache=true: likely data supply/buffering.
- drop delta / decoder delta rise with healthy cache: rendering/decoding load, check hwdec and avsync.
- Surface created/destroyed/attached/detached bursts: surface lifecycle intervention.
- MPV worker/queue, UI queue, TTS sync, stream refresh milliseconds: isolate scheduling or blocking calls.
- Clock stalled without cache wait: inspect frame counters, AV sync and TTS latency.
- Native clock classifier no longer treats a long slow or stalled clock as a seek.

No device measurements have been collected in this environment. Do not conclude that periodic stutter is fixed without reproducing on real ARM64 hardware.

## Verification

- Offline Java compilation and R8 compact build, Android SDK 34.
- JVM regression tests; live video network coverage and original 126 MB Piper upstream APK byte-range fixture require external inputs.
- Static single-host, packaging, SQLite migration and browser handoff contracts.
- Existing runtime resources preserved byte-for-byte; compact build adds only the OkHttp public suffix NOTICE among runtime resource paths.
- APK v2/v3 signature verified against version 0.11.0 SHA-256 certificate: 52cb034ef48766060fc7847bfd5148f5b8fb56821af99bb907518c47b4d74c89.
