package io.nmd29.wvttsbridge.narration;

/** Bounded deadline policy. All timeline positions use video seconds. */
final class SpeechSync {
    static double lookahead(double averageMs,double rate,double spacing){
        // Increase the horizon when the measured render throughput falls behind
        // cue consumption. Keep the existing 15-second floor and a bounded cache.
        double pressure=averageMs/1000*rate/Math.max(.25,spacing);
        return Math.max(15,Math.min(45,15+Math.max(0,pressure-.75)*12));
    }
}
