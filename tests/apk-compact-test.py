"""Checks that the compact APK can recover every byte of original runtime resources."""
import sys,zipfile
old,new,extra=sys.argv[1:]
with zipfile.ZipFile(old) as a,zipfile.ZipFile(new) as b,zipfile.ZipFile(extra) as c:
    assert b.testzip() is None and c.testzip() is None
    runtime=lambda i:i.filename.startswith(("lib/","assets/","kotlin/","okhttp3/","META-INF/services/"))
    baseline={i.filename:(i.CRC,i.file_size) for i in a.infolist() if runtime(i)}
    current={i.filename:(i.CRC,i.file_size) for i in b.infolist() if runtime(i)}
    optional={"assets/espeak-ng-data/"+i.filename:(i.CRC,i.file_size) for i in c.infolist()}
    assert set(optional)=={"assets/espeak-ng-data/"+n for n in ("ru_dict","fo_dict","ps_dict")}
    assert not set(current)&set(optional)
    assert baseline=={**current,**optional}
    assert all(i.compress_type==zipfile.ZIP_DEFLATED for i in b.infolist() if i.filename.startswith("lib/"))
    print("PASS bytes of all native libraries unchanged, optional dictionaries recover exactly, compressed ARM64 APK")
