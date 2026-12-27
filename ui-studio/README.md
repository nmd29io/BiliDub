# BiliDub UI Studio

Standalone visual editor for the actual **BiliDub Player UI schema v1** (Android 0.13.7 base). No Android dependency, build plugin, WebView, network backend, or extra APK resource.

## Open the editor
- Download and open [BiliDub-UI-Studio.html](dist/BiliDub-UI-Studio.html) in a browser. The single-file distribution works offline.
- Or from a clone: `cd ui-studio && python3 -m http.server 8080`, then open `http://localhost:8080`.
- Source requires a modern browser supporting ES modules, HTML drag-and-drop, and dialog. Touch drag uses vendored SortableJS 1.15.6. Keyboard/touch-button alternative: select an item from the palette, choose the slot and use **Thêm vào bố cục**, **Trước**, **Sau**, **Xóa**.

## Editing
- Pick Portrait, Fullscreen, Mini or Floating. Drag from the registry palette onto a row, or reorder within/between allowed rows. Protected native controls cannot be removed or invalidly rebound.
- Inspector → Nút: choose click and long-press action chains, and visibility state. Bindings apply globally across profiles. Action registry, chain order and limits come from the Android engine.
- Gesture: four tap/double-tap chains, native hold/swipe/pinch toggles.
- Motion: control fade (0–500 ms), auto-hide (0–15000 ms), button size (40–56dp).
- Chạy thử: local simulated player state, taps/gesture events and event log. No video or network requests. PiP system actions and other Android dialogs are described in the log, not performed.
- JSON: import by paste or file, validate then apply; export exact v1 JSON, copy or download. Undo/redo, reset, and local autosave are editor-only, not embedded in JSON.

## Preview on Android
1. Open a video in an installed BiliDub build with schema v1.
2. Gear → **Giao diện động · JSON**.
3. Copy the current Android config as backup (select/copy text).
4. In Studio choose **Android** → copy JSON. Paste the entire JSON in Android and tap **Áp dụng**.
5. Verify all four player modes, required settings/play/close, captions, gestures, video/audio and PiP. Reset with **Mặc định → Áp dụng** if needed.

This uses the existing native importer and its validation/persistence; no APK rebuild for supported config edits. It is manual transfer, not live Android mirroring or a remote control bridge. JSON contains only schema data, not cookies, URLs, API keys or scripts.

## Architecture
- `contract.js`: generated registries/default config from `PlayerUiConfig.java`.
- `model.js`: bounded parser, validation and immutable layout/config edits.
- `simulator.js`: pure local state projection and ordered action dispatch.
- `studio.js`: browser adapter, drag/drop, inspector, rendering and file handling.
- `tools/build-standalone.mjs`: produces static offline HTML. No network or Android dependencies. SortableJS is vendored and used only in touch-capable web browsers.
- `tools/sync-contract.mjs --check`: validates registries and canonical defaults against source. Any new native behavior/limits also require reviewing model validation, preview and tests.
- `tests/`: Node policy tests + optional Playwright browser smoke (open source; dev/test only).

## Open-source reuse
[SortableJS 1.15.6](https://github.com/SortableJS/Sortable/tree/1.15.6) (MIT) supplies touch clone/reordering; exact upstream distribution and [license](vendor/sortablejs/LICENSE) are included. Desktop native drag-and-drop and the Java registry remain the primary engine-compatible model. Playwright is used only for browser tests.

## Verify and build
```sh
cd ui-studio
npm test
npm run check:contract
npm run build
# optional real-browser smoke on a Chromium-capable machine:
npm install --no-save --no-package-lock playwright@1.62.1
npx playwright install chromium
npm run test:browser
```
The bundled HTML is generated, not hand-maintained. Rebuild after source edits.

## Current limits
V1 only configures registered player controls. App shell, feed, account, settings, transcript contents, sheet layout, seek/surface, PiP system layout, gesture thresholds, arbitrary component styling and animation timelines are **not** configurable by this engine. See [engine audit](ENGINE-AUDIT.md) and [v2 roadmap](ENGINE-V2-PLAN.md) for actual integration seams. Do not export imaginary nodes or claim Android support for them.
