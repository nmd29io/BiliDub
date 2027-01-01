package io.nmd29.wvttsbridge.runtime;
/** Do not churn the native model during playback, a video handoff or a recent preview. */
final class PiperRetention {
    static final long IDLE_GRACE_MS=15000;
    // Active narration stays warm; severe pressure may evict only a long-unused model.
    static final long ACTIVE_IDLE_MS=120000;
    static boolean canTrim(boolean playbackInUse,boolean warming,long idleMs){
        return canTrim(playbackInUse,warming,idleMs,false);
    }
    static boolean canTrim(boolean playbackInUse,boolean warming,long idleMs,boolean pressure){
        if(warming||(playbackInUse&&!pressure))return false;
        return idleMs>=(playbackInUse?ACTIVE_IDLE_MS:IDLE_GRACE_MS);
    }
}
