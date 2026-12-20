"""Verify APK runtime package resources against a known working reference."""
import sys,zipfile
if len(sys.argv)!=3:
    raise SystemExit("usage: apk-runtime-test.py REFERENCE.apk CANDIDATE.apk")
with zipfile.ZipFile(sys.argv[1]) as old,zipfile.ZipFile(sys.argv[2]) as new:
    assert new.testzip() is None
    runtime=lambda name: name.startswith(("lib/","assets/","kotlin/","okhttp3/","META-INF/services/"))
    baseline={i.filename:i.CRC for i in old.infolist() if runtime(i.filename)}
    candidate={i.filename:i.CRC for i in new.infolist() if runtime(i.filename)}
    assert all(candidate.get(k)==v for k,v in baseline.items()), "existing runtime resource changed"
    assert set(candidate)-set(baseline) <= {"okhttp3/internal/publicsuffix/NOTICE"}, "unexpected runtime resource"
    for path in ("okhttp3/internal/publicsuffix/publicsuffixes.gz",
                 "META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory",
                 "META-INF/services/kotlinx.coroutines.CoroutineExceptionHandler",
                 "kotlin/kotlin.kotlin_builtins"):
        assert path in candidate and new.getinfo(path).file_size>0, path
    print("PASS identical runtime assets, libraries, Kotlin, OkHttp and coroutine service resources:",len(candidate))
