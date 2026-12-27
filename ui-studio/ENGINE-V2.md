# Engine v2 — native checkpoints

| Checkpoint | Revision | Change |
|---|---|---|
| 1 | e6606633 | Immutable registry, separate v2 preference, v1 compatibility, atomic apply and previous-good rollback |
| 2 | a83b3fd5 | Shell navigation/header, personal dashboard/settings, native import and host apply |
| 3 | 07dd163a | Stable tabs, native sheet CLOSED/LOWER/FULL, player reload without reopening video |
| 4 | 1b87d496 | Cards, account, web, library/history, author, comments, transcript, info/series adapters |
| 5 | 570f98b8 | Settings subgroups and runtime/voice/ASR manager adapters |

Contract includes 49 exact-order regions and 34 typed tokens; player schema v1 remains nested and retains its existing supported actions, state predicates and gestures. Native views retain their original event handlers and state owner. Edit and apply from the web preview using JSON; new native registry coverage requires a native update, but changing supported values after installation does not.

## Acceptance
- Node: contract, round-trip, bounds, exact permutations, v1 compatibility, player actions/gesture simulation.
- Native JVM: schema validation, previous good snapshot, rollback; Android compile and regression workflow.
- Browser: standalone bundle, both editor areas, reorder and tokens, undo/redo, import/export and mobile layout.
- Device review still required: apply JSON with playback active, navigate/reorder all registered regions, open settings/runtime/account activities, test MPV/TTS/miniplayer/PiP and all three player sheet states. Browser previews do not perform Android operations.

For a full capability inventory use the generated app contract. Sensitive/system controls and unregistered dialogs are not dynamically redefined. This is a bounded native UI engine, not unrestricted UI scripting.
