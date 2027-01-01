# ASR and X

## X
- XSource uses direct guest/session GraphQL; validate public native/unified card/VMAP media and HTTPS MP4 from video.twimg.com. No private media, DRM or third-party proxy.
- XTimeline handles feed/search/profile and related-video ImmersiveMedia. Related videos require a signed-in session, use the post ID and author handle, exclude the playing post and promoted or unavailable video entries, and use bounded cursor paging. Operation discovery reads first-party public viewer metadata only; historical ID fallback is not a guarantee of compatibility. No feed/search substitution.
- Official X WebView login only. Session encrypted separately with Keystore; clear WebView storage on exit. Never send cookies to CDN/ASR or log credentials.
- Public transaction metadata may be cached in RAM; bounded fallback, stop on denial/rate limit. Explicit signed-in interactions require state readback, no automatic mutation retry. Unofficial endpoints can change.

## ASR
- Prefer validated soft subtitles; distinguish confirmed absence from transient errors. Check current resolver for fallback policy.
- Offline Sherpa or explicitly configured HTTPS OpenAI-compatible transcription API (16 kHz mono WAV multipart); no automatic remote fallback. Endpoint-bound encrypted key.
- MediaExtractor/MediaCodec decode source audio, not microphone/TTS. Bilibili HTTPS Range 206 validated, four 256 KiB RAM blocks. Windows up to 4 s, lookahead 18 s, one worker, no disk PCM.
- Optional Silero VAD trims outer silence and skips non-speech; preserve timestamps. Missing/error VAD falls back to ASR. Segment timing, not word alignment.
- Seek invalidates old generations and cancels requests. Skip expired cues; never block playback. Cache by account/media/model/language/window. Align windows to absolute 4-second boundaries for stable seeks. SenseVoice uses its emitted language in Auto mode; auto API requests omit the language hint (use returned language when available). Legacy model selections migrate to SenseVoice; explicit languages and API settings are preserved.
- Shared Sherpa 2.0.4 / ONNX Runtime, verified ARM64 JNI, separate from Base APK; prepare JVM jar with tools/prepare-sherpa.py. Preserve upstream license.

## Verification
Device JNI, decoding, CDN, lead/lag, pause/seek/PiP and CPU/RAM require ARM64 testing. No guaranteed realtime.
[Full design and upstream references](https://github.com/nmd29io/BiliDub/blob/8da30b9e01674ebf4b9ca8d8a34f09c1386ff45a/docs/ASR-X.md).
