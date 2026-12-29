package io.nmd29.wvttsbridge.player_ui;

/** Immutable UI projection; capabilities are supplied by the host, not inferred by renderer. */
public final class PlayerUiState {
    public final boolean ready,playing,video,captions,muted,comments,series,author,subtitleApi,asr;
    public PlayerUiState(boolean ready,boolean playing,boolean video,boolean captions,boolean muted,boolean comments,boolean series,boolean author,boolean subtitleApi){
        this(ready,playing,video,captions,muted,comments,series,author,subtitleApi,false);
    }
    public PlayerUiState(boolean ready,boolean playing,boolean video,boolean captions,boolean muted,boolean comments,boolean series,boolean author,boolean subtitleApi,boolean asr){
        this.asr=asr;this.ready=ready;this.playing=playing;this.video=video;this.captions=captions;this.muted=muted;this.comments=comments;this.series=series;this.author=author;this.subtitleApi=subtitleApi;
    }
    public static boolean showAsr(int originalState,boolean selectedAsr){return originalState!=1||selectedAsr;}
    /** Independent of follow mode, pause state, and whether the list is being scrolled. */
    public static boolean showTranscriptSync(boolean panel,boolean selecting,boolean hasCue,boolean cueVisible){
        return panel&&!selecting&&hasCue&&!cueVisible;
    }
    public static int sheetBottomInset(int hostHeight,int panelTop,int panelHeight,int bodyHeight){
        return Math.max(0,Math.min(bodyHeight,panelTop+panelHeight-hostHeight));
    }
    /** In a silent gap target the preceding cue, or the first cue before speech begins. */
    public static int cueAtOrBefore(int count,double position,java.util.function.IntToDoubleFunction start){
        if(count<=0||!Double.isFinite(position))return -1;
        int lo=0,hi=count;
        while(lo<hi){int mid=(lo+hi)/2;double t=start.applyAsDouble(mid);if(!Double.isFinite(t))return -1;if(t<=position)lo=mid+1;else hi=mid;}
        return Math.max(0,lo-1);
    }
    public boolean supported(String name){switch(name){case "comments":return comments;case "series":return series;case "author":return author;case "subtitleApi":return subtitleApi;case "asrToggle":return asr;default:return true;}}
}
