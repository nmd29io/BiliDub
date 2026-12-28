"""Extract the pinned Sherpa JVM API, redirecting JNI load to the verified local runtime.
Only the recognizer/stream, TTS, VAD and audio-tagging classes change; the JNI ABI and names stay intact.
"""
import hashlib, io, sys, zipfile
from pathlib import Path
src, dst = map(Path, sys.argv[1:])
assert hashlib.sha256(src.read_bytes()).hexdigest() == "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087"
prefix = "com/k2fsa/sherpa/onnx/"
names = {prefix + x + ".class" for x in ("OfflineRecognizer", "OfflineStream", "OnlineRecognizer", "OnlineStream", "Vad", "OfflineTts", "AudioTagging")}
old, new = b"java/lang/System", b"io/nmd29/wvttsbridge/SherpaLoader"
with zipfile.ZipFile(src) as aar, zipfile.ZipFile(io.BytesIO(aar.read("classes.jar"))) as jar, zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED) as out:
    for name in jar.namelist():
        if not name.startswith(prefix) or not name.endswith(".class"): continue
        data = jar.read(name)
        if name in names:
            # Pin and verify exact CONSTANT_Utf8 entry and its sole expected Java System method.
            needle = len(old).to_bytes(2, "big") + old
            assert data.count(needle) == 1 and b"loadLibrary" in data
            data = data.replace(needle, len(new).to_bytes(2, "big") + new)
            names.remove(name)
        out.writestr(name, data)
    assert not names
