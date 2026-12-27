package io.nmd29.wvttsbridge.runtime;
/** Do not churn the native model during playback, a video handoff or a recent preview. */
final class PiperRetention {
    static final long IDLE_GRACE_MS=15000;
    static boolean canTrim(boolean playbackInUse,boolean warming,long idleMs){
        return !playbackInUse&&!warming&&idleMs>=IDLE_GRACE_MS;
    }
}
