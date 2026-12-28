# Build 159 · 0.13.19

Base: main 4fe432993ecb6baeafc906b9eabf698ab3a020dc (build 158).
- Fix final-width title measurement across shared video cards.
- One MPV media timeline; remove manual audio-only and TTS-only modes. Native background audio, DASH track suspension, PiP and TTS volume remain independent.
- CC always controls display; contextual ASR mic controls recognition, with separate progress, exclusive source selection and radio options. Confirmed no CC is not an error.
- Profile migration restores ASR button when there is room and removes retired playback mode from stored actions; preserves other configuration.
- Local static architecture/native UI, single-activity and cache migration checks. Java/Android build delegated to signed CI; device regression not yet verified.
- Rollback: revert code commit, retain installed package/signing and user data; do not downgrade user APK without checking Android version rules.

CI retry: initial run 52375591782 passed the JVM, subtitle, storage and architecture tests, then failed Gradle verifyModuleBoundaries on SubtitleApiDialog → AsrModelsActivity. Pass ASR enabled state via the existing overlay instead; mirror the exact Gradle dependency allowlist in the Python audit. Version unchanged.
