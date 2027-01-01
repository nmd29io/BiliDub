# Changelog

## 0.13.45 · Build 185 (review)
- Unify metadata on search, channel, related, library and history video cards, with creator-first ordering, creator translation, portrait thumbnail badges and a shared action menu for supported watch-later and saved-list actions.
- Use one inline/portrait-fullscreen content presentation, interruptible spring transitions and previous/next navigation. Remove passive CC absence notices over video; keep status in source/transcript controls. Video chrome uses white active and gray inactive icons independent of the app palette.
- Add verified Hugging Face model catalogue with optional TinyASR ARM64 (Rust and its official Silero VAD) and DongLaoTTS v1 Q8 (ggml and SEA G2P) adapters and separately verified runtime archives. Existing MPV, Sherpa, Piper, VietTiny, shared ORT and storage remain unchanged.
- Signed feature-branch APK and separate source/runtime artifacts requested. See [Build 185 review gates](docs/releases/v0.13.45.md); no main merge or publication. Native and device verification pending.

## 0.13.44 · Build 184 (review)
- Add X related-video recommendations via the read-only ImmersiveMedia operation, with authenticated requests, seed exclusion, bounded cursor paging and first-party operation discovery.
- Consolidate shared palette/runtime and player controls, focused appearance previews, floating mini inertia and recovery, Bilibili followed channels, compact metadata and intrinsic portrait thumbnails. Use existing playback and UI components; animate actual portrait viewport height with the existing spring.

## 0.13.43 · Build 183 (review)
- Demand-load native ASR/TTS/translation; release ASR on job end/final window and evict unused native sessions after idle grace or severe memory pressure. Preserve model files and cache identities.
- Cap MPV packet-cache bytes on constrained devices; retain upstream cache timing, hardware decoding and seek behavior. Capture process PSS and Android memory categories through the existing diagnostics log, with no new UI.
- Keep watched progress as a continuous Material track clipped to the shared thumbnail. Display separate CC/translation/ASR badges with independent round or rounded-square shape and matching perimeter ring or pie fill; default round/pie, migrate retired numeric/icon-only styles without resetting other settings.
- Replace custom player drag settle tweens with shared interruptible AndroidX springs, raw release velocity, bounded elastic overscroll and synchronized mini/tab geometry. Keep native sheet/pager/refresh behavior and existing gesture decisions.
- Apply the selected appearance palette through shared Material action, icon, label, switch, checkbox, slider and dialog bindings, including detached/recycled views. Search fields share an accessible clear X and transparent back/history actions.
- User authorized one signed feature-branch build. See [Build 183 review gates](docs/releases/v0.13.43.md); no main merge or publication. Device results pending.

## 0.13.42 · Build 182 (review)
- Optional VietTiny-TTS 0.6.1 INT8 model (24 Vietnamese/English voices) in the existing model hub; separate verified downloads and shared Sherpa worker, preview and narration. Run the unmodified official G2P module using separately imported QuickJS-ng 0.19.0 and letters.onnx on the existing ONNX Runtime. No replacement of the installed shared runtime, APK weights, storage migration or signing changes.
- Host checks: actual QuickJS/letters JNI and Sherpa waveform synthesis; Android build and device inference pending. See [integration evidence](docs/releases/viettiny-integration.md).

## 0.13.41 · Build 181 (review)
- Fix the Build 180 Material error attribute and consolidate branch CI into mutually exclusive verification or one signed release assembly, with independent APK/source/runtime artifacts and exact-hash native cache reuse.
- Keep MPV as the only playback clock; replace the residual Media3 Session dependency with Android platform MediaSession. Conservative R8/JNI gates and byte-identical icon deduplication; retire unused CED labels.
- Reuse scoped TLS connections, renderer, glyph state and model-download UI; trim only decoded thumbnail RAM under pressure and avoid repeated display formatting. Preserve signing, model/runtime compatibility, storage, and user data.
- Review-only signed CI authorized on the feature branch. No main merge or release; signed packaging and device regression pending.

## 0.13.40 · Build 180 (review)
- One shared ONNX runtime for Piper TTS, SenseVoice ASR, Silero VAD and offline translation. Retire static Sherpa, CED and Zipformer; retain existing installed data, MPV and Hachimi2. No Rich Transcription or emotion/event filtering.
- Open model actions, import and settings forms directly in host-owned dialogs rather than intermediary pages. Centralize native text inputs, floating labels, placeholders, error and palette states.
- Ordinary integration pushes are code-only; an explicitly approved build marker or workflow dispatch runs the full signed Base build with separate runtime, APK and source artifacts.

