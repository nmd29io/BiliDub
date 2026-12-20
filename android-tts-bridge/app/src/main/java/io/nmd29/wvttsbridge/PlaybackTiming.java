package io.nmd29.wvttsbridge;

/** Distinguish explicit/native discontinuities from slower clocks during buffering or worker delays. */
final class PlaybackTiming {
    static boolean jumped(double previous,double current,long elapsedMs,double priorRate,double rate,boolean wasRunning,boolean seeking,boolean wasSeeking){
        if(seeking)return !wasSeeking;
        double expected=wasRunning?Math.max(0,elapsedMs)*Math.max(0,priorRate)/1000.0:0;
        double delta=current-previous;
        return elapsedMs>=0&&(delta < -1.0||delta > expected+Math.max(1.0,rate*.6));
    }
}
