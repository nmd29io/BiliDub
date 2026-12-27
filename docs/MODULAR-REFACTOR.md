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
## P3 catalogue, metadata and history
CatalogMode/CatalogPort normalize queries, cursor, folders and comments;
PlatformCatalog maps to existing endpoints. Keep scope, cache v1 format and
legacy mode names. X related remains unsupported, not replaced by author feed.
PlayerMediaView exposes read-only live metadata; service still validates exact
NativeMedia identity. StoreHistoryAccess keeps serialized history queue, scopes
and Bilibili-only sync; WebCatalogAccess owns source settings, cancellable
browsing and snapshot serialization. Web detail/selection remains specialized.
VideoId and SeriesInfo remain legacy models; no new endpoint or runtime.
## Evidence
P0–P3 reconstruction plus P4: audit 196 top-level Java files, static regression,
SQLite migration, JVM contract and scheduler/policy tests, syntax parse 279 Java
files. No Android full compile/signing or runtime claim; no CI dispatch.
P5 is not included. GitHub review checkpoint branch is excluded from push CI.
