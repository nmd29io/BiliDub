package io.nmd29.wvttsbridge.playback;

/** Conservative demuxer byte cap for constrained devices; leave all other MPV cache policy intact. */
final class MpvCacheBudget {
    final int forwardMiB,backMiB;
    private MpvCacheBudget(int forward,int back){forwardMiB=forward;backMiB=back;}
    static MpvCacheBudget forDevice(long totalBytes,boolean lowRam){
        final long GiB=1024L*1024*1024;
        if(lowRam||(totalBytes>0&&totalBytes<=4*GiB))return new MpvCacheBudget(32,8);
        if(totalBytes>0&&totalBytes<=6*GiB)return new MpvCacheBudget(64,16);
        return new MpvCacheBudget(0,0); // unknown or larger device: retain upstream defaults
    }
    boolean limited(){return forwardMiB>0;}
}
