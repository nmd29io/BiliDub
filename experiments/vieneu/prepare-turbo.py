"""Build a fixed, official preset prompt fixture for the Turbo ONNX smoke test.
This conversion uses the official tokenizer on the host. No claim of an Android
tokenizer or full raw-text support.
"""
import json, struct, sys
from pathlib import Path
import numpy as np
from tokenizers import Tokenizer

root=Path(sys.argv[1])
c=json.loads((root/'config.json').read_text())
voices=json.loads((root/'voices.json').read_text())
voice=voices['presets'][voices.get('default_voice') or next(iter(voices['presets']))]
tokenizer=Tokenizer.from_file(str(root/'tokenizer.json'))
ids=tokenizer.encode('sˈin tʃˈaːw.',add_special_tokens=False).ids
Q,H=int(c['n_vq']),int(c['hidden_size'])
T=[int(c.get('default_style_token_id',16)),int(c['text_prompt_start_token_id'])]+ids+[int(c['text_prompt_end_token_id'])]
pad=int(c['audio_pad_token_id'])
rows=np.full((len(T),Q+1),pad,np.int64)
rows[:,0]=T
rc=voice.get('codes')
if rc is not None:
    rc=np.asarray(rc,dtype=np.int64)
    assert rc.ndim==2 and rc.shape[1]==Q
    ref=np.full((len(rc),Q+1),int(c['audio_ref_slot_token_id']),np.int64)
    ref[:,1:]=rc
    rows=np.concatenate([rows,ref])
with np.load(root/'vieneu_v3_heads.npz',allow_pickle=False) as z:
    text=z['text_emb'].astype(np.float32);audio=z['audio_emb'].astype(np.float32)
    assert text.ndim==2 and text.shape[1]==H and audio.shape[::2]==(Q,H)
    anchor=np.zeros(H,np.float32)
    if c.get('use_speaker_embedding',False):
        v=np.asarray(voice['speaker_emb'],dtype=np.float32)@z['xvec_w'].astype(np.float32).T+z['xvec_b']
        v=(v-v.mean())/np.sqrt(v.var()+float(z['xvec_ln_eps']))
        anchor=(v*z['xvec_ln_w']+z['xvec_ln_b']).astype(np.float32)
    prompt=text[rows[:,0]].copy()
    for q in range(Q):
        valid=rows[:,q+1]!=pad
        prompt+=audio[q][np.where(valid,rows[:,q+1],0)]*valid[:,None]
    prompt+=anchor[None]
    with (root/'turbo-fixture.bin').open('wb') as f:
        f.write(struct.pack('<I10i',0x31545642,H,int(c['num_hidden_layers']),int(c.get('local_num_hidden_layers',1)),int(c.get('local_num_attention_heads',8)),Q,text.shape[0],audio.shape[1],int(c['speech_generation_start_token_id']),int(c['speech_generation_end_token_id']),len(rows)))
        for x in (text,audio,anchor,prompt):
            assert np.isfinite(x).all()
            f.write(np.asarray(x,dtype='<f4').tobytes())
sd=json.loads((root/'codec_browser_onnx_meta.json').read_text())['streaming_decode']
with (root/'codec-state.txt').open('w') as f:
    def add(i,o,t,val,shape):
        print(i,o,t,val,len(shape),*shape,file=f)
    for t in sd['transformer_offsets']:
        add(t['input_name'],t['output_name'],'i',0,t['shape'])
    for a in sd['attention_caches']:
        add(a['offset_input_name'],a['offset_output_name'],'i',0,a['offset_shape'])
        add(a['cached_keys_input_name'],a['cached_keys_output_name'],'f',0,a['cache_shape'])
        add(a['cached_values_input_name'],a['cached_values_output_name'],'f',0,a['cache_shape'])
        add(a['cached_positions_input_name'],a['cached_positions_output_name'],'i',-1,a['positions_shape'])
