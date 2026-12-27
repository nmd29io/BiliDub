package io.nmd29.wvttsbridge.subtitle_asr;

import java.util.Arrays;

/** One conservative speech envelope within the existing bounded PCM window.
 * Keep natural gaps between speech segments and do not alter MPV's audio. */
final class VadWindow {
    static final int RATE=16000,FRAME=512,PAD=3200,MIN_GATE=RATE/2;
    final int first,last,length;
    VadWindow(int first,int last,int length){
        if(first<0||last<first||last>length)throw new IllegalArgumentException("Invalid VAD span");
        this.first=first;this.last=last;this.length=length;
    }
    static VadWindow whole(int length){return new VadWindow(0,length,length);}
    static VadWindow detected(int length,long first,long last){
        if(length<MIN_GATE)return whole(length); // preserve short end-of-media phrases
        if(first==-1&&last==-1)return new VadWindow(0,0,length);
        if(first<0||last<=first||first>=length||last>(long)length+FRAME)throw new IllegalArgumentException("Invalid VAD segment");
        int a=(int)Math.max(0,first-PAD),b=(int)Math.min(length,last+PAD);
        return new VadWindow(a,b,length);
    }
    boolean silent(){return last==first;}
    float[] audio(float[] samples){if(samples.length!=length)throw new IllegalArgumentException("PCM size changed");return first==0&&last==length?samples:Arrays.copyOfRange(samples,first,last);}
    double[] bounds(double start,double end){
        double a=Math.min(end,start+first/(double)RATE),b=Math.min(end,start+last/(double)RATE);
        return b>a?new double[]{a,b}:new double[]{start,end};
    }
}
