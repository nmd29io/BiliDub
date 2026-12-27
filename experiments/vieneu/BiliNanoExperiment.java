package com.k2fsa.sherpa.onnx;

/** Experimental ABI only. Caller must first load the rebuilt Sherpa JNI library. */
public final class BiliNanoExperiment implements AutoCloseable {
    private long handle;
    public BiliNanoExperiment(String modelDir,int threads){
        handle=open(modelDir,threads);
        if(handle==0)throw new IllegalStateException("Nano runtime");
    }
    public synchronized float[] synthesize(long[] ids,long bos,long eos,long pad,float[] spk,float[] style,
            float[] nullSpk,float[] nullStyle,float fps,int steps,float cfg,float sway,float speed,int seed){
        if(handle==0)throw new IllegalStateException("Closed");
        return generate(handle,ids,bos,eos,pad,spk,style,nullSpk,nullStyle,fps,steps,cfg,sway,speed,seed);
    }
    @Override public synchronized void close(){if(handle!=0){close(handle);handle=0;}}
    private static native long open(String dir,int threads);
    private static native float[] generate(long handle,long[] ids,long bos,long eos,long pad,float[] spk,float[] style,
            float[] nullSpk,float[] nullStyle,float fps,int steps,float cfg,float sway,float speed,int seed);
    private static native void close(long handle);
}
