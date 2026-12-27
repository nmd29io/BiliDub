package io.nmd29.wvttsbridge.narration;

/** Pure planning policy. Cue times are media seconds; WAV durations are 1x wall seconds. */
public final class CueMergePolicy {
    public static final int AUTO=0,SLOW=1,NORMAL=2,FAST=3,CUSTOM=4,OFF=5;
    public final int mode,gapMs,maxSeconds;
    public CueMergePolicy(int mode,int gapMs,int maxSeconds){
        this.mode=mode>=AUTO&&mode<=OFF?mode:AUTO;
        this.gapMs=Math.max(100,Math.min(1500,gapMs));this.maxSeconds=Math.max(2,Math.min(12,maxSeconds));
    }
    public boolean same(CueMergePolicy p){return mode==p.mode&&gapMs==p.gapMs&&maxSeconds==p.maxSeconds;}
    public int count(int at,double[] starts,double[] ends,String[] lines,java.util.function.IntPredicate music){
        if(mode==OFF||music.test(at))return 1;
        int preset=mode;
        if(preset==AUTO){
            int end=Math.min(starts.length-1,at+5);
            double spacing=end==at?2:(starts[end]-starts[at])/(end-at);
            preset=spacing<1.1?FAST:spacing<2?NORMAL:SLOW;
        }
        double gap=preset==CUSTOM?gapMs/1000.0:preset==FAST?.55:preset==NORMAL?.3:.15;
        int span=preset==CUSTOM?maxSeconds:preset==FAST?7:preset==NORMAL?5:4;
        int count=1,chars=lines[at].length();
        while(count<4&&at+count<lines.length){
            int next=at+count;String before=lines[next-1].trim(),after=lines[next].trim();
            double distance=starts[next]-ends[next-1];
            if(music.test(next)||distance<-.15||distance>gap||ends[next]-starts[at]>span||chars+after.length()>350
                ||after.matches("^[—–-].*")||before.matches(".*[？！?!。.!？]$")&&distance>.12
                ||after.matches("^[^：:]{1,12}[：:].*"))break;
            count++;chars+=after.length();
        }
        return count;
    }
    static double waitingVideo(double now,double cueStart,boolean waiting,boolean canSlow){
        // Bounded assistance for translation/synthesis lag, never an indefinite stall.
        return waiting&&canSlow&&now>=cueStart-.75&&now<=cueStart+4?AdaptiveDubScheduler.MIN_VIDEO:1;
    }
}
