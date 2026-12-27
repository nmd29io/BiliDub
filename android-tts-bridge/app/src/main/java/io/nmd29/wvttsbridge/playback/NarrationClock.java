package io.nmd29.wvttsbridge.playback;

/** Worker-owned clock classifier. MPV seeking means transport interruption, not necessarily a user seek. */
final class NarrationClock {
    private long stamp;
    private double position,rate=1;
    private boolean running;
    double anchor(double at,double speed,long now,double duration){
        position=clamp(at,duration);rate=Math.max(.1,speed);stamp=now;running=false;return position;
    }
    void rate(double speed){rate=Math.max(.1,speed);}
    double sample(long now,boolean run,double duration){
        if(running&&run)position=clamp(position+Math.max(0,now-stamp)*rate/1000.0,duration);
        running=run;stamp=now;return position;
    }
    private static double clamp(double at,double duration){return Double.isFinite(at)?Math.max(0,Math.min(duration,at)):0;}
}
