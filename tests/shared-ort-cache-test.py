"""Cache acceptance cannot be based on a manifest supplied by the cache itself."""
import hashlib, importlib.util, json, tempfile, zipfile
from pathlib import Path
root=Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('verify_cache',root/'tools/verify-shared-ort-cache.py')
mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod)
with tempfile.TemporaryDirectory() as td:
    p=Path(td); pack=p/'pack';pack.mkdir()
    libs={n:n.encode() for n in mod.LIBRARIES}
    manifest={'abi':'sherpa-2.0.4-mt-v1','files':{n:hashlib.sha256(b).hexdigest() for n,b in libs.items()}}
    trusted=p/'trusted.json';trusted.write_text(json.dumps(manifest))
    m=pack/'shared-ort-manifest.json';m.write_text(json.dumps(manifest))
    notices=pack/'notices';notices.mkdir()
    for n in mod.NOTICES:(notices/n).write_text('license')
    archive=pack/'BiliDub-shared-ort-arm64.zip'
    def write(values):
        with zipfile.ZipFile(archive,'w') as z:
            for n,b in values.items():z.writestr(n,b)
    def reject():
        try:mod.verify(pack,trusted)
        except (ValueError,OSError):return
        raise AssertionError('Tampered cache accepted')
    write(libs);mod.verify(pack,trusted)
    bad=dict(libs);bad['libbilidub-mt.so']=b'changed'
    write(bad);reject()
    forged={'abi':manifest['abi'],'files':{n:hashlib.sha256(b).hexdigest() for n,b in bad.items()}}
    m.write_text(json.dumps(forged));reject()
    m.write_text(json.dumps(manifest));write({**libs,'unexpected.so':b'bad'});reject()
    write(libs);(notices/'source-revisions.txt').unlink();reject()
print('PASS runtime cache rejects altered ZIP, self-signed manifest, extra files and missing notices')
