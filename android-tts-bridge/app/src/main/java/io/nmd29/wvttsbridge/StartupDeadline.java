package io.nmd29.wvttsbridge;

/** Independent deadlines for an already-issued MPV operation. No CDN probes. */
final class StartupDeadline {
    static final long VIDEO_MS=10000,AUDIO_MS=5000,SEEK_MS=8000;
    static boolean expired(long now,long started,long limit){return now-started>=limit;}
}
