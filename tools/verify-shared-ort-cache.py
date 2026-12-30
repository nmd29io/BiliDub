#!/usr/bin/env python3
"""Reuse only the exact previously approved native pack, never trust a cache's self-hash."""
import hashlib
import json
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TRUSTED = ROOT / 'android-tts-bridge/app/src/main/assets/shared-ort-compat-178.json'
LIBRARIES = {'libonnxruntime.so', 'libsherpa-onnx-jni.so', 'libbilidub-mt.so'}
NOTICES = {'ONNX-Runtime-LICENSE.txt', 'ONNX-Runtime-ThirdPartyNotices.txt',
           'SentencePiece-LICENSE.txt', 'Sherpa-ONNX-LICENSE.txt', 'source-revisions.txt'}

def verify(pack, trusted=TRUSTED):
    pack = Path(pack)
    trusted = json.loads(Path(trusted).read_text())
    manifest = json.loads((pack / 'shared-ort-manifest.json').read_text())
    if trusted.get('abi') != 'sherpa-2.0.4-mt-v1' or manifest != trusted:
        raise ValueError('Cache manifest is not the preapproved compatibility manifest')
    if set(trusted['files']) != LIBRARIES:
        raise ValueError('Unexpected runtime library set')
    with zipfile.ZipFile(pack / 'BiliDub-shared-ort-arm64.zip') as z:
        if len(z.namelist()) != len(LIBRARIES) or set(z.namelist()) != LIBRARIES:
            raise ValueError('Unexpected ZIP entries')
        for name, digest in trusted['files'].items():
            if not re.fullmatch(r'[a-f0-9]{64}', digest):
                raise ValueError('Invalid pinned digest')
            info = z.getinfo(name)
            if not 0 < info.file_size <= 128 * 1024 * 1024:
                raise ValueError('Unexpected library size')
            sha = hashlib.sha256()
            with z.open(info) as source:
                while block := source.read(1024 * 1024):
                    sha.update(block)
            if sha.hexdigest() != digest:
                raise ValueError('Runtime hash mismatch: ' + name)
    notices = pack / 'notices'
    if {p.name for p in notices.iterdir()} != NOTICES:
        raise ValueError('Missing or unexpected runtime notices')
    for name in NOTICES:
        if not (notices/name).is_file() or not (notices/name).stat().st_size:
            raise ValueError('Empty runtime notice: ' + name)

if __name__ == '__main__':
    try:
        verify(sys.argv[1])
    except (OSError, ValueError, KeyError, zipfile.BadZipFile) as exc:
        print(f'Runtime cache rejected: {exc}', file=sys.stderr)
        sys.exit(1)
    print('PASS immutable preapproved runtime bytes and required notices')
