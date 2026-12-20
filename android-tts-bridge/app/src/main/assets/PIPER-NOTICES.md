# Piper native integration / third-party notices

BiliDub 0.7.0 Review adds a local JNI adapter to the Piper native engine.
The two native libraries and compiled espeak-ng-data originate unmodified
from the upstream piper-app-android Android 1.1 build (0295dce), release:
https://github.com/piper-tts-apps/piper-app-android/releases/tag/latest
APK: piper-android-1.1-0295dce.apk
SHA-256: 5e99e1fe3a4e36983f924e68ef05396bdddb31777efb817ea70f00a0d186518e

Upstream source and build scripts:
- Android application (GPL-3.0): https://github.com/piper-tts-apps/piper-app-android/tree/0295dce348eccc693ad1afae9574540fb3198f13
- Kotlin native bridge (GPL-3.0): https://github.com/piper-tts-apps/piper-kotlin
- Piper core (GPL-3.0): https://github.com/OHF-Voice/piper1-gpl
- eSpeak-NG (GPL-3.0-or-later): https://github.com/espeak-ng/espeak-ng
- ONNX Runtime (MIT): https://github.com/microsoft/onnxruntime
- GPL license text: https://www.gnu.org/licenses/gpl-3.0.txt

The JNI adapter is built against the method signatures in the above APK.
No model weights are bundled. Imported model weights and configs retain
their own licenses, which must be checked before redistribution.
This is a review build for the user's personal evaluation. Public
redistribution of the combined app requires satisfying applicable GPL
corresponding-source and licensing obligations for all combined components.
The linked projects provide upstream sources; the source archive here
contains the BiliDub integration and a verified binary staging script,
not a complete native dependency source snapshot.
