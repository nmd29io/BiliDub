package io.nmd29.wvttsbridge;

/** Native internal seeking (e.g. surface reconfiguration) pauses narration, but only a
 * completed explicit seek or a real clock discontinuity invalidates the cue position. */
final class PlaybackTiming {
    private boolean pending,observing;
    private double target,anchor,anchorRate;
    private long deadline,anchorAt;
    void requested(double target,long now){this.target=target;deadline=now+5000;pending=true;}
    void clear(){pending=observing=false;}
    boolean awaiting(){return pending;}
    boolean sample(double previous,double current,long elapsedMs,double priorRate,double rate,boolean wasRunning,boolean seeking,long now){
        if(seeking){
            if(!observing){observing=true;anchor=previous;anchorAt=now-Math.max(0,elapsedMs);anchorRate=Math.max(priorRate,rate);}
            return false;
        }
        boolean discontinuity=observing
            ? jumped(anchor,current,now-anchorAt,anchorRate,rate,true,false,false)
            : jumped(previous,current,elapsedMs,priorRate,rate,wasRunning,false,false);
        boolean completed=pending&&(observing||Math.abs(current-target)<=.75||discontinuity);
        observing=false;
        if(completed||pending&&now>=deadline)pending=false;
        return completed||discontinuity;
    }
    static boolean jumped(double previous,double current,long elapsedMs,double priorRate,double rate,boolean wasRunning,boolean seeking,boolean wasSeeking){
        if(seeking)return false; // No reset until the seek settles on a usable time-pos.
        double expected=wasRunning?Math.max(0,elapsedMs)*Math.max(0,priorRate)/1000.0:0;
        double delta=current-previous;
        return elapsedMs>=0&&(delta < -1.0||delta > expected+Math.max(1.0,rate*.6));
    }
}
