package io.nmd29.wvttsbridge.history_storage;

/** Uses existing playback samples, never a timer or polling MPV from history. */
final class HistoryCheckpoint {
    static final long INTERVAL_MS=30_000;
    private long last=-1;
    private boolean played;
    synchronized boolean due(double position,long now,boolean running,boolean stopped){
        if(!Double.isFinite(position)||position<1)return false;
        if(running){
            played=true;
            if(last<0||now-last>=INTERVAL_MS){last=now;return true;}
        }else if(stopped&&played){
            played=false;last=now;return true;
        }
        return false;
    }
}