## 0.13.39 · Build 179 (review)
- Route dialogs through the Activity window owner, remove direct presentation paths and record invalid-window errors. Resolve Material and custom palette through the same Activity and separate light/dark/AMOLED overrides.
- Reuse navigation, indicator and tab color bindings in preview and actual UI. Remove manual model-in-RAM controls; warm selected translation alongside TTS/ASR and retain it until idle memory pressure or provider change.
- Simplify storage into read-only sizes and one scoped disposable-cache action. Keep persistent translations, ASR, history, account, dictionary, model and runtime data. Maintain cache and migration automatically.
- Trust the exact complete Build 178 runtime hash set for in-place upgrades, without changing native binaries or ABI.

## 0.13.38 · Build 178 (experimental review)
- Add Hachimi2 INT8 Chinese-to-Vietnamese subtitle model registry, independent model downloads and cache profiles.
- Optional shared Sherpa/ONNX Runtime ARM64 pack uses existing MPV C++ runtime; the APK contains only a trusted runtime manifest. Keep the static Sherpa runtime for rollback.
- Preserve online title/comment translation, MPV, signing, and user data. Native runtime, device inference and performance remain review gates.

## 0.13.37 · Build 177 (review)
- Unify history, shelf and appearance preview with the native video card; shared rounded watch progress, responsive list width and scoped watched status across Bilibili/X feeds.
- Native pull-to-refresh uses inactive/armed theme colors; release below threshold cancels.
- Keep a fixed aspect-fit MPV buffer across resize, rotation, mini and PiP; horizontally drag the landscape content pane to hide/reopen its retained page.
- Preserve existing package, signing, playback/runtime and user storage. No Video Card Studio or new dependency.

## 0.13.36 · Build 176 (review)
- Shared Material choice cards and navigation rows; distinct selected state, compact content-height sheets, speed/orientation grids, grouped playback controls and quick settings.
- Subtitle source groups, ASR switches, TTS volume and engine cards, translation target/provider rows, and matching appearance preview.
- Landscape player content sheets occupy the right pane, preserving the video on the left and restoring portrait sheet behavior. No runtime or cache changes.

## 0.13.35 · Build 175 (review)
- Full native appearance preview: player transport, CC/ASR/TTS state/loading and coverage, transcript tabs, browse badges and mini-player, native navigation/settings and real Material sample dialogs. Preview uses local sample data only and rebinds to applied appearance settings.
- Semantic icon packs for settings, consolidated appearance page, explicit light/dark sheets and settings route restoration.
- Editable offline pronunciation dictionary overrides NghiTTS for Vietnamese Piper synthesis; search, add/edit/remove, CSV import/export and restore. Preserve existing runtime, data and cache namespaces.

## 0.13.34 · Build 174 (review)
- Native Java NghiTTS-inspired Vietnamese normalizer and pinned Apache-2.0 dictionary/acronyms, with pronunciation fallback for unknown English words. Applies to the three shared Piper speech paths.
- Expand numbers, dates, times, units, fractions, ranges, currency, percentages, phones and ordinals; protect URLs, IDs, accented words and invalid dates/times. Existing runtime, data, signing and effective-text audio cache keys retained.

## 0.13.33 · Build 173 (review)
- Apply the same Vietnamese speech normalization to playback, editable TTS preview and model preview, preserving existing cache namespaces and keys for unchanged effective text.
- Normalize explicit VND amounts, multiplication and standalone sample symbols; extend mixed-language phonemizer regression coverage. English pronunciation quality still requires model/device verification.

## 0.13.32 · Build 172 (review)
- Shared settings toolbar and content insets; hide browse AppBar without retaining its scrolling offset; configure full-window Material forms before their first frame.
- Inline history switch, quick TTS merge presets with compact custom controls, and editable single-row TTS preview with Vietnamese/English/symbol/mixed examples, shared TTS glyph and cancellable preview.

## 0.13.31 · Build 171
- Shared thumbnail overlay retains all CC, translation and ASR icons; verified Bilibili no-CC label, high-contrast circular cache progress, exact saved ASR window duration coverage, and recent-shelf durations.
- Fix Library overflow layout, direct return to Personal, separated Personal and global settings routes with fixed headers and search.
- Native grouped settings pages, full-window long forms, live caption/mini/theme preview, searchable voice selection and select-and-preview actions, model/account/runtime/storage screens and log filters.

## 0.13.30 · Build 170
- Shared inactive tint for title translation and Pinyin, stable speed slot, distinct narration and original-volume icons.
- Watched and X thumbnail duration in shared video rows, including cached X lists and in-place history updates.
- Account-authorized exclusive Bilibili preview playback with independently validated playable/full timelines, no access bypass or full-history/raw-cache overwrite.

## 0.13.29 · Build 169 (review)
- Single DURL metadata discrepancy with verified playurl/CID is checked by MPV rather than triggering an identical request; truly incomplete media remains rejected.
- Persistent sheet content fits the visible viewport while dragging; transcript sync remains reachable and can target the prior cue in silent gaps.
- Regression fixture for BV1gUCjzoErc and sheet viewport/gap checks.

