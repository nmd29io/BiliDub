# Build 161 · 0.13.21

Base: Build 160, d2d5827f8cf7ceadc26edf30cf760c7ae1b2e30b.

- Reported mismatch: playurl 1664.99 s versus CID 21675 s. Existing retry requested the same stream with unchanged metadata. Recovery verifies fresh view and /x/player/pagelist for the explicit selected part, then makes one alternate signed WBI request with BV/AV/CID. No quality or entitlement escalation.
- References: PiliPlus and PiliPala `lib/http/video.dart` support avid/bvid/cid; yt-dlp `yt_dlp/extractor/bilibili.py` uses pagelist and a signed WBI playback profile without the preload flags. Unlike these players, BiliDub retains independent API and MPV duration checks for subtitle/ASR/TTS safety.
- Exact page selection uses explicit page numbers; on mismatch, fresh view and pagelist must agree on CID; pagelist duration must be corroborated by the new playurl. Missing or contradictory evidence fails closed.
- Subtitle prefetch is replaced only when the confirmed identity/timeline changes. Stream cache invalidation covers quality-scoped aliases without clearing other accounts.
- Regression cases in BiliSourceTest/BiliPlaySessionTest cover the reported durations, metadata correction, persistent short streams, explicit identity mismatch, missing timeline, exact multipart selection, cache isolation and WBI authentication. Existing signed CI runs these against application classes. Java 17 syntax parse passed for the changed Java files; local Android SDK/dependency classpath unavailable. CI and reproduction on the actual video/device are required.
- Rollback: revert this commit; package, signer, stored user data, runtime, and cache schema unchanged.
