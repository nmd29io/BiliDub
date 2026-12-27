# BiliDub UI Studio — Engine v2

Offline visual editor for Java Native BiliDub. The v2 envelope contains the app registry and the existing player v1 configuration. MPV, Piper, Sherpa, media session, native handlers, preferences and model storage remain independent of the editor.

## Open and use
- Download and open [BiliDub-UI-Studio.html](dist/BiliDub-UI-Studio.html) in a modern browser, or run `cd ui-studio && python3 -m http.server 8080`.
- **Player**: four profiles (portrait, fullscreen, mini, floating), registered controls, click/hold action chains, visibility predicates, gestures and animation. Drag/drop or use the accessible reorder buttons. Chạy thử uses local simulated state and action logs.
- **Toàn ứng dụng**: choose a native region, drag registered children or reorder with arrow buttons, edit bounded native tokens, view a schematic phone preview and simulate registered UI events. The 49 regions cover shell, home, settings, player tabs/sheet/details/transcript, cards, Explore, library, history, accounts, web, comments, author, runtime, Piper and ASR. Shared tokens may affect several regions.
- **Nhập JSON / Xuất JSON**: import v2 or legacy v1, export v2. Undo/redo, reset and autosave span both editor areas. Legacy v1 import preserves v2 app settings. Export standalone v1 in Android dialog for older builds.

## Android
1. Install a build which includes Engine v2 (one native upgrade is necessary).
2. Open Cá nhân → Cài đặt → **UI Studio · JSON**, or player gear → **UI Studio · Toàn ứng dụng**.
3. Copy current JSON as backup. In Studio choose **Android** → copy JSON. Paste the whole envelope and apply.
4. Native schema validates both sections, commits atomically, and keeps the previous valid config for recovery. If applying native views throws, preferences and views are rolled back. Reset or restore previous config in the same dialog.

Supported configuration changes do not need another APK build. This is manual transfer, not live Android mirroring or remote debugging. Preview uses registered controls with sample data, not a pixel-identical renderer. Actual native views may depend on state, screen size, platform, permissions, and whether a model/video/series is available. Separate activities read the current configuration when opened. The editor does not execute native API calls, login, model install, video playback or external links.

## Contract and boundaries
- `contract.js` / `app-contract.js`: generated from `PlayerUiConfig.java` / `AppUiConfig.java`.
- `model.js` / `app-model.js`: validation, immutable edits and version migration.
- `simulator.js`: player action/state projection. `studio.js` and `app-studio.js`: isolated web adapters.
- Native v2 order is an exact permutation of registered IDs, not arbitrary free positioning, inserting views, removing recovery, or redefining non-player actions. Conditional children remain conditional. System PiP, system permissions, login and destructive confirmation dialogs are managed by Android, not by the Studio.
- No arbitrary scripts, URLs, intents, reflection, cookie or API secret payloads. UI-only preferences are separate from user and playback data.
- SortableJS 1.15.6 (MIT; [license](vendor/sortablejs/LICENSE)) is vendored for drag and touch. Playwright is dev/test-only. No Gradle dependency or asset imports from this folder.

## Verify and build
```sh
cd ui-studio
npm test
npm run check:contract
npm run build
npm install --no-save --no-package-lock playwright@1.62.1
npx playwright install chromium
npm run test:browser
```
Generate app registry after a native schema change: `node tools/sync-app-contract.mjs`. The standalone HTML is generated reproducibly. APK and editor HTML are separate CI artifacts.
