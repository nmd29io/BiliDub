package io.nmd29.wvttsbridge.player_ui;

/** Immutable UI projection; capabilities are supplied by the host, not inferred by renderer. */
public final class PlayerUiState {
    public final boolean ready,playing,video,captions,muted,comments,series,author,subtitleApi;
    public PlayerUiState(boolean ready,boolean playing,boolean video,boolean captions,boolean muted,boolean comments,boolean series,boolean author,boolean subtitleApi){
        this.ready=ready;this.playing=playing;this.video=video;this.captions=captions;this.muted=muted;this.comments=comments;this.series=series;this.author=author;this.subtitleApi=subtitleApi;
    }
    public boolean supported(String name){switch(name){case "comments":return comments;case "series":return series;case "author":return author;case "subtitleApi":return subtitleApi;default:return true;}}
}
