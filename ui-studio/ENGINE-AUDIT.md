# UI Studio — engine audit (checkpoint 1)

Base: `b4cd8f7342f40135e33b79d59a694436693b8624`, Android 0.13.7. Checked AGENTS.md, README, architecture, CI, PlayerUiConfig, PlayerUiRenderer, PlayerUiState, PlayerOverlay, GesturePolicy, NativeMotion and PlayerUiConfigTest.

## Actual schema
- Four profiles: portrait/fullscreen left, right, bottom; mini/floating bottom only.
- Ordered registered native controls, max 3 per top side/4 total, 8 bottom, 3 mini, 2 floating.
- Required play/settings or play/close, unique IDs per profile; time/space/quality bottom only.
- Optional per-control click/hold action chains (max 4, only chain-safe actions before final), visibility conditions, protected controls.
- Tap/double-tap actions, native hold/swipe/pinch toggles, fadeMs 0–500, hideMs 0–15000, buttonDp 40–56. Tap must restore controls when auto-hide is enabled.
- Existing Android gear → Giao diện động · JSON → paste → Áp dụng validates before persistence and reparents controls. No build for supported edits. Invalid config does not persist.
- Renderer only moves registered native controls. Session, SurfaceView, seek, MPV, PiP system controls, services are not owned by config.

## Design
Standalone web editor under ui-studio/, no dependency on Android build. Reuse canonical Java DEFAULT, registries, validation rules and native import path; generate a contract snapshot and drift checks against actual source. No invented schema or APK changes for v1. Web preview uses local simulated state and actions; no network, authentication, video playback or account mutations. Android preview uses the already shipped native importer (not a live sync bridge).
Browser standard HTML drag/drop, keyboard/touch alternatives, Web Animations API and ES modules; use existing code as primary reuse rather than add a visual-builder framework unable to preserve native schema. Zero new third-party packages.
Future engine extension (separate review): shell/navigation, sheet/content layout, gestures/animations per node, native component registry, per-surface adapters, recovery/migration and device tests. Never pretend v1 supports arbitrary layout or executable actions.

Checkpoint plan: audit → validated schema + tests → editor/preview → smoke test/docs. Keep changes on feature/ui-studio; no main merge, APK release, version/signature changes. 
