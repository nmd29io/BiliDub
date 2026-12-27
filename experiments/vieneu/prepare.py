"""Prepare an inference input from the pinned official Nano config and preset.
Only fixture conversion. Android must implement the text/G2P step separately.
"""
import json, struct, sys
from pathlib import Path
import numpy as np
root=Path(sys.argv[1])
config=json.loads((root/'config.json').read_text())
voices=json.loads((root/'voices.json').read_text())
voice=voices['presets'][voices.get('default_voice') or next(iter(voices['presets']))]
# A fixed short phoneme sequence, not a test of Vietnamese text normalization.
vocab=config['vocab']
phones='sin tɕaːw'
ids=[config['bos_id']]+[vocab[c] for c in phones if c in vocab]+[config['eos_id']]
assert len(ids)>4
with np.load(root/'constants.npz',allow_pickle=False) as c, (root/'fixture.bin').open('wb') as out:
    out.write(struct.pack('<Iqqqf',len(ids),config['bos_id'],config['eos_id'],config['pad_id'],config.get('flow_fps',24000/256/6)))
    out.write(np.array(ids,dtype='<i8').tobytes())
    for a,n in [(voice['speaker_emb'],192),(voice['style'],12800),(c['null_spk'],192),(c['null_style'],12800)]:
        x=np.asarray(a,dtype='<f4').reshape(-1)
        assert len(x)==n and np.isfinite(x).all()
        out.write(x.tobytes())
