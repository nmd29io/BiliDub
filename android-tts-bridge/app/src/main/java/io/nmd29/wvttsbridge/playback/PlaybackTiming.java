package io.nmd29.wvttsbridge.playback;

/** Worker-owned clock classifier. MPV seeking means transport interruption, not necessarily a user seek. */
public final class PlaybackTiming {
    public enum Result { CONTINUOUS, WAITING, USER_SEEK, NATIVE_JUMP }
    private double position, rate=1, target;
    private long sampledAt=-1, requestEvent, requestedAt, deadline;
    private boolean requested;
    public void anchor(double at,double speed,long now){
        position=at;rate=speed;sampledAt=now;requested=false;
    }
    public double position(){return position;}
    public boolean requested(){return requested;}
    public void request(double at,long event,long now,long expires){
        target=at;requestEvent=event;requestedAt=now;deadline=expires;requested=true;
    }
    public Result sample(double at,double speed,long now,boolean seeking,long seekEvent,long restartEvent){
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
