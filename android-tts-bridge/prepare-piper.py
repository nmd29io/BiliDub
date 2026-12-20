#!/usr/bin/env python3
"""Stage the upstream Piper ARM64 native runtime and eSpeak data for Gradle."""
import hashlib, pathlib, shutil, sys, urllib.request, zipfile
URL="https://github.com/piper-tts-apps/piper-app-android/releases/download/latest/piper-android-1.1-0295dce.apk"
SHA="5e99e1fe3a4e36983f924e68ef05396bdddb31777efb817ea70f00a0d186518e"
root=pathlib.Path(__file__).resolve().parent
apk=pathlib.Path(sys.argv[1]) if len(sys.argv)>1 else root/"piper-upstream.apk"
if not apk.is_file():
    with urllib.request.urlopen(URL) as src, apk.open("wb") as dst: shutil.copyfileobj(src,dst)
with apk.open("rb") as f:
    h=hashlib.sha256()
    for block in iter(lambda:f.read(1024*1024),b""):h.update(block)
if h.hexdigest()!=SHA: raise SystemExit("Unexpected upstream APK digest")
dest=root/"app"/"src"/"full"
with zipfile.ZipFile(apk) as z:
    for item in z.infolist():
        name=item.filename
        if name in ("lib/arm64-v8a/libpiper_jni.so","lib/arm64-v8a/libonnxruntime.so"):
            target=dest/"jniLibs"/name.removeprefix("lib/")
        elif name.startswith("assets/espeak-ng-data/") and not item.is_dir():
            if pathlib.Path(name).name in ("ru_dict","fo_dict","ps_dict"): continue
            target=dest/name
        else: continue
        if not target.resolve().is_relative_to(dest.resolve()): raise SystemExit("Invalid archive path")
        target.parent.mkdir(parents=True,exist_ok=True)
        with z.open(item) as src,target.open("wb") as dst:shutil.copyfileobj(src,dst)
shutil.copy2(root.parent/"PIPER-NOTICES.md",dest/"assets"/"PIPER-NOTICES.md")
print("Piper native runtime staged (ARM64).")
