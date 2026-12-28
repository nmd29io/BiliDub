# Player UI config v1
Open the player gear → Giao diện động · JSON. The editor shows the complete
current schema; copy, edit, paste and apply. The built-in default is canonical
in PlayerUiConfig.DEFAULT. No APK build for supported adjustments.

Profiles: portrait/fullscreen have `left`, `right`, `bottom` ordered arrays of
component IDs. Mini and floating have `bottom` arrays. E.g. replace only
portrait.bottom with:
```json
["play","back10","forward10","time","space","quality","fullscreen"]
```
Keep settings in either top group or bottom; play always present. Mini and
floating require play and close. Time, space and quality are bottom-only.
Optional button overrides, e.g.:
```json
"buttons": {
  "captions": {"click":["captions"],"hold":["transcript"],"when":"always"},
  "volume": {"click":["volume"],"when":"ready"}
}
```
Use these as properties inside the entire JSON, not standalone files.
See inventory in [release notes](releases/v0.13.7.md).
Gesture keys: tap, doubleLeft, doubleRight, doubleCenter (action arrays);
hold, swipe, pinch (booleans). Empty array disables a nonessential binding.
Default tap toggles controls; left/right double tap seeks ±10s; center toggles
playback. Pinch/hold/swipe keep native semantics, not arbitrary action scripts.

The default portrait/fullscreen top groups have up to six controls in total. TTS (ttsMute), ASR (asrToggle) and translation (translateToggle) toggle on tap; hold opens ttsVoice, asrOptions and translationOptions. TTS mute also skips unnecessary synthesis, while preserving translation. Default legacy layouts migrate; customized layouts remain intact. Playback, network and TTS providers remain native; config cannot
implement new APIs, change subtitle parsing, modify services or execute code.
To recover, use Mặc định → Áp dụng; invalid imported configurations are not
persisted. Native dialogs, detail content, sheet layout, PiP system actions,
seek rail and actual gesture thresholds are outside this first schema.
