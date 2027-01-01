"""Create or independently verify strict, digest-bound runtime ZIPs and ARM64 ELF ABI."""
import hashlib, pathlib, re, subprocess, sys, zipfile
root=pathlib.Path(sys.argv[1])
readelf=sys.argv[2]
pack='--pack' in sys.argv
specs={
    'tinyasr':('libbilidub-tinyasr.so','silero_vad.onnx'),
    'donglao':('libbilidub-donglao.so','sea_g2p.bin','bich-tinh.f32'),
}
for key,files in specs.items():
    folder=root/key
    manifest=root/(key+'-runtime-sha256.txt')
    archive=root/('BiliDub-'+key+'-arm64.zip')
    lines=[]
    lib=folder/files[0]
    inspect=lambda *args:subprocess.check_output([readelf,*args,str(lib)],text=True)
    assert 'AArch64' in inspect('-h')
    loads=[line.split()[-1] for line in inspect('-l','--wide').splitlines() if line.lstrip().startswith('LOAD ')]
    assert loads and all(int(alignment,16)>=16384 for alignment in loads),loads
    needed=set(re.findall(r'Shared library: \[([^]]+)\]',inspect('-d')))
    assert needed <= {'libc.so','libm.so','libdl.so','liblog.so','libandroid.so','libatomic.so'},needed
    owner='subtitle_1asr_TinyAsrRuntime' if key=='tinyasr' else 'runtime_DongLaoRuntime'
    methods=('Open','Decode','Close') if key=='tinyasr' else ('Open','Synthesize','Close')
    expected={'Java_io_nmd29_wvttsbridge_'+owner+'_native'+m for m in methods}
    assert set(re.findall(r'Java_io_nmd29_wvttsbridge_[A-Za-z0-9_]+',inspect('--dyn-syms','--wide')))==expected
    total=0
    for name in files:
        f=folder/name
        data=f.read_bytes()
        assert data
        total+=len(data)
        lines.append(f'{hashlib.sha256(data).hexdigest()} {len(data)} {name}\n')
    assert total<=96*1024*1024
    if pack:
        manifest.write_text(''.join(lines))
        with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
            for name in files:z.write(folder/name,name)
    assert manifest.read_text()==''.join(lines)
    with zipfile.ZipFile(archive) as z:
        assert sorted(z.namelist())==sorted(files)
        for name in files:
            assert z.read(name)==(folder/name).read_bytes()
    print(key,total,'bytes verified')
