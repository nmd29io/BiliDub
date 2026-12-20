package io.nmd29.wvttsbridge;

/** Bounded deadline policy. All timeline positions use video seconds. */
final class SpeechSync {
    enum Mode { AUTO, CUT, QUEUE, OVERLAP }
    static Mode parse(String name){try{return Mode.valueOf(name);}catch(Exception e){return Mode.AUTO;}}
    static final String[] LABELS={"Tự động","Ngắt câu trước","Đọc nối tiếp","Đọc chồng"};
    static double naturalEnd(double next,double limit){return Math.min(next,limit);}
    static double end(Mode mode,double next,double limit,double rate){
        double extra=mode==Mode.AUTO?.4:mode==Mode.OVERLAP?2:mode==Mode.QUEUE?.8:0;
        return Math.min(limit,next+extra*rate);
    }
    static int voices(Mode mode){return mode==Mode.AUTO||mode==Mode.OVERLAP?2:1;}
    static float speed(double duration,double naturalLeft,double hardLeft,double rate){
        double ceiling=Math.max(1.5,Math.min(2,rate));
        // Aim for the next cue; the grace interval is used only if that cannot fit.
        double window=naturalLeft>0?naturalLeft:hardLeft;
        return (float)Math.min(ceiling,Math.max(Math.min(ceiling,rate),duration/Math.max(.05,window)));
    }
    static double lookahead(double averageMs,double rate,double spacing){
        // Increase the horizon when the measured render throughput falls behind
        // cue consumption. Keep the existing 15-second floor and a bounded cache.
        double pressure=averageMs/1000*rate/Math.max(.25,spacing);
        return Math.max(15,Math.min(45,15+Math.max(0,pressure-.75)*12));
    }
}
