package io.nmd29.wvttsbridge.narration;

/** Pure planning policy. Cue times are media seconds; WAV durations are 1x wall seconds. */
final class AdaptiveDubScheduler {
    static final int LOOKAHEAD=10;
    static final double MAX_DELAY=.5, MAX_TTS=1.30, MIN_VIDEO=.85;
    static final class Plan {
        final double speech,video,delay;
        Plan(double speech,double video,double delay){this.speech=speech;this.video=video;this.delay=delay;}
    }
    static Plan plan(double now,double userRate,double remaining,double[] starts,double[] lengths,int count,double boundary,boolean canSlow){
        if(count==0&&remaining<=0)return new Plan(1,1,0);
        double rate=Math.max(.1,userRate);
        Plan best=null;
        // First preserve requested video speed; then trade extra wall time for recovery.
        for(int v=0;v<=(canSlow?3:0);v++){
            double video=1-v*.05;
            for(int s=0;s<=6;s++){
                double speech=1+s*.05, clock=rate*video;
                double finish=remaining/(rate*speech),late=0;
                for(int i=0;i<count;i++){
                    double scheduled=(starts[i]-now)/clock;
                    double start=Math.max(finish,Math.max(0,scheduled));
                    late=Math.max(late,(start-scheduled)*clock);
                    finish=start+Math.max(0,lengths[i])/(rate*speech);
                }
                double tail=Double.isFinite(boundary)?Math.max(0,(finish-(boundary-now)/clock)*clock):0;
                double delay=Math.max(late,tail);
                Plan candidate=new Plan(speech,video,delay);
                if(delay<=MAX_DELAY+1e-6)return candidate;
                if(best==null||delay<best.delay-1e-6||Math.abs(delay-best.delay)<1e-6&&speech/video<best.speech/best.video)best=candidate;
            }
        }
        return best;
    }
    /** RIFF/WAVE duration from actual PCM data size and byte rate, including nonstandard chunk order. */
    static double wavSeconds(byte[] data){
        if(data==null||data.length<12||!tag(data,0,"RIFF")||!tag(data,8,"WAVE"))return Double.NaN;
        long rate=0,bytes=0;
        for(int i=12;i<=data.length-8;){
            long size=u32(data,i+4);long end=(long)i+8+size;
            if(end>data.length)return Double.NaN;
            if(tag(data,i,"fmt ")&&size>=16)rate=u32(data,i+16);
            if(tag(data,i,"data"))bytes+=size;
            long next=end+(size&1);if(next>data.length)break;i=(int)next;
        }
        return rate>0&&bytes>0?bytes/(double)rate:Double.NaN;
    }
    private static long u32(byte[] x,int p){return (x[p]&255L)|((x[p+1]&255L)<<8)|((x[p+2]&255L)<<16)|((x[p+3]&255L)<<24);}
    private static boolean tag(byte[] x,int p,String s){for(int i=0;i<4;i++)if(x[p+i]!=(byte)s.charAt(i))return false;return true;}
}

/** Speech-only grouping; original transcript and cue identity never change. */
