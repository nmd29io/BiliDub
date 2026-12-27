# Next phases — expand beyond Player UI v1

The current engine does not expose the entire app. Extending it needs a reviewed native implementation and a new signed APK once; subsequent supported JSON edits need no rebuild. Do not change the existing v1 preference, action whitelist, MPV lifecycle or model storage.

| Native source reviewed | Current owner | Candidate next adapter |
| --- | --- | --- |
| shell/MainActivity.java | root and media opening composition | host registry only; keep coordinator/session unchanged |
| shell/BrowsePanel.java | platform title, search, gear, link, navigation, retained feed | configurable registered header controls and navigation order, protect recovery/settings |
| infrastructure/HomePanel.java | dashboard/preferences and dialogs | register view rows and groups without rewriting preference keys or actions |
| player_ui/PlayerContentTabs.java | pager and content tab selection | reorder registered tabs; stable page IDs and selection/scroll/cache preservation |
| player_ui/PlayerSheet.java | CLOSED/LOWER/FULL, handle, title, body, native drag | bounded appearance and motion tokens; preserve three states and content instance |
| catalog/*Panel.java, history_storage/HistoryPanel.java | lists and typed feed/history data | registered card/row template variants, never network in preview |
| shell/NativeMotion.java, UiStyle.java | animation/style native helper | typed tokens only, respect system animator setting |

## Proposed incremental checkpoints (not implemented)
1. Contract v2: component IDs, surface registry, appearance tokens, typed state/action bindings, per-surface constraints; retain v1 JSON importer and explicit migration. Reject unknown fields and references. Enforce max depth/count, no executable code, arbitrary URL, reflection or intent payload.
2. Shell header/navigation adapter: reparent existing views, keep handlers, required controls, tab semantics and retained scroll. Add transactional apply with default fallback and previous-good rollback.
3. Player content/sheets adapter: preserve existing stable page identities and CLOSED/LOWER/FULL transitions, typed gesture and animation parameters. Never recreate the SurfaceView or playback session.
4. Settings/feed/accounts/history registry: editable order/layout variants and style tokens; protect required controls and permissions, no change to repositories or preference keys. No dynamic access to secrets.
5. Studio surface tree, nested layout, breakpoint-aware preview and component properties driven by generated registry. Only enable export for supported engine capabilities; unsupported designs remain editor drafts.
6. Native file import/export or explicit debug-only live preview transport after security review; for now use existing manual paste. Add migration, persistence/rollback and invalid-layout tests; signed CI and actual Android regressions on the protected playback path.

Each phase must land on a review branch with test evidence and rollback point before main approval. Editor stays outside Gradle and APK.
