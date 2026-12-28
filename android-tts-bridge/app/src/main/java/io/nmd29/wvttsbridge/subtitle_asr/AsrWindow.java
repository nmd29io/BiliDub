package io.nmd29.wvttsbridge.subtitle_asr;

/** Fixed bounded windows, absolute media timestamps. Never process an unlimited queue. */
final class AsrWindow {
    static final double CHUNK=4, ADAPTIVE=8, AHEAD=18, LATE=0.75;
    static double grid(double position){return grid(position,CHUNK);}
    static double grid(double position,double chunk){return Math.floor(Math.max(0,position)/chunk)*chunk;}
    static double next(double cursor,double playback,double duration,double costSeconds){
        return next(cursor,playback,duration,costSeconds,CHUNK);}
    static double next(double cursor,double playback,double duration,double costSeconds,double chunk){
        if(cursor>=duration-.02)return cursor;
        if(cursor+chunk>playback-LATE)return grid(cursor,chunk);
        // If the worker falls behind, reserve enough lead for inference and TTS,
        // rather than repeatedly recognizing already-expired dialogue.
        double lead=Math.max(2,Math.min(8,costSeconds+1.5));
        return Math.max(grid(playback,chunk),Math.min(Math.ceil((playback+lead)/chunk)*chunk,grid(Math.max(0,duration-.02),chunk)));
    }
    static boolean ready(double start,double playback,double duration){
        return ready(start,playback,duration,CHUNK);}
    static boolean ready(double start,double playback,double duration,double chunk){return start<duration-.02&&Math.min(duration,start+chunk)<=playback+AHEAD;
    }
    static double end(double start,double duration){return end(start,duration,CHUNK);}
    static double end(double start,double duration,double chunk){return Math.min(duration,start+chunk);}
    static boolean publish(double end,double playback){return end>playback;}
    static byte[] wave(float[] samples){
        java.nio.ByteBuffer b=java.nio.ByteBuffer.allocate(44+samples.length*2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R','I','F','F'}).putInt(36+samples.length*2).put(new byte[]{'W','A','V','E','f','m','t',' '});
        b.putInt(16).putShort((short)1).putShort((short)1).putInt(16000).putInt(32000).putShort((short)2).putShort((short)16);
        b.put(new byte[]{'d','a','t','a'}).putInt(samples.length*2);
        for(float v:samples)b.putShort((short)Math.round(Math.max(-1,Math.min(1,v))*32767));
        return b.array();
    }
    /** Conservative leading/trailing silence trim; timestamps are segment estimates. */
    static double[] bounds(float[] samples,double start,double end){
        final int block=320;int first=-1,last=-1;
        for(int i=0;i<samples.length;i+=block){
            double e=0;int n=Math.min(block,samples.length-i);for(int j=0;j<n;j++)e+=samples[i+j]*samples[i+j];
            if(e/n>0.000003){if(first<0)first=i;last=i+n;}
        }
        if(first<0)return new double[]{start,end};
        double a=Math.max(start,start+(first-1600)/16000.0),b=Math.min(end,start+(last+1600)/16000.0);
        return b-a>=.25?new double[]{a,b}:new double[]{start,end};
    }
    static boolean quiet(float[] samples){
        // Conservative digital silence only; not a learned VAD.
        double e=0;for(float x:samples)e+=x*x;return samples.length==0||e/samples.length<0.0000001;
    }
}
