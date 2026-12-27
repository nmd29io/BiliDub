# Changelog

Historical summaries only; earlier behavior may have been superseded. See [current architecture](docs/ARCHITECTURE.md) for active contracts, [GitHub Releases](https://github.com/nmd29io/BiliDub/releases) for published builds, and [original extended history](https://github.com/nmd29io/BiliDub/blob/9ba74df56748c0eb387ce4a1f438a9dc524d7dc9/README.md) for detailed pre-v0.12.39 notes.

## v0.13.4 (review)
- Restore the v0.13.2 MPV transport and verified external runtime, retain Material 3 and Media3 Session notification controls. Leave Sherpa, model files and preferences intact.

## v0.13.3
- Replace MPV with bundled Jetpack Media3 ExoPlayer and MediaSession. Merge separate Bilibili audio/video, support progressive, HLS and DASH sources, and remove the video runtime install step.
- Keep Sherpa, eSpeak, local models, history and older runtime files intact. Codec availability now depends on Android decoders.

## v0.13.2
- Separate Personal and Settings, expose recent videos and voice tools, and open platform selection in a Material sheet.
- Redesign video cards, history progress, comments and player tabs. Use independent transcript chips, Material switches and volume sliders.
- Recycle feed, history and community rows with AndroidX. Use system fades on page changes and keep bottom navigation tap-only.

## v0.13.1
- Switch the release build to Gradle with R8 and resource shrinking. Cache pinned downloads and native phonemizers, keep JNI checks and compile standalone JVM policies together.
- Material bottom navigation switches on taps only. Keep swipes inside subpages. Add Material discovery tabs, AndroidX pull-to-refresh and a horizontal recent history shelf in Personal.

## v0.13.0
- Four destinations, dedicated Bilibili following feed, updated cards, search, transcript, account and model screens. Add system/light/dark/AMOLED choices and Android 12+ accent colors.
- Pinch the floating player to resize. Drag down to move and release against the bottom to close. Keep the inline video buffer across mini transitions.

## v0.12.71
- Convert installed, downloaded and imported Piper voices once for Sherpa. Validate synthesis before atomic replacement. Reuse converted weights and tokens across restarts.
- Remove the old JNI adapter and retire only the two legacy Piper libraries. Preserve eSpeak, PiperHub source hashes, selected voices and speaker IDs.

## v0.12.70
- Share the verified Sherpa-ONNX 2.0.4 runtime across offline Piper VITS, ASR and VAD. Generate temporary metadata and tokens from installed ONNX/JSON pairs. Keep old voice IDs and original files.
- Add eSpeak phonemization and Vietnamese speech-only date, time, decimal, percentage and abbreviation handling. New dictionary downloads omit both old inference libraries.

## v0.12.69
- Long press content to copy or look up text with Android. Select Chinese characters individually in transcripts. Manual scrolling suspends follow.
- Drag portrait video height from the info panel. Fling floating mini sideways or swipe down to dismiss. Use hour timestamps and thumbnail duration badges.

## v0.12.68
- Independent transcript layers for source, translation and offline Pinyin (Android 10+). Toggle translated titles in Bilibili lists, channel and player details. Show available views and channel followers.
- Prefer Chinese at equal verification, allow configured ASR after subtitle resolution fails, show audio stages and support retry. Permit model warmup with a mini player.

## v0.12.67
- Check subtitle availability for visible Bilibili cards using bounded WBI/DM requests; show available, unavailable and unknown CC indicators without downloading subtitle bodies for every card.
- Reuse scoped cached status and fresh in-memory URL hints; prefetch up to two validated raw tracks, skip redundant lookup for confirmed absence, and preserve ASR fallback on actual resolution failure.
- Keep legacy player API in diagnostics only; keep existing runtime/model, playback, signing and user data contracts. [Release review](docs/releases/v0.12.67.md).

## v0.12.66
- Preload selected installed Piper, offline ASR and enabled VAD in the background when opening the app.
- Retain one ASR recognizer and VAD across video switches; release or replace safely on the serial worker, keeping decoding and remote ASR job-scoped.
- Add individual/all manual RAM release and preload controls; preserve model files, runtime, cache and user data. [Release review](docs/releases/v0.12.66.md).

## v0.12.65
- Reuse Bilibili HTTP connections, accept alternate subtitle URL v2, distinguish API and CDN timeout budgets; log response stages and test actual CDN bodies from the player diagnostic.
- Attach raw subtitles without waiting for whole translation-cache hydration; prioritize current cue and reuse exact legacy/stable cache keys.
- Read Bilibili ASR audio via bounded HTTPS Range transport with explicit audio source headers, validation and safe error stages. Preserve MPV, Piper, existing models, cache identities and user data. [Release review](docs/releases/v0.12.65.md).

## v0.12.64
- Classify music/lyrics lazily near narration or visible transcript rows; reuse text-processing settings, metadata flags and existing caches.
- Add an on-demand subtitle API diagnostic for the current Bilibili video using the existing account; test nav, WBI, legacy player and DM independently and copy safe results.
- Keep the confirmed working DM fallback; skip duplicate legacy player calls after a valid WBI catalogue. Reduce subtitle-only network budget to 15 s, per-call cap to 5 s and CDN candidates to three.
- Preserve original playback, runtime/model data, signature and cache paths. [Release review](docs/releases/v0.12.64.md).

## v0.12.63
- Tap X author/avatar for a native profile with videos, following and followers; reuse existing paginated account/video panels and cache.
- Add like/unlike, bookmark/unbookmark and follow/unfollow for signed-in X accounts. Confirm the server state after an explicit tap; no automatic mutation retries.
- Invalidate only the affected X account list snapshots; preserve existing Bilibili, Web, MPV and Piper behavior.
- Optional offline Silero VAD using the existing Sherpa runtime: skip non-speech ASR windows, trim outer silence with padding, preserve original timestamps and legacy cache when disabled/unavailable. Model download is separate (~629 KiB).
- [Release review](docs/releases/v0.12.63.md).

## v0.12.62
- Resolve generic public HTTPS video candidates, same-origin HTML players and episode/watch links; reuse native MPV playback and series UI.
- Optional user-driven WebView request observation, then validate selected progressive MP4/WebM or bounded unencrypted HLS/DASH VOD before MPV handoff.
- Preserve Bilibili/X, MPV/Piper runtimes, cache paths, models and user data; web stream URLs remain ephemeral.
- [Release report](docs/releases/v0.12.62.md).

## v0.12.61
- Add optional Web source in Explore: public HTTPS RSS/Atom/Media RSS, JSON-LD, Open Graph and CSS-based HTML lists with native video rows.
- Save sources and selection; separate bounded web list snapshots with shared cover/title cache, pull refresh and restore before networking.
- Inspect generic video metadata and copy detected public media links; supported Bilibili/X links still open through the original MPV path. No generic playback engine or JavaScript interception.
- [Release review](docs/releases/v0.12.61.md).

## v0.12.60
- Move generated TTS WAVs and Piper preview WAV/metadata from filesDir to Android cacheDir; preserve cache identities, timestamps and legacy read fallback on migration failure.
- Group storage overview into runtime, offline models, Android cache and persistent data; show actual bytes and explicit cache-only clear actions.
- Preserve installed MPV/Piper/ASR, accounts, history, translation database and platform-cache behavior.
- [Release report](docs/releases/v0.12.60.md).

## v0.12.59
- Persist Bilibili/X platform, main tab, X feed/search and library tab; restore scoped list snapshots, scroll and cursors before network loading. Refresh failures preserve the visible list.
- Shared bounded list cache, thumbnail and title infrastructure; separate read-only X/Bilibili library snapshots, no credentials/stream URLs.
- Bounded ASR segment results, physical file/database inventory, safe abandoned-download cleanup and explicit translation database compaction; preserve installed runtime, models, history, accounts and existing TTS cache.
- [Release report](docs/releases/v0.12.59.md).

## v0.12.58
- One X search screen, two retained Explore tabs; remove the redundant always-visible search row and signed-in account button.
- Shared platform library: watched, liked, saved; X Likes/Bookmarks, Bilibili recent likes, favorite folders and Watch Later.
- X watched videos use device history and a separate local per-account watch partition; no unsupported X remote history request.
- [Release report](docs/releases/v0.12.58.md).

## v0.12.57
- Fix X crash during tab changes and Activity pause: cancel requests and close TLS on the existing background network cleanup executor.
- Reuse native video rows, title translation and community panels for X; keep separate retained feed/search pages with swipe transitions and pull-to-refresh.
- Animate portrait video collapse/expand with the content panel, retaining the player session.
- [Release report](docs/releases/v0.12.57.md).

## v0.12.56
- Compact eight-entry general settings, grouped platform preferences and conditional TTS actions; remove the read-only adaptive buffer row, display ASR readiness and prevent incompatible model selection.
- X account management in General settings, shared with Explore; independent next-video MP4 quality preference (best / lowest known).
- Ignore punctuation-only or non-speech ASR results in the shared offline/API timeline before translation and TTS.
- [Release report](docs/releases/v0.12.56.md).

## v0.12.55
- X thumbnails for feed/search/profile, newly opened history and related author videos; use the existing bounded cover loader without session headers.
- X post information, other videos by the same author and read-only paginated public replies (session required).
- X portrait video can collapse upward while reading information/comments, minimize directly from portrait fullscreen and retain portrait floating-player geometry.
- [Release report](docs/releases/v0.12.55.md).

## v0.12.54
- Separate X login session, encrypted Android Keystore storage, logout and guest mode.
- X video-only For You/Following, profile and video/account search with direct GraphQL; remove FxEmbed dependency.
- Preserve Bilibili and player pipeline. [Release report](docs/releases/v0.12.54.md).

## v0.12.53
- Direct X guest GraphQL video resolver; no embed or FxEmbed playback dependency; support native media, unified cards and native VMAP video cards.
- X opening errors show a retry action rather than Bilibili quality selection; retain existing profile preview pending device verification.
- [Release report](docs/releases/v0.12.53.md).

## v0.12.52
- Public X video: direct embed then FxEmbed v2 with validated MP4, bounded calls and stage diagnostics; no credentials shared.
- Switch Explore platform via title; X public profile video feed; preserve Bilibili layout and player.
- ASR runtime/model/audio/recognition diagnostics and X transcript regression. [Release report](docs/releases/v0.12.52.md).

## v0.12.51
- Start validated Bilibili subtitle discovery at CID/episode resolution, concurrently with playurl; reuse the opening session's WBI key and prefer the existing raw cache.
- Bound subtitle fallback calls; distinguish failed/absent catalogues and only attempt ASR after explicitly confirmed absence of a supported track. Cancel stale subtitle work on open/close, account or episode change.
- Preserve MPV and translation/TTS scheduler; add separate stream and subtitle timing diagnostics. [Release report](docs/releases/v0.12.51.md).

## v0.12.50
- Open public X/Twitter MP4 posts through public embed metadata, with local history and no Bilibili account/cookie forwarding.
- Optional ahead-of-playback ASR: separately downloaded verified Sherpa-ONNX ARM64 runtime or an explicitly selected OpenAI-compatible transcription API; append bounded segment-timestamped cues to existing translation/TTS, preserve validated soft subtitles and cancel stale results on seek.
- Centralize persistent playback preferences in General settings; keep frequently used playback controls and recovery actions in the player, direct CC toggle, and minimize rather than close when opening settings.
- Preserve compact signed Base with separate APK and source artifacts. [Release report](docs/releases/v0.12.50.md).

## v0.12.49
- Editable built-in Index Translate API with separate user API profile; preserve legacy Index 35B/9B selections and default cache identity.
- Fetch and search OpenAI-compatible model IDs via GET /models, retaining manual entry and known Index IDs when discovery is unavailable.
- Separate signed APK and exact source ZIP into independent GitHub Actions artifacts.
- [Release report](docs/releases/v0.12.49.md).

## v0.12.48
- Manual video, DASH audio-only and narration-only transport modes, selected before or during playback.
- Grouped player settings; independent opt-out of adaptive speed correction.
- [Release report](docs/releases/v0.12.48.md).

## v0.12.47
- Optional movable, edge-dockable floating mini-player; preserve horizontal mode.
- Adjustable native TTS grouping by local dialogue density or selected preset, retaining original transcript rows.
- Bounded video slowdown while a due cue is being translated or synthesized.
- [Release report](docs/releases/v0.12.47.md).

## v0.12.46
- Relative rail scrubbing from current playback position; taps and unchanged/cancelled drags do not seek.
- Retained player content tabs follow the moving video bottom during minimize drag and settle.
- [Release report](docs/releases/v0.12.46.md).

## v0.12.45
- Inline seek overlay spans video/tab boundary; thumb is not clipped. Full rail accepts taps and drags, commits once on release, cancels without seeking.
- [Release report](docs/releases/v0.12.45.md).

## v0.12.44
- Transcript is a retained swipe tab next to information/comments/series, with one compact search and actions row.
- Compact inline transport, bottom-edge progress with retained touch area, short-tap transcript seek; long-press and highlighted-rule editing retained.
- Confirm follow when relation lookup is unavailable; report safe API/HTTP failure stage and retain server-acknowledged mutation on readback failure.
- [Release report](docs/releases/v0.12.44.md).

## v0.12.43
- Inline seek at the video bottom; fullscreen title opens retained tabs with finger-tracked dismissal; hold 2× lock.
- Visible comment translation, original toggle, compact anchored long-press rule editor, persistent rule highlights and repeat-aware interjection omissions.
- [Integration report](docs/releases/v0.12.43.md).

## v0.12.42
- Integrate review 108 and main 109: portrait fullscreen, uploader, follow/unfollow and lazy comments in retained swipe tabs.
- Prevent redundant narration restart at audio completion; retain event-aware MPV clock, PiP/audio retention, history and series improvements; release code 110.
- [Integration report](docs/releases/v0.12.42.md).

## v0.12.41 (review candidate)
- Native auto-enter PiP, generation-bound Surface retirement and MPV event-aware seek classification; keep narration through output transitions.
- Review 2: avoid UI-thread Surface retire wait, redundant PiP parameter/layout updates and video recovery during transition; versionCode 101.
- Review 3: declare all PiP layout configuration flags, initialize retained player chrome from actual state, opt-in Activity lifecycle diagnostics; versionCode 102.
- Review 4: native PiP headphone action, explicit audio-only session retention, geometry-first video reattachment; versionCode 103.
- Review 5: suspend/reselect only independent DASH video instead of switching VO, dismiss/guard native dialogs across PiP; versionCode 104.
- Review 6: compressed CDN covers with bounded retry, finger-tracked fullscreen preview and mini dismissal, sheet entrance and transcript text-options shortcut, cache UI cleanup, live log follow; versionCode 105.
- Review 7: independent list/large/grid layouts for Explore, History and Related; align cached history previews, distinct text-edit icon; versionCode 106.
- Review 8: fixed 36dp information/series tabs, interactive swipe, transcript shortcut and account-scoped periodic history heartbeat; versionCode 107.
- Review 9: manual history restore after local deletion, translated Series titles and separate duration, bounded word-selection popup, full-width seek above transport and middle double-tap play/pause; versionCode 108.
- [Review scope and limitations](docs/releases/v0.12.41.md).

## v0.12.40
- Normalize subtitle cues individually: discard malformed/out-of-video cues, clamp end time and retain valid cues. Log counts; regression for BV1fhU4z2EsA.
- [Detailed report](docs/releases/v0.12.40.md).

## v0.12.39
- Ranked alternate subtitle tracks, legacy player catalogue, safe diagnostics and independent raw subtitle cache; remove old range cache.
- [Detailed report](docs/releases/v0.12.39.md).

## v0.12.38
- Tap-select transcript words; edit or remove rules; unify legacy omissions and interjections.

## v0.12.37
- Shared sheet corners, side-specific seek feedback, native text selection and selective text-rule cache invalidation.

## v0.12.36
- Measured-duration adaptive dubbing scheduler; fixed transcript footer.

## v0.12.35
- Nested-scroll header, interactive subtabs, lazy pagination and interactive player gestures.

## v0.12.34
- Finger-tracked native page gestures and fixed header.

## v0.12.33
- Restore static settings and covers, sliding navigation and signed subtitle catalogue.

## v0.12.32
- Native navigation, player and list motion.

## v0.12.31
- Disarm pull-to-refresh when dragged back below the threshold.

## v0.12.30
- Native refresh indicator and aligned bottom navigation.

## v0.12.29
- Retain history tab snapshots.

## v0.12.28
- Compact About, shared player sheet and MediaSession artwork.

## v0.12.27
- Native browse gestures, series/transcript sheets and video-only PiP.

## v0.12.26
- Web guest BUVID session, WBI and bounded FFmpeg HTTP Range.

## v0.12.25
- Native MPV buffer defaults and current API quality list.

## v0.12.24
- Account-capped Auto quality and Piper retention across media handoffs.

## v0.12.23
- Actual requested quality, explicit retry and manual quality rollback.

## v0.12.22
- Restored native buffer and bounded HTTP range options (later superseded).

## v0.12.21
- Primary stream selection; remove automatic CDN recovery.

## v0.12.20
- Canonical web playurl, signed source preservation and single CDN alternative (later superseded).

## v0.12.19
- Bounded stream fallback, CDN request context and isolated TTS preview.

## v0.12.18
- MPV buffer settings, Piper samples and mini-player UX (buffer settings later removed).

## v0.12.17
- Opt-in per-session playback diagnostics.

## v0.12.16
- Direct MPV playback and bounded fallbacks; retire range relay.

## v0.12.15
- Persistent diagnostics, device history and bounded startup retries.

## v0.12.14
- Unified narration filters, music skipping and literal replacements.

## v0.12.13
- Shared Piper preview/audio cache and CDN transport diagnostics.

## v0.12.12
- Preview Piper voice samples before model download.

## v0.12.11
- Verified upstream GitHub MPV runtime download.

## v0.12.10
- API defaults and bounded startup phases; signing identity rotated during subsequent CI setup.

## v0.12.9–0.12.3 — source snapshots
- 0.12.9: In-video controls and access-error recovery.
- 0.12.8: Compact temporary 2× indicator.
- 0.12.7: Surface-only background transitions.
- 0.12.6: Video-output health and bounded restoration.
- 0.12.5: STV Cloudflare DoH.
- 0.12.4: Automatic resume and minimizable opening state.
- 0.12.3: Player details, PiP and native buffering.

## v0.12.2
- Service-owned playback, Activity reconnection and account/device history.

## v0.12.1
- PlaybackSession ownership and UI isolation; [historical review](REVIEW-0.12.1.md).

## v0.12.0
- Single player host, coalesced UI sampling, serial native worker and compact Base packaging.

## v0.11.0–0.10.0
- 0.11.0: RAM stream descriptors, SQLite watch history and optional Bilibili sync.
- 0.10.0: Canonical VideoId/open requests, shared title repository, history and runtime mutation boundaries.

## v0.9.6–0.9.0
- 0.9.6: Retained browse state and cache epochs.
- 0.9.5: Native tabs and shared translated titles.
- 0.9.4: Unified opening and runtime management.
- 0.9.3: Independent optional native Piper runtime.
- 0.9.2: Piper model catalogs and SAF export.
- 0.9.1: MPV runtime manager and pinned range download.
- 0.9.0: Independent MPV runtime and compact Base.

## v0.8.9–0.8.0
- 0.8.9: Deferred subtitles, fast media handoff, cached Explore, PiP/background audio.
- 0.8.8: Bounded recovery and Lite/Full flavors (retired).
- 0.8.7: Direct MPV startup and related/transcript tabs.
- 0.8.6: Quality selection and compact controls.
- 0.8.5: Compact native packaging and optional dictionaries.
- 0.8.4: Validated account sessions and WBI playurl.
- 0.8.3: CDN probe failure handling and quality fallback (retired).
- 0.8.2: CDN probing and startup recovery (retired).
- 0.8.1: Background network cleanup and crash logging.
- 0.8.0: Optional translated titles.

## v0.7.9–0.7.0
- 0.7.9: Following feed, runtime resource repair.
- 0.7.8: Native discovery and related videos.
- 0.7.7: Per-cue translation cache migration.
- 0.7.6: Download ownership fix and ASR model manager.
- 0.7.5: PiperHub/NghiTTS catalogs, model deduplication and QR handling.
- 0.7.4: Bilibili account QR/cookie login and miniplayer close.
- 0.7.3: Player layout, caption offset and quality switching.
- 0.7.2: Adaptive prefetch and multi-mode sync (later replaced).
- 0.7.1: Process-owned Piper, persistent caches, custom translation API and context.
- 0.7.0: Native Piper integration and model import.

## v0.6.3–0.3.1
- 0.6.3: Music cue suppression and native icons.
- 0.6.2: Optional STV DoH.
- 0.6.1: STV endpoint fallback and cue retry.
- 0.6.0: Inline player, preview tests and watch history.
- 0.5.0: Native home, Android TTS, miniplayer and transcript.
- 0.4.1: Bangumi links and episodes.
- 0.4.0: Full-window player gestures and audio controls.
- 0.3.2: Player gesture controls and rotation.
- 0.3.1: Localized routes and short-link parsing.


