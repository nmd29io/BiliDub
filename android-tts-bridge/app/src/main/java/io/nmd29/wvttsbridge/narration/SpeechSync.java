package io.nmd29.wvttsbridge.narration;

/** Bounded deadline policy. All timeline positions use video seconds. */
final class SpeechSync {
    static int adaptiveBatch(int max,double lead,boolean missing){
        max=Math.max(1,Math.min(32,max));
        if(!missing)return max;
        if(lead<=.75)return 1;
        if(lead<3)return Math.min(max,2);
        if(lead<=7)return Math.min(max,4);
        return max;
    }
    static double lookahead(double averageMs,double rate,double spacing){
        // Increase the horizon when the measured render throughput falls behind
        // cue consumption. Keep the existing 15-second floor and a bounded cache.
        double pressure=averageMs/1000*rate/Math.max(.25,spacing);
        return Math.max(15,Math.min(45,15+Math.max(0,pressure-.75)*12));
    }
}
