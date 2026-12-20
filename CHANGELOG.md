# Changelog

## v0.12.39
- Recover from failed subtitle CDN tracks with verified legacy player-info and existing JSON DM compatibility.
- Distinguish login, no track, network, HTTP, JSON and timeline failures; no secrets in diagnostics.
- Independent bounded raw subtitle cache, session/part/track scoped; settings summary, quota and clear.
- Remove obsolete video range cache controls and migrate old files/preferences.
- Preserve MPV, scheduler, buffer, translation/TTS, gestures and signing identity.
- See [source comparison, regression gate, and limitations](docs/releases/v0.12.39.md).
