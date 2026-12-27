# BiliDub / PiliBabel integration preview
This is an isolated experimental integration, not a replacement for BiliDub 0.13.6.

## Upstream audit
Pin [SiqYin/PiliBabel 3.11.3](https://github.com/SiqYin/PiliBabel/tree/89d2622b9f27dc756f4904ac3b82d79bd79344a4), GPL-3.0.
Source inspected, not runtime-tested. The upstream Flutter app provides the following components:

| Responsibility | Actual upstream source | Decision |
|---|---|---|
| Feed / navigation | `lib/pages/home`, `lib/pages/main` | Reuse Flutter screens |
| Cards | `lib/common/widgets/video_card/video_card_v.dart`, `video_card_h.dart` | Reuse both layouts |
| History, profile, favorites | `lib/pages/history`, `lib/pages/mine`, `lib/pages/fav` | Reuse upstream Bilibili implementations |
| MPV playback / seek / buffering | `lib/plugin/pl_player/controller.dart` | Use the one existing media_kit player |
| Mini-player and PiP | `lib/common/widgets/pip_mini_video_content.dart` | Keep upstream lifecycle; TTS continuity not device-tested |
| Video / source subtitles | `lib/pages/video/controller.dart`, `lib/http/video.dart` | Reuse raw VTT / CID-scoped source lookup and timeline sanitizer |
| Like / save / share | `lib/pages/video/introduction/ugc/view.dart` | Keep upstream actions; add only an opt-in narration action |

## Boundary
Flutter owns source resolution, UI and the media clock. BiliDub's unmodified
Java Playback, AdaptiveDubScheduler, SpeechSync, TrackInfo, AudioOutput,
Softsub and support classes own the narration timeline and synthesis queue.
The small FlutterDubTimeline adapter validates source identity and rejects
stale token callbacks; BiliDubLink observes the current MPV clock every 200 ms,
with one request in flight and explicit seek boundaries. Translation uses the
existing Index provider and Android TTS renders Vietnamese audio. No second
MPV engine is launched. Narration is opt-in; clicking TTS again stops it.

The source overlay is reproducible; the large upstream tree is not duplicated
in the production repository. The prepared project retains upstream licensing
and attribution and includes the adapter source.

## Prepare / CI
```sh
git clone https://github.com/SiqYin/PiliBabel.git
git -C PiliBabel checkout --detach 89d2622b9f27dc756f4904ac3b82d79bd79344a4
python3 rewrite/pilibabel/prepare.py PiliBabel
```
The checkout must be clean and at the exact pin. Build requires upstream Flutter
3.47.2 and SDK patches (`lib/scripts/patch.ps1 android`), Android SDK 37 and
its declared NDK. CI runs the scheduler regressions and adapter identity test,
then attempts a separate ARM64 debug APK and uploads the prepared source ZIP.
No release or production signing. Debug application ID is
`io.nmd29.bilidub.flutterpreview.debug`, not the production application ID.

## Limits of this first integration
- Bilibili UGC videos with validated Chinese/Vietnamese source subtitle only.
  No ASR fallback, X, web or PGC/Bangumi narration yet.
- No Piper/Sherpa, custom providers, persisted narration cache, voice settings,
  advanced context/merged cues, video slowdown or ducking integration yet.
- Does not migrate BiliDub accounts, history, settings, downloaded models, or
  signature; the current installation is untouched. Upstream Bilibili login
  is independent. Existing production feature set remains on main.
- Same-source player reinitialization or subtitle-generation change can stop
  narration. Runtime, PiP/background and gesture behavior need device tests.
- Need to add shared platform-neutral source models and X adapter to the new UI,
  migrate the rest of BiliDub services, remove unnecessary upstream dependencies,
  localize UI and measure APK size before considering replacing production.
