#!/usr/bin/env python3
"""Verify the separate QuickJS runtime artifact and the signed APK's hash input."""
from pathlib import Path
import hashlib, re, struct, sys, zipfile

def verify(pack: Path):
    expected=(pack/'viettiny-quickjs-sha256.txt').read_text().strip()
    assert re.fullmatch(r'[0-9a-f]{64}',expected)
    with zipfile.ZipFile(pack/'BiliDub-viettiny-quickjs-arm64.zip') as z:
        assert z.namelist()==['libbilidub-viettiny.so']
        entry=z.infolist()[0]
        assert 64 <= entry.file_size <= 4*1024*1024 and z.testzip() is None
        lib=z.read(entry)
        assert lib[:6]==b'\x7fELF\x02\x01' and struct.unpack_from('<H',lib,18)[0]==183,'Not AArch64 ELF'
        assert hashlib.sha256(lib).hexdigest()==expected,'QuickJS digest mismatch'
        for symbol in ('Open','Read','Close'):
            assert ('Java_io_nmd29_wvttsbridge_runtime_VietTinyText_native'+symbol).encode() in lib,'Missing JNI '+symbol
    assert (pack/'QuickJS-LICENSE.txt').stat().st_size>0

if __name__=='__main__':
    verify(Path(sys.argv[1]))
    print('PASS separate QuickJS runtime ZIP, ABI and SHA-256')
