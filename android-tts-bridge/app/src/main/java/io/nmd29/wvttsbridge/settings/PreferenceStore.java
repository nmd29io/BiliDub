package io.nmd29.wvttsbridge.settings;

/** Typed preferences contract. Names and defaults are the installed bridge schema. */
public interface PreferenceStore {
    public final class Key<T> {
        public final String name;
        public final T fallback;
        public Key(String name,T fallback){this.name=name;this.fallback=fallback;}
        public boolean matches(String changed){return name.equals(changed);}
    }
    static <T> Key<T> key(String name,T fallback){return new Key<>(name,fallback);}
    <T> T get(Key<T> key);
    Editor edit();
    public interface Editor {
        <T> Editor put(Key<T> key,T value);
        Editor remove(Key<?> key);
        void apply();
        boolean commit();
    }
    public interface Listener {void changed(PreferenceStore store,String key);}
    void subscribe(Listener listener);
    void unsubscribe(Listener listener);
    Key<String> MEDIA_MODE=key("mediaMode","VIDEO");
    Key<Integer> VIDEO_QUALITY=key("videoQuality",-1);
    Key<Integer> ORIGINAL_VOLUME=key("originalVolume",100);
    Key<Integer> VOICE_VOLUME=key("voiceVolume",100);
    Key<Boolean> DUCK_VIDEO=key("duckVideo",false);
    Key<Boolean> CAPTIONS=key("nativeCaptions",true);
    Key<Integer> CAPTION_SIZE=key("captionSize",18);
    Key<Integer> CAPTION_OFFSET=key("captionOffset",5);
    Key<Boolean> ADAPTIVE_SLOW=key("adaptiveSlow",true);
    Key<Integer> MERGE_MODE=key("cueMergeMode",0);
    Key<Integer> MERGE_GAP=key("cueMergeGap",400);
    Key<Integer> MERGE_SPAN=key("cueMergeSpan",6);
    Key<String> DECODER=key("videoHwdec","auto-safe");
    Key<Boolean> AUTO_PIP=key("autoPip",true);
    Key<Boolean> BACKGROUND_AUDIO=key("backgroundAudio",true);
    Key<Boolean> FLOATING_MINI=key("floatingMini",true);
    Key<Integer> LAST_ORIGINAL_VOLUME=key("playerUiLastOriginalVolume",100);
    Key<Integer> LAST_VOICE_VOLUME=key("playerUiLastVoiceVolume",100);
    Key<String> TTS_ENGINE=key("ttsEngine","");
    Key<String> TTS_VOICE=key("ttsVoice","");
    Key<Integer> PIPER_SPEAKER=key("piperSpeaker",0);
    Key<Boolean> SKIP_MUSIC=key("skipMusicTts",true);
    Key<Boolean> X_LOW_QUALITY=key("xLowQuality",false);
    Key<Boolean> DEEP_DIAGNOSTICS=key("deepDiagnostics",false);
    Key<Integer> THEME=key("uiTheme",0);
    Key<Integer> AUDIO_CACHE_MB=key("audioCacheMB",128);
    Key<Integer> SUBTITLE_CACHE_MB=key("subtitleCacheMB",32);
    Key<Integer> TRANSLATION_CACHE_MB=key("translationCacheMB",32);
    Key<Integer> PIPER_SAMPLE_CACHE_MB=key("piperSampleCacheMB",32);
    static Key<Boolean> transcriptLayer(int layer){return key("transcriptLayer"+layer,layer!=2);}
}
