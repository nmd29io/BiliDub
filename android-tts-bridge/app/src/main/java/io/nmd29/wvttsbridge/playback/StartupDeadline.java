package io.nmd29.wvttsbridge.playback;

/** Independent deadlines for an already-issued MPV operation. No CDN probes. */
final class StartupDeadline {
    static final long VIDEO_MS=6000,AUDIO_MS=4000,SEEK_MS=5000,TOTAL_MS=18000;
    static boolean expired(long now,long started,long limit){return now-started>=limit;}
}
