"""Smoke-test the pinned dictionary ranges without installing or executing any Piper binary."""
import hashlib, re, struct, subprocess, sys, zlib
from pathlib import Path
work, src = map(Path, sys.argv[1:])
code = src.read_text()
url = re.search(r'URL="(https://github.com/piper-tts-apps/[^"]+)"', code)[1]
manifest = Path(__file__).resolve().parents[2]/'android-tts-bridge/app/src/main/assets/piper-runtime-0295dce.tsv'
entries = {}
for row in manifest.read_text().splitlines():
    name, size, sha = row.split('\t')
    if name.startswith('assets/espeak-ng-data/'):
        entries[name] = (int(size), sha)
for start, end, digest in re.findall(r'new Range\((\d+),(\d+),"([0-9a-f]{64})"\)', code):
    data = subprocess.check_output(['curl','--retry','2','-fsSL','--max-time','90','--range',start+'-'+end,url])
    if len(data) == 126796105:
        data = data[int(start):int(end)+1]
    assert hashlib.sha256(data).hexdigest() == digest, start
    i = 0
    while data[i:i+4] == b'PK\x03\x04':
        _, _, flags, method, _, _, _, n, size, k, extra = struct.unpack_from('<I5H3I2H',data,i)
        name = data[i+30:i+30+k].decode()
        i += 30+k+extra
        assert name in entries and '..' not in Path(name).parts and method in (0,8)
        if flags & 8:
            assert method == 8
            d = zlib.decompressobj(-15)
            raw = d.decompress(data[i:])
            i = len(data)-len(d.unused_data)
            i += 16 if data[i:i+4]==b'PK\x07\x08' else 12
        else:
            raw = data[i:i+n] if not method else zlib.decompress(data[i:i+n],-15)
            i += n
        assert entries.pop(name) == (len(raw), hashlib.sha256(raw).hexdigest()), name
        target=work/name
        target.parent.mkdir(exist_ok=True,parents=True)
        target.write_bytes(raw)
assert not entries, list(entries)[:3]
print('PASS verified compact eSpeak dictionary ranges')
