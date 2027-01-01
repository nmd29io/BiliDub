"""Strict package verifier regression: mocked ELF inspection, real ZIP/hash and voice extraction."""
import pathlib, struct, subprocess, sys, tempfile, zipfile
root=pathlib.Path(__file__).resolve().parents[1]
verifier=root/'tools/verify-speech-runtimes.py'
with tempfile.TemporaryDirectory() as d:
    d=pathlib.Path(d)
    for kind,files in {'tinyasr':['libbilidub-tinyasr.so','silero_vad.onnx'],'donglao':['libbilidub-donglao.so','sea_g2p.bin','bich-tinh.f32']}.items():
        (d/kind).mkdir()
        for f in files:(d/kind/f).write_bytes(f.encode())
    dummy=d/'readelf'
    dummy.write_text('''#!/usr/bin/env python3
import sys
if '-h' in sys.argv: print('AArch64')
elif '-l' in sys.argv: print('  LOAD 0x000000 0x000000 0x000000 0x100 0x100 R E 0x4000')
elif '-d' in sys.argv: print('Shared library: [libc.so]')
else:
    tiny='tinyasr' in sys.argv[-1]
    owner='subtitle_1asr_TinyAsrRuntime' if tiny else 'runtime_DongLaoRuntime'
    for method in ('Open','Decode' if tiny else 'Synthesize','Close'): print('Java_io_nmd29_wvttsbridge_'+owner+'_native'+method)
''')
    dummy.chmod(0o755)
    base=[sys.executable,str(verifier),str(d),str(dummy)]
    subprocess.run(base+['--pack'],check=True,capture_output=True)
    subprocess.run(base,check=True,capture_output=True)
    archive=d/'BiliDub-tinyasr-arm64.zip'
    with zipfile.ZipFile(archive,'a') as z:z.writestr('../extra','bad')
    assert subprocess.run(base,capture_output=True).returncode!=0
    subprocess.run(base+['--pack'],check=True,capture_output=True)
    (d/'donglao/sea_g2p.bin').write_bytes(b'corrupt')
    assert subprocess.run(base,capture_output=True).returncode!=0
    # NPY fixture: one official-format row of 64 f32 values, all finite.
    h=str({'descr':'<f4','fortran_order':False,'shape':(1,64)}).encode()+b'\n'
    payload=struct.pack('<64f',*([0.25]*64))
    npz=d/'voices.npz';result=d/'voice.f32'
    with zipfile.ZipFile(npz,'w') as z:z.writestr('bich-tinh.npy',b'\x93NUMPY\x01\x00'+struct.pack('<H',len(h))+h+payload)
    subprocess.run([sys.executable,str(root/'tools/speech-runtimes/extract-voice.py'),str(npz),str(result)],check=True)
    assert result.read_bytes()==payload
    # Official upstream API clips long prompts. Test both NPY layouts and
    # ensure row/column values, rather than contiguous bytes, are preserved.
    for fortran in (False,True):
        rows,cols=70,64
        h=str({'descr':'<f4','fortran_order':fortran,'shape':(rows,cols)}).encode()+b'\n'
        value=lambda row,col:float(row*cols+col)
        ordered=[value(row,col) for col in range(cols) for row in range(rows)] if fortran else [value(row,col) for row in range(rows) for col in range(cols)]
        payload=struct.pack('<'+str(rows*cols)+'f',*ordered)
        with zipfile.ZipFile(npz,'w') as z:z.writestr('bich-tinh.npy',b'\x93NUMPY\x01\x00'+struct.pack('<H',len(h))+h+payload)
        subprocess.run([sys.executable,str(root/'tools/speech-runtimes/extract-voice.py'),str(npz),str(result)],check=True)
        expected=struct.pack('<'+str(62*cols)+'f',*[value(row,col) for row in range(62) for col in range(cols)])
        assert result.read_bytes()==expected
print('PASS speech runtime package digest/path tamper rejection and voice format extraction (mock ELF inspection)')
