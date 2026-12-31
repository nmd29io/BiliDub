"""Fail closed on corrupt archive, incorrect architecture, digest or extra file."""
import hashlib, importlib.util, pathlib, struct, sys, tempfile, zipfile
sys.dont_write_bytecode=True
root=pathlib.Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('verify',root/'tools/verify-viettiny-runtime.py')
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
with tempfile.TemporaryDirectory() as temp:
    pack=pathlib.Path(temp);z=pack/'BiliDub-viettiny-quickjs-arm64.zip';digest=pack/'viettiny-quickjs-sha256.txt'
    elf=bytearray(64);elf[:6]=b'\x7fELF\x02\x01';struct.pack_into('<H',elf,18,183)
    elf+=b'\0'.join(('Java_io_nmd29_wvttsbridge_runtime_VietTinyText_native'+s).encode() for s in ['Open','Read','Close'])
    (pack/'QuickJS-LICENSE.txt').write_text('MIT')
    def write(payload,extra=False):
        with zipfile.ZipFile(z,'w') as a:
            a.writestr('libbilidub-viettiny.so',payload)
            if extra:a.writestr('../other.so',b'bad')
    def rejected():
        try:m.verify(pack)
        except AssertionError:return
        raise AssertionError("Tampered QuickJS runtime accepted")
    digest.write_text(hashlib.sha256(elf).hexdigest()+'\n');write(elf);m.verify(pack)
    write(elf,True);rejected()
    write(elf+b'x');rejected()
    struct.pack_into('<H',elf,18,62)
    digest.write_text(hashlib.sha256(elf).hexdigest()+'\n');write(elf);rejected()
print('PASS QuickJS runtime pack tamper and ABI checks')
