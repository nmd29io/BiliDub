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
GitHub review checkpoint branch is excluded from push CI.

## P5 settings and storage
- PreferenceStore defines typed keys/defaults and batch edits, synchronous commit
  for the Dynamic UI profile, and explicitly scoped subscriptions. AndroidPreferenceStore
  adapts the same bridge SharedPreferences XML; no rename, schema upgrade or second store.
- HomePanel, PlayerOverlay, PlaybackSession, PlaybackService, SpeechSynthesis and
  TtsChoices share the settings contract. SpeechRuleSettings owns read/migration
  and the existing backup keys, independent of SpeechTextOptions UI.
- CacheOptions uses StorageAccess for scoped clears, snapshots, quota changes,
  migration, compaction and temporary file cleaning. Existing cache generation
  guards and SQLite schema remain unchanged. Disk/subtitle quota readers use the
  same typed keys as the writer.
- Translation Settings/settings JSON and ApiSecret remain existing specialized
  stores; ASR/model/runtime, account stores and navigation preferences are not
  migrated. Dynamic UI layout schema, playback session lifecycle and runtime
  packages stay unchanged. No new Gradle dependency.
- Verification: static regression, module audit, SQLite migration, JVM preference
  schema and speech rule tests, Java syntax parse. No APK build/Android runtime test.

## P6 video opening use case and dependency direction
- VideoOpenPolicy is JVM-testable and evaluates validation, current video, web
  stream selection and runtime availability in that order. MainActivity performs
  presentation only; OPEN/RESUME/RESTART meanings and retained session handling
  are unchanged.
- MediaOpenAccess is the presentation port for one cancellable opening job.
  AndroidMediaOpenAccess composes the job with application Context and main
  Handler; PlayerOverlay no longer knows the coordinator or X resolver.
- MediaSourceResolver owns existing network/source selection, scoped stream cache,
  Bilibili subtitle prefetch, X account check and web prepared payload.
  MediaOpenCoordinator owns service readiness, runtime/use leases, previous history
  flush, session acceptance and transfer/cancellation. Existing deadlines,
  cache epoch, subtitle ownership and history ordering remain unchanged.
- VideoLink shares existing URL validation across entry points; no new URL
  protocol or fallback. RuntimeManagerActivity queries the existing session
  adapter to gate mutations.
- Scope limits: concrete service/history and source/prefetch integration remains
  inside the application layer; WebStreamDialog and web episode selection remain
  specialized. No new framework, Gradle module, runtime or data migration.
- Verification: module audit, static regression, SQLite migration, JVM route,
  runtime gate, playback/background/history and preference tests, Java syntax
  parse. No Android full compile, signing or device/runtime test.

## P7 cross-module boundaries
- HistoryMedia exposes only live history metadata (including duration, scope and
  trace), not signed transport URLs. HistoryRepository, HistoryRecorder and
  HistorySync no longer depend on NativeMedia or PlaybackService. The service
  identity guard is injected by the use case/session; UI delete/clear obtains
  the current session via the existing StoreHistoryAccess adapter, inside the
  repository lock. The serialized queue and suppression timing are unchanged.
- HistoryScopePolicy tests scope/video matching and X versus Bilibili local
  history clear. The SQL schema, account/device partitions, tombstones and
  Bilibili reporting remain unchanged.
- MediaClock is a shared JVM formatter; HistoryViewModel no longer depends on
  the storage implementation. PlayerOverlay uses CoverLoader for existing
  cached-only thumbnails and WebStreamDialog for specialized web episode
  selection, removing direct source/cache backend dependencies.
- The PiP AUDIO_ONLY command is owned by PlayerSessionPort; the service and
  session no longer refer to PictureControls UI. Intent action values and
  exact session identity checks remain unchanged.
- Audit now enforces these concrete dependencies. This is a logical modular
  monolith, not a physical Gradle module split: catalogue and storage still
  share legacy VideoId/WatchEntry, and Android composition adapters still wire
  concrete implementations. No framework, schema/runtime changes or new APIs.
- Verification: module audit, static regression, SQLite history restore and
  cache migration, independent JVM policy tests, Java syntax parse. No APK
  compile, signing or runtime verification. Build remains a separate gate.

## P8 integration candidate
- Base main: 0.13.6 (8476675); keep the original 0.13.7 review version/code 147.
- Revalidate the resolved platform account after service readiness and the prior
  history flush, immediately before accepting the new media. Update the dynamic
  voice-mute state when volume preferences change on another surface.
- CI now runs the source/module audit, static and SQLite regressions before
  the expensive Android build. Add full-application tests for open/resume/
  restart, history view model and resume identity to the compact build.
- Local checks: independent JVM policies, static, history restore, SQLite
  migration, source parse and shell syntax. Android compile/signing and
  runtime remain separate gates.
- Dedicated review/v0.13.7-modular-final gets the consolidated build; existing
  review/p4-recovery remains excluded from push CI. No main merge or tag.

## Physical Java packages (package verification branch)

The original 208 source files are assigned to eleven packages. Six existing secondary
top-level types have independent source files; no features are rewritten. Two runtime ABI
classes (`PiperPhones` and `SherpaLoader`) retain their original fully qualified names
because the installed native library and pinned patched bytecode reference those names.
The old launcher name remains an exported alias to the single shell activity. The application
ID, resource namespace, account/cache keys, runtime files and signing workflow are unchanged.

`app/module-boundaries.gradle` runs before each JavaCompile task and rejects misplaced
packages, project wildcard imports and unreviewed cross-package references. The baseline in
`app/module-dependencies.txt` captures existing edges, not an assertion that the legacy
dependency graph is acyclic. New edges must be explicitly reviewed. Native package-private
access remains within a module where possible; only cross-package accesses need wider
visibility. Further reductions of legacy cycles should be incremental, not a rewrite.
The review workflow compiles Java and runs the existing Android JVM test without assembling
or signing an APK. Runtime behavior still requires device verification.
