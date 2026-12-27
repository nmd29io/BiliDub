package io.nmd29.wvttsbridge.playback;

/** Detect explicitly missing video output while the playback clock advances.
 *  Not a pixel/frame-presented watchdog: unknown MPV properties are not evidence. */
final class VideoOutputHealth {
    private long generation=-1,since=-1,lastRecovery=-1;
    private double position;
    private int attempts;
    boolean observe(long now,long gen,boolean eligible,double time,String vid,Boolean configured){
        if(generation!=gen){generation=gen;since=-1;}
        if(!eligible||(!"no".equals(vid)&&!Boolean.FALSE.equals(configured))){since=-1;return false;}
        if(since<0||time<position){since=now;position=time;return false;}
        if(now-since<2000||time-position<.5||attempts>=2||(lastRecovery>=0&&now-lastRecovery<10000))return false;
        attempts++;lastRecovery=now;since=-1;return true;
    }
    void resetObservation(){since=-1;}
}
