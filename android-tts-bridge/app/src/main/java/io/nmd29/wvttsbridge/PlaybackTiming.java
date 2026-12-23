package io.nmd29.wvttsbridge;

/** Worker-owned clock classifier. MPV seeking means transport interruption, not necessarily a user seek. */
final class PlaybackTiming {
    enum Result { CONTINUOUS, WAITING, USER_SEEK, NATIVE_JUMP }
    private double position, rate=1, target;
    private long sampledAt=-1, requestEvent, requestedAt, deadline;
    private boolean requested;
    void anchor(double at,double speed,long now){
        position=at;rate=speed;sampledAt=now;requested=false;
    }
    double position(){return position;}
    boolean requested(){return requested;}
    void request(double at,long event,long now,long expires){
        target=at;requestEvent=event;requestedAt=now;deadline=expires;requested=true;
    }
    Result sample(double at,double speed,long now,boolean seeking,long seekEvent,long restartEvent){
        // Keep the last stable clock across a train of transient seeking/reconfig samples.
        if(seeking)return Result.WAITING;
        if(requested){
            boolean restarted=seekEvent>requestEvent&&restartEvent>seekEvent;
            double advanced=Math.max(0,now-requestedAt)*Math.max(rate,speed)/1000.0;
            // A delayed restart from an older command must not complete a newer seek
            // at an unrelated position; tolerate forward progress after a confirmed restart.
            boolean completed=Math.abs(at-target)<=.75||
                (restarted&&at>=target-.75&&at<=target+.75+advanced);
            if(completed){anchor(at,speed,now);return Result.USER_SEEK;}
            if(now<deadline)return Result.WAITING;
            requested=false; // failed/unacknowledged request: fall back to the actual clock
        }
        boolean jump=sampledAt>=0&&discontinuous(position,at,now-sampledAt,rate,speed);
        anchor(at,speed,now);
        return jump?Result.NATIVE_JUMP:Result.CONTINUOUS;
    }
    static boolean discontinuous(double previous,double current,long elapsedMs,double priorRate,double rate){
        // Even if the previous sample was paused, playback may have resumed between polls.
        double possible=Math.max(0,elapsedMs)*Math.max(Math.max(0,priorRate),Math.max(0,rate))/1000.0;
        double delta=current-previous;
        return elapsedMs>=0&&(delta < -1.0||delta > possible+Math.max(1.0,rate*.6));
    }
}
/** Explicit transport selection; no automatic fallback or network probing. */
enum MediaMode {
    VIDEO("Video + TTS"), AUDIO("Âm thanh + TTS"), TTS("Chỉ TTS");
    final String label;
    MediaMode(String label){this.label=label;}
    static MediaMode read(String value){try{return valueOf(value);}catch(Exception e){return VIDEO;}}
}

/** Service-worker clock for narration without MPV media. */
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
