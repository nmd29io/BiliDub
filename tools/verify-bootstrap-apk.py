"""Require the exact unsigned APK ZIP entry payloads in a pre-signed APK."""
import re
import sys
import zipfile
with zipfile.ZipFile(sys.argv[1]) as built, zipfile.ZipFile(sys.argv[2]) as signed:
    assert built.testzip() is None and signed.testzip() is None, "Broken APK"
    assert len(built.namelist()) == len(set(built.namelist()))
    assert len(signed.namelist()) == len(set(signed.namelist()))
    original = set(built.namelist())
    extras = set(signed.namelist()) - original
    assert original <= set(signed.namelist()), "Missing APK entry"
    assert all(re.fullmatch(r"META-INF/(?:MANIFEST\.MF|[A-Z0-9_-]+\.(?:SF|RSA|DSA|EC))", n) for n in extras), "Unexpected APK entry"
    for name in original:
        assert built.read(name) == signed.read(name), "APK payload mismatch: " + name
print("PASS pre-signed bootstrap payload matches CI build")
