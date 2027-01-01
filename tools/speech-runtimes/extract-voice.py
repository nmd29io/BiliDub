"""Extract only the official built-in v1 voice, without Python/NumPy at runtime."""
import ast, math, struct, sys, zipfile
from pathlib import Path
with zipfile.ZipFile(sys.argv[1]) as z:
    names=[n for n in z.namelist() if n=="bich-tinh.npy"]
    assert len(names)==1, names
    data=z.read(names[0])
assert data[:6]==b'\x93NUMPY'
major=data[6]
header_start=10 if major==1 else 12
header_len=int.from_bytes(data[8:header_start],'little')
h=ast.literal_eval(data[header_start:header_start+header_len].decode('latin1'))
rows,cols=h['shape']
# Official v1 prompts are [frames,64]. The C API clips longer prompts to its
# max_voice_prompt_frames (62). NPY can store either C or Fortran order.
assert isinstance(rows,int) and 0<rows<=4096 and cols==64
assert isinstance(h['fortran_order'],bool)
assert h['descr'] in ('<f2','<f4')
payload=data[header_start+header_len:]
fmt='e' if h['descr']=='<f2' else 'f'
values=struct.unpack('<'+str(rows*cols)+fmt,payload)
assert all(math.isfinite(v) for v in values)
used=min(rows,62)
if h['fortran_order']:
    voice=[values[col*rows+row] for row in range(used) for col in range(cols)]
else:
    voice=values[:used*cols]
Path(sys.argv[2]).write_bytes(struct.pack('<'+str(used*cols)+'f',*voice))
print(f'Extracted official v1 voice: {rows} rows, {"column" if h["fortran_order"] else "row"}-major, using {used} rows')
