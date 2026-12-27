package io.nmd29.wvttsbridge.settings;

import io.nmd29.wvttsbridge.narration.SpeechRuleSettings;

import java.util.*;

public final class PreferenceStoreTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static final class Memory implements PreferenceStore {
        final Map<String,Object> data=new HashMap<>();
        final Set<Listener> listeners=new LinkedHashSet<>();
        @SuppressWarnings("unchecked") public <T> T get(Key<T> key){return (T)data.getOrDefault(key.name,key.fallback);}
        public void subscribe(Listener l){listeners.add(l);}
        public void unsubscribe(Listener l){listeners.remove(l);}
        public Editor edit(){return new Editor(){
            final Map<String,Object> changes=new LinkedHashMap<>();
            public <T> Editor put(Key<T> key,T value){changes.put(key.name,value);return this;}
            public Editor remove(Key<?> key){changes.put(key.name,null);return this;}
            public void apply(){commit();}
            public boolean commit(){
                Set<String> changed=new LinkedHashSet<>();
                changes.forEach((k,v)->{if(!Objects.equals(data.get(k),v))changed.add(k);if(v==null)data.remove(k);else data.put(k,v);});
                for(String key:changed)for(Listener l:new ArrayList<>(listeners))l.changed(Memory.this,key);
                return true;
            }
        };}
    }
    public static void main(String[] args){
        Memory prefs=new Memory();
        check(prefs.get(PreferenceStore.VIDEO_QUALITY)==-1,"legacy auto");
        check(prefs.get(PreferenceStore.ORIGINAL_VOLUME)==100&&prefs.get(PreferenceStore.VOICE_VOLUME)==100,"legacy volumes");
        check(prefs.get(PreferenceStore.CAPTIONS)&&prefs.get(PreferenceStore.CAPTION_SIZE)==18&&prefs.get(PreferenceStore.CAPTION_OFFSET)==5,"legacy captions");
        check(prefs.get(PreferenceStore.AUDIO_CACHE_MB)==128&&prefs.get(PreferenceStore.SUBTITLE_CACHE_MB)==32,"cache limits");
        prefs.data.put("mediaMode","AUDIO");prefs.data.put("voiceVolume",42);
        check(prefs.get(PreferenceStore.MEDIA_MODE).equals("AUDIO")&&prefs.get(PreferenceStore.VOICE_VOLUME)==42,"read installed values");
        List<String> updates=new ArrayList<>();
        PreferenceStore.Listener observer=(store,key)->{
            updates.add(key);
            check(store.get(PreferenceStore.MERGE_GAP)==700,"batch visible during notification");
        };
        prefs.subscribe(observer);prefs.edit().put(PreferenceStore.MERGE_MODE,3).put(PreferenceStore.MERGE_GAP,700).apply();
        check(updates.equals(Arrays.asList("cueMergeMode","cueMergeGap")),"change keys");
        prefs.unsubscribe(observer);prefs.edit().put(PreferenceStore.VOICE_VOLUME,30).apply();
        check(updates.size()==2,"unsubscribed");
        prefs.edit().put(PreferenceStore.TTS_VOICE,"old").apply();
        check(prefs.edit().put(PreferenceStore.TTS_ENGINE,"engine").remove(PreferenceStore.TTS_VOICE).commit(),"commit");
        check(prefs.get(PreferenceStore.TTS_VOICE).isEmpty(),"remove restores default");
        check(prefs.get(PreferenceStore.transcriptLayer(0))&&!prefs.get(PreferenceStore.transcriptLayer(2)),"legacy layer defaults");
        prefs.data.put("ttsTextReplacements","foo => bar");prefs.data.put("ttsTextOmissions","baz");
        SpeechRuleSettings.read(prefs);
        check(Boolean.TRUE.equals(prefs.data.get("ttsTextUnifiedV1")),"old rules migrated");
        check("foo => bar".equals(prefs.data.get("ttsTextLegacyRulesBackup"))&&"baz".equals(prefs.data.get("ttsTextLegacyOmitBackup")),"backups retained");
        Map<String,Object> before=new HashMap<>(prefs.data);SpeechRuleSettings.read(prefs);
        check(before.equals(prefs.data),"migration idempotent");
        System.out.println("PASS preference schema, batch edits, listener contract, removal and legacy speech rule migration");
    }
}