## 0.13.28 · Build 168 (review)
- Transcript sync follows visible cue geometry regardless of follow/pause state; text-only action restores the current cue.
- Multi-DURL ordered segment lengths form the verified full CID timeline, including explicit MPV EDL durations; no timeline-triggered source re-request for segmented responses.
- Add regression tests for the 6h01m15s fixture and previous UI fixes.

## 0.13.27 · Build 167 (review)
- Real pack-specific disabled glyphs, official Material Pinyin icon, title translation state without a generated slash.
- Visual appearance and player layout editors; JSON reserved for import/export.
- Platform-aware personal page and compact shared settings navigation.
- Preserve MPV, ASR, TTS, package, signing and existing data.

## 0.13.26 · Build 166 (review)
- Native transcript header drag, consistent hit areas, Pinyin strike-through and out-of-view sync action.
- Dynamic UI appearance registry: built-in icon packs, bounded local SVG ZIP imports, palette, presets, per-icon overrides, text modes and loading styles.
- No playback, recognition, synthesis, runtime or existing data migration changes.

## 0.13.25 · Build 165
- Persistent account/CID subtitle metadata, skip repeated confirmed-empty CC queries; manual refresh remains available.
- Show translation badge only for saved translations; use shared video rows for episodes, publication metadata, progress and current episode.
- Restrict persistent sheet expansion to handle; allow downward nested scroll at list top. Restore short-tap transcript seek and native word actions; fix history menu contrast.

## 0.13.24 · Build 164
- Rebuild ASR transcript from saved matching windows on reopen, including cues before resume and outside the live recognition horizon. Keep expired speech out of the TTS queue.

## 0.13.23 · Build 163
- Auto uses configured ASR after CC lookup failure without recording CC absence.
- Retry mismatched MPV video with an alternate DASH representation and bounded signed MP4 recovery. Preserve CID checks and validate known ASR audio duration.

## 0.13.22 · Build 162
- Migrate existing ASR recognition windows and thumbnails' media markers into bounded private persistent storage, preserving keys and explicit clear behavior.
- Recover CC badge from validated raw subtitle cache; render saved ASR and CC independently, show saved translation even without native CC, and refresh badge identity on history/tab changes.
- Preserve missing history identifiers only for compatible video timelines and log recognition-cache restoration after an initial miss.

## 0.13.21 · Build 161
- Recover Bilibili timeline mismatch by re-resolving the canonical view and explicit pagelist CID, then retrying one signed WBI request with BV/AV/CID and unchanged account/quality privileges.
- Keep full API and MPV duration checks; reject truncated responses, conflicting CID, missing recovery duration and unavailable preview/DRM streams.
- Rebind pending subtitles on confirmed timeline changes; invalidate stream descriptors for all qualities of the affected account/video.

## 0.13.20 · Build 160
- Fix empty subtitle source validation and allow manual ASR when original CC is unknown; preserve exclusive CC/ASR selection and distinguish API failure from confirmed absence.
- Support selectable CC language codes beyond the original six, with multilingual API translation where configured.
- Player summary uses two complete title lines, compact author/view/relative-date metadata, round avatar and one action row; title opens a full Material details sheet.
- Show actual comment, transcript cue and series counts; unknown values remain unknown.
- Preserve native MPV, TTS runtime, cache formats, app ID and signing.

## 0.13.19 · Build 159
- Fix clipped titles by measuring wrapping text at its final width, separate from the translation action.
- Remove the redundant manual playback modes and synthetic TTS media clock; retain MPV, background audio, PiP and independent audio/TTS controls.
- Separate CC display and contextual ASR controls, with exclusive source selection, loading indicators, VAD and classifier options in player and transcript.
- Preserve custom UI configuration through migration; maintain CI, package identity, signing and user data.

## 0.13.18 · Build 158
- Standardize quick menus, persistent player sheets, refresh, page swipes, tabs and collapsible headers on official Material/AndroidX components.
- Native text selection actions, vector icon assets, Material settings sliders, switches, checkboxes and progress indicators, shared theme and AndroidX back/inset handling.
- Remove obsolete UI engines and add native UI CI audit, AGENTS contract and updated module boundaries. MPV, speech runtime, data formats and signing configuration unchanged.

## 0.13.17 · Build 157
- Validate DURL segment totals, retry playurl on timeline mismatch, construct validated MPV EDL and decode ASR per segment.
- Unified CC/ASR source selection, per-track raw cache and exact cached-translation badge progress.
- Fix title alignment, drag handle, header loading, personal source selector and per-channel following pagination.
- Combined Material TTS/audio controls; preserve existing runtime, signer and user preferences.


## 0.13.16 (build 156)

