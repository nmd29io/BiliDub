package io.nmd29.wvttsbridge.playback;

/** Recovery snapshot intentionally separates playback intent from buffering/seek status. */
final class PlaybackController {
    private volatile boolean intent=true;
    void setIntent(boolean value){intent=value;}
    boolean intent(){return intent;}
    Snapshot snapshot(double position,double rate,double duration,boolean hold,double originalRate){
        double at=Double.isFinite(position)?Math.max(0,Math.min(position,Math.max(0,duration-.2))):0;
        double r=hold?originalRate:rate;
        return new Snapshot(at,Double.isFinite(r)&&r>0?r:1,intent);
    }
    static final class Snapshot {
        final double position,rate;final boolean play;
        Snapshot(double position,double rate,boolean play){this.position=position;this.rate=rate;this.play=play;}
        boolean shouldPause(boolean foreground,boolean focused){return !play||!foreground||!focused;}
    }
}
