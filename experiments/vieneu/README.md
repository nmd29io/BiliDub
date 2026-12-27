# VieNeu Nano / one-runtime experiment

This branch is independent from the 0.13.4 MPV review. It does not change the app's runtime installation, dependencies, installed voices, or release version.

## Evidence and scope

- VieNeu source at 63aead5deb7b21c1301c6e4dcd6be1edf19a1bbb: [Nano](https://github.com/pnnbao97/VieNeu-TTS/blob/63aead5deb7b21c1301c6e4dcd6be1edf19a1bbb/src/vieneu/v3nano.py), [Turbo](https://github.com/pnnbao97/VieNeu-TTS/blob/63aead5deb7b21c1301c6e4dcd6be1edf19a1bbb/src/vieneu/_v3_turbo_engine/onnx_runtime_lite.py), [G2P](https://github.com/pnnbao97/VieNeu-TTS/blob/63aead5deb7b21c1301c6e4dcd6be1edf19a1bbb/src/vieneu_utils/phonemize_text.py).
- [Nano bundle](https://huggingface.co/pnnbao-ump/VieNeu-TTS-v3-Nano/tree/58743fb) is Apache-2.0. Four graphs total roughly 282 MB, separate voice/config assets; cloning graphs not needed. Turbo needs backbone prefill/decode with KV state, acoustic cached decoder and MOSS codec; it is a separate implementation, not compatible with Nano/VITS.
- [Sherpa v2.0.4](https://github.com/k2-fsa/sherpa-onnx/tree/4d40f91e0ddedf4bc7937aee5a2ca5862785a745) supports VITS, Pocket and other model-specific engines, no Nano/Turbo config. BiliDub pins a statically linked JNI AAR. Its linker version script exports Java_com_k2fsa_sherpa_onnx* only; do not assume a public OrtGetApiBase from the installed library.
- The prototype adds a JNI translation unit to the existing Sherpa target. It invokes four sessions via the same linked ORT library (not one inference session shared across different models). ASR/VAD/Piper ABI remains unchanged. Experimental Java wrapper accepts precomputed phoneme IDs and preset arrays. It is not registered with the app's TTS provider list.

## Checks

Host CI downloads the pinned ORT build used by Sherpa (SHA256 checked), real Nano graphs and preset, prepares fixed phoneme IDs, and tests 8/16 steps with finite nonzero output. Host RTF is not a phone benchmark. Android CI rebuilds the pinned Sherpa checkout in static mode and verifies new JNI symbols plus absence of a separate ORT dependency. Neither test proves Android inference or quality. No artifacts are published or used by the app.

## Remaining before app integration

Implement/verify sea-g2p Vietnamese/English normalization and tokenization on Android, trim/fade/chunk behavior, match output against upstream for deterministic latent input, model manifest hashes/license notices and memory lifecycle, JNI exception/cancellation policy, audio cache keys and TTS scheduler integration. A new compatible signed/verified Sherpa runtime artifact would be required without redownloading Piper/ASR weights. Measure RTF, RAM and battery on Pixel 4a. Do not distribute replacement libraries before ABI regression tests and user approval. Turbo is deferred until Nano is proven.

## Text frontend follow-up (experimental)

Pin SEA-G2P 0.13.1 at `5d805f484a5c4ec1c91b72a3ebcb65f76f64777b` (Apache-2.0). Its C ABI and mmap dictionary normalize Vietnamese/English, dates, times, numbers and units without Python or another inference runtime. The native bridge uses standard UTF-8 bytes, versioned preset metadata derived from the official graphs' config, and a bounded phoneme-ID sequence. CI tests raw text through four real Nano graphs and cross-links the static Rust frontend into the same Sherpa JNI library, comparing the old exported JNI API. No app runtime selection, signed runtime delivery, or Turbo engine is claimed by this step.

## Turbo INT8 follow-up (independent host probe)

`experiment/vieneu-turbo-sherpa` tests the official `onnx_int8` V3 Turbo export at HF revision `b5daee7` (Apache-2.0). The same pinned ORT version runs prefill, backbone and local acoustic KV and incremental MOSS decoder (25-frame windows; no full-audio codec fallback). The prepare script generates one preset prompt from the official tokenizer/head weights; C++ generates audio codes and PCM. This is not a production tokenizer, voice selector, streaming narration provider, Android runtime or deployment. The test resolves/logs the upstream codec revision; must pin hashes and source/license before distributing. V4 is proprietary/API only per the official README and is not an offline ONNX target.
