package io.nmd29.wvttsbridge.playback;

/** Worker-owned clock classifier. MPV seeking means transport interruption, not necessarily a user seek. */
public enum MediaMode {
    VIDEO("Video + TTS"), AUDIO("Âm thanh + TTS"), TTS("Chỉ TTS");
    public final String label;
    MediaMode(String label){this.label=label;}
    public static MediaMode read(String value){try{return valueOf(value);}catch(Exception e){return VIDEO;}}
}
