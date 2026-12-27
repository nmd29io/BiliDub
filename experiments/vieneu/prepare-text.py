"""Prepare versioned little-endian metadata from official Nano model assets.
The graphs remain byte-for-byte official. This is a host-only conversion.
"""
import json, struct, sys
from pathlib import Path
import numpy as np
root=Path(sys.argv[1])
c=json.loads((root/'config.json').read_text())
v=json.loads((root/'voices.json').read_text())
voice=v['presets'][v.get('default_voice') or next(iter(v['presets']))]
vocab={k:int(i) for k,i in c['vocab'].items() if len(k)==1}
with np.load(root/'constants.npz',allow_pickle=False) as z, (root/'text-metadata.bin').open('wb') as out:
    out.write(struct.pack('<IqqqfI',0x314e5642,c['bos_id'],c['eos_id'],c['pad_id'],c.get('flow_fps',24000/256/6),len(vocab)))
    for char,i in vocab.items():
        b=char.encode('utf8')
        out.write(struct.pack('<I',len(b))+b+struct.pack('<q',i))
    for val,n in [(voice['speaker_emb'],192),(voice['style'],12800),(z['null_spk'],192),(z['null_style'],12800)]:
        a=np.asarray(val,dtype='<f4').reshape(-1)
        assert len(a)==n and np.isfinite(a).all()
        out.write(a.tobytes())