- Validate reported Bilibili playurl/DASH/DURL duration against the selected CID; keep the MPV duration guard.
- Persist confirmed supported caption availability (including NONE for 24h), separate original CC and ASR thumbnail badges, suppress automatic ASR after an unverified caption error.
- Player information list with separate title-draggable comment, transcript and episode sheets, sticky quick actions, compact transcript toolbar and top control gradient.
- Reply threads for Bilibili and X, icon list refresh, platform-only header, retained author filters for loaded following-feed items, local search history, and consistent bottom-anchored selection dialogs.

## 0.13.15 (build 155)

- Retain last confirmed thumbnail subtitle/translation and interaction state during refresh; gray crossed CC for confirmed absence of supported original captions.
- Vertical swipe on platform, layout and speed controls; tap opens menu. Hold CC to inspect available subtitle tracks; native dialog contrast follows theme.
- MPV duration mismatch reports stream and metadata durations (identity guard unchanged).

## 0.13.14 (build 154)

- Per-list title translation controls beside layout; shared translator/language preview and long press.
- Related/author Bilibili cards reuse visible subtitle checks; compact search, speed control, swipe choices, immediate theme refresh and tab reselection to top.
- API translation DoH enabled by default with separate opt-out; transcript shows current ASR window and exact in-flight translation batch.

## 0.13.13 (build 153, review)
- Headphone quick action: listen in background; hold to choose video/original audio/TTS independently. Hold TTS to select engine.
- Compact title/social icons, cache-backed thumbnail subtitle/translation icons, title-drag overlay content, stronger seek contrast and mini-player fade.
- Preserve recognized ASR cues and translations across seeks; insert missing earlier cues in timeline order with stale generation rejection.

## 0.13.12
- Optional CED-mini INT8 AudioSet filter on the existing Sherpa JNI runtime; separate verified model download and conservative speech-preserving gate.
- Adaptive Silero speech spans, absolute-window multi-cue ASR cache including silence, deadline-aware translation batches.
- Activity rings on ASR/TTS/translation icons, no transcript loading label, quick voice and live independent video/TTS volume sliders.

## 0.13.11
- Material 3 Compact catalogue and player detail layout, reusable per-item translation actions, loading indicators, axis-locked sheet gestures.
- Player TTS/ASR/translation icon toggles and long-press settings; ASR absolute time windows, multilingual auto language, current-session fallback reconfiguration.

## 0.13.10
- Validate full public HLS/DASH manifests rather than treating partial byte ranges as complete documents. Retain file prefix probes and terminal HTTP 401/403; report sanitized stage, host, referrer-presence and redirect count.

## 0.13.9
- Web Media Resolver v2: bounded same-origin nested HTML frame discovery, explicit media MIME hints, fragment filtering, per-navigation WebView candidate registry and stale selection rejection. Candidates still require independent public VOD validation; 401/403 are terminal.
- Optional public web page handoff userscript; no changes to MPV, narration, model runtimes or player layouts.

## 0.13.8
- Preserve permitted public web document origin during discovery, validation, MPV and file ASR; honor restrictive referrer policies and do not copy cookies or authentication headers. Explicit HTTP 401/403 remains a rejection.

## 0.13.7 (review)
- Native player UI profiles, safe action/gesture bindings and live JSON editor; keep MPV/session and user data.
- Modularize playback/session, shared catalogue, subtitles/narration, preferences/storage, video opening and history boundaries. Recheck account before session handoff and update dynamic voice state live; no new runtime dependency.

Historical summaries only; earlier behavior may have been superseded. See [current architecture](docs/ARCHITECTURE.md) for active contracts, [GitHub Releases](https://github.com/nmd29io/BiliDub/releases) for published builds, and [original extended history](https://github.com/nmd29io/BiliDub/blob/9ba74df56748c0eb387ce4a1f438a9dc524d7dc9/README.md) for detailed pre-v0.12.39 notes.

## v0.13.6
- Restore MPV transport, verified separate runtime installer, direct DASH/audio paths and MPV surface handling from the successful 0.13.4 review. Keep the Media3 Session projection and all shared UI from 0.13.5.

## v0.13.5
- Consolidate Bilibili and X discovery, video lists, author profiles, comments, social actions and player sheets into shared components and platform adapters.
- Add account-scoped confirmed social state, Bilibili favorite-folder selection, three-state player sheets and ASR callback fencing.
- Bilibili history syncs when signed in; X history remains local. Move Library under Personal; keep Media3 and voice runtimes. Main builds upload separate artifacts without publishing a release.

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


## Older versions
See [release reports](docs/releases/) and [full historical changelog](https://github.com/nmd29io/BiliDub/blob/8da30b9e01674ebf4b9ca8d8a34f09c1386ff45a/CHANGELOG.md).
