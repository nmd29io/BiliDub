# Modular monolith recovery
Base: v0.13.7 dynamic UI, P4 checkpoint 0c72d46. Original local P0–P3
commit objects were lost; this is a reconstruction, not a checkout of those
SHA values. Changes are kept on review/p4-recovery, no automatic APK build.
## P0 inventory
Run `python3 tools/audit-modules.py` for an exhaustive top-level Java
ownership inventory and lexical reference count (not a compiled dependency graph).
Logical ownership: shell, presentation, playback, catalogue, history/storage,
subtitle/ASR, narration, runtime and infrastructure. Keep adapters inward;
no new frameworks, Gradle modules or data migrations yet.
## P1 native renderer
PlayerUiRenderer moves existing registered control nodes and binds allowlisted
actions; PlayerUiState carries capabilities and visibility. PlayerOverlay
retains session lifecycle, gesture handling, editor and native surface.
## P2 playback boundary
PlayerSessionPort carries commands, frame/quality/transcript projections and a
generic surface handle. PlaybackSession implements the port and remains sole
MPV owner. MainActivity injects ServicePlayerSessionAccess; overlay no longer
depends on concrete service/session/quality classes. Transcript projection
retains lazy row lookup and opaque backend row identity for music classification.
