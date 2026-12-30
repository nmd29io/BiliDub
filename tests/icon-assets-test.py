"""All built-in icon variants still resolve; exact duplicates share one packaged asset."""
import hashlib, json, re
from pathlib import Path
root = Path(__file__).resolve().parents[1] / 'android-tts-bridge/app/src/main/assets/iconpacks'
referenced = set()
payloads = {}
count = 0
fingerprint = hashlib.sha256()
for manifest in sorted(root.glob('*/manifest.json')):
    icons = json.loads(manifest.read_text())['icons']
    for ident, value in sorted(icons.items()):
        if re.fullmatch(r'shared/[a-f0-9]{16}\.svg', value):
            path = root / value
        else:
            assert value == ident + '.svg', (manifest, value)
            path = manifest.parent / value
        content = path.read_bytes()
        digest = hashlib.sha256(content).hexdigest()
        assert digest not in payloads or payloads[digest] == path, path
        if path.parent.name == 'shared':
            assert path.stem == digest[:16], path
        referenced.add(path)
        payloads[digest] = path
        fingerprint.update((manifest.parent.name+'/'+ident+'\0').encode())
        fingerprint.update(bytes.fromhex(digest))
        count += 1
assert referenced == set(root.rglob('*.svg')), 'Unreferenced icon asset'
assert count == 221 and len(payloads) == 178, (count, len(payloads))
# Guard this migration against visual changes to the 221 resolved SVGs.
# Update deliberately when introducing a new icon design or pack.
assert fingerprint.hexdigest() == 'd9e6f57fc746e4266fa8daed11f82be334e4b90435509ddcd04a0789a417d312'
print(f'PASS {count} built-in icon entries, {len(payloads)} unique SVGs, identical rendered input')
