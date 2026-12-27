package io.nmd29.wvttsbridge.playback;

/** MediaSession projection, using actual MPV samples; rate changes and heartbeats are observable. */
final class PlaybackStatePublisher {
    private int lastState=-1;
    private double lastRate=Double.NaN;
    private long lastAt;
    boolean shouldPublish(int state,double position,double rate,boolean jumped,long now){
        if(!Double.isFinite(position)||!Double.isFinite(rate))return false;
        if(state==lastState&&!jumped&&Math.abs(rate-lastRate)<.001&&now-lastAt<5000)return false;
        lastState=state;lastRate=rate;lastAt=now;return true;
    }
}
