package io.nmd29.wvttsbridge.subtitle_asr;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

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
    static List<VadWindow> segments(int length,List<long[]> spans){
        ArrayList<VadWindow> out=new ArrayList<>();
        if(length<MIN_GATE){out.add(whole(length));return out;}
        for(long[] span:spans){
            VadWindow w=detected(length,span[0],span[1]);
            if(!out.isEmpty()){
                VadWindow prev=out.get(out.size()-1);
                if(w.first<=prev.last){out.set(out.size()-1,new VadWindow(prev.first,Math.max(prev.last,w.last),length));continue;}
            }
            if(!w.silent())out.add(w);
        }
        return out;
    }
    // AudioSet scores are independent: preserve any meaningful speech evidence.
    static boolean nonSpeech(float speech,float other){return speech<.12f&&other>.65f&&other-speech>.50f;}
    static boolean probe(double start){return ((long)Math.floor(start/8))%4==3;}
    boolean silent(){return last==first;}
    float[] audio(float[] samples){if(samples.length!=length)throw new IllegalArgumentException("PCM size changed");return first==0&&last==length?samples:Arrays.copyOfRange(samples,first,last);}
    double[] bounds(double start,double end){
        double a=Math.min(end,start+first/(double)RATE),b=Math.min(end,start+last/(double)RATE);
        return b>a?new double[]{a,b}:new double[]{start,end};
    }
}
