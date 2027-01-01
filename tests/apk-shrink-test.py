"""Inspect the actual packaged DEX, not code counts or uncompressed source sizes."""
import struct, sys, zipfile
from pathlib import Path
apk=Path(sys.argv[1])
def classes(data):
    assert data.startswith(b'dex\n') and len(data)>=112, 'Invalid DEX'
    def u32(off):return struct.unpack_from('<I',data,off)[0]
    string_count,string_offset,type_count,type_offset=struct.unpack_from('<IIII',data,56)
    class_count,class_offset=struct.unpack_from('<II',data,96)
    def string(index):
        assert index<string_count
        p=u32(string_offset+index*4)
        while data[p]&128:p+=1
        p+=1
        return data[p:data.index(0,p)].decode('utf-8','replace')
    for index in range(class_count):
        type_index=u32(class_offset+index*32)
        assert type_index<type_count
        yield string(u32(type_offset+type_index*4))

with zipfile.ZipFile(apk) as z:
    dex=[x for x in z.infolist() if x.filename.endswith('.dex')]
    names={n for x in dex for n in classes(z.read(x))}
    required={
        'Lio/nmd29/wvttsbridge/PiperPhones;',
        'Lio/nmd29/wvttsbridge/SherpaLoader;',
        'Lio/nmd29/wvttsbridge/runtime/TranslationRuntime;',
        'Lio/nmd29/wvttsbridge/runtime/VietTinyText;',
        'Lio/nmd29/wvttsbridge/runtime/DongLaoRuntime;',
        'Lio/nmd29/wvttsbridge/subtitle_asr/TinyAsrRuntime;',
        'Lis/xyz/mpv/MPV;',
        *('Lcom/k2fsa/sherpa/onnx/'+x+';' for x in (
            'OfflineRecognizer','OfflineStream','OfflineRecognizerResult',
            'OfflineTts','GeneratedAudio','Vad','SpeechSegment')),
    }
    assert required<=names, 'Missing JNI-bound class: '+str(sorted(required-names))
    assert not any(n.startswith('Landroidx/media3/') for n in names), 'Media3 still packaged'
    assert not any(n.endswith(('/libbilidub-tinyasr.so','/libbilidub-donglao.so')) for n in z.namelist()), 'Optional speech runtime bundled in base APK'
    assert 'assets/ced-audioset-labels.csv' not in z.namelist()
    assert 'assets/donglao-voices.tsv' in z.namelist() and 'assets/DONGLAO-VOICE-NOTICES.txt' in z.namelist()
    assert len(z.read('assets/donglao-voices.tsv').decode('utf-8').splitlines())==655
    assert not any(n.endswith(('/voices.npz','/donglao-voices-v1.npz')) for n in z.namelist()), 'DongLao prompt archive bundled in base APK'

    retired=[n for n in names if n.startswith(('Lcom/k2fsa/sherpa/onnx/Online','Lcom/k2fsa/sherpa/onnx/AudioTagging'))]
    print('PASS active native Java ABI entry points, no named Media3 classes or CED assets')
    print('APK bytes:',apk.stat().st_size,'; DEX compressed bytes:',sum(x.compress_size for x in dex),
          '; DEX class definitions:',len(names),'; remaining retired-wrapper class definitions:',len(retired))
    if retired: print('Retained via reachability/ABI:', ', '.join(sorted(retired)))
