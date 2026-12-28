# Build 160 · 0.13.20

Based on Build 159. Native MPV, TTS, app identity and signing remain unchanged.

- ASR selection no longer validates the empty-source sentinel as a speech language. The microphone is visible for unknown or absent CC; unknown availability never triggers automatic recognition. Explicit ASR selection cancels the previous subtitle job and retains identity validation.
- Selectable original caption language codes are supported; non-Chinese translation requires a multilingual API translator.
- Player summary uses a two-line title with ellipsis, dedicated aligned translation action, author/views/relative publish time and a compact round-avatar action row. Tap title or metadata to open the persistent Material details sheet with full title, stats and source description when available.
- Comment count, raw transcript cue count (including incremental ASR) and episode position/count are shown in the action row. Unknown data is represented by an em dash.
- Existing cached metadata remains readable; old cache entries may not include a description until refreshed. No cache clearing or data migration.
- Android runtime/device verification remains required for ASR models, CC switching, narrow screens, MPV playback, TTS, background and PiP.
