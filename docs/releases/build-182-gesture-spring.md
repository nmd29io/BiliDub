# Interruptible player gesture motion (local checkpoint)

Base: signed Build 182 v0.13.42, remote feature/unified-model-manager
`0e01c0b55660e9449407bdefaa7b12f7cd4b2ddb`, tree `300f1e7aa1b73694d0942c8f1bd4ab548350f90c`.
This checkpoint is layered on the existing unpushed RAM and thumbnail fixes.

## Scope
- Shared NativeMotion spring (AndroidX SpringAnimation, stiffness 500, damping ratio 0.92), exact target at rest; generation/channel identity checks prevent retired callbacks from committing. Respect disabled system animations. VelocityTracker samples in raw screen pixels, tracks one pointer and recycles on release/cancellation. Project release velocity onto the animated path; cap normalized velocity to 8/s to avoid unstable tiny residual distances.
- Existing player/mini minimize, expansion, dismiss, floating dock/hide, fullscreen drag return, portrait video resize and landscape side panel share spring settlement. Elastic bounds use a continuous bounded curve, not changes to logical limits or commit thresholds. Mini, retained tabs and their progress move together. ACTION_DOWN interrupts at the rendered pose and starts a new gesture from that pose; canceled paths do not run previous completion actions.
- No changes to MPV clock, relative seek, pinch/hold/double tap, media loading, cached content, ASR/TTS/translation, runtime/model packages or user data. Native Material BottomSheetBehavior, ViewPager2, SwipeRefreshLayout and AppBarLayout continue managing their own touch motion. Non-touch fades/navigation transitions are unchanged.
- AndroidX dynamicanimation 1.1.0 is declared directly for the new API use; the published Material 1.13.0 POM already resolves the same version. No separate physics engine or UI component. Actual R8 output delta must be measured in signed CI.

## Local validation
- 29 JVM policy programs (including existing thresholds, relative seeking, floating mini boundary and new elastic/projection tests).
- Single-activity static regression (83 PASS lines), module boundary and dependency allowlist, native UI audit, all 231 Java 17 sources parse; diff whitespace check.
- No local Android SDK/Gradle: Android type compilation, platform animation callbacks/interaction behavior, signed packaging and device frame pacing remain unverified. These are not on-device tests.

## Review gates on Pixel 4a
1. Fast/slow release and reverse drag during settle: video -> mini -> expand, mini dismiss and floating dock/hide. Touch while settling should stop immediately; no delayed close.
2. Move portrait video size from list top only, cancel with second pointer, reverse drag during settle, verify retained tab/video boundary and seek rail.
3. Landscape panel open/close, edge re-grab, canceled vertical scroll, fullscreen drag return; preserve previous 30/70-percent decision and navigation.
4. Rotation/PiP/background, reduced animation system setting, pinch/hold/double-tap/relative seek; ensure playback continues and stale callbacks are ignored.
5. Measure release motion/frame pacing, RAM and APK bytes; confirm package/signature and install over 182 without losing data.
Rollback: remove this gesture-only checkpoint, retaining RAM/thumbnail work. No APK or remote action in this checkpoint.
