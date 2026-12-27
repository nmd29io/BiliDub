package com.k2fsa.sherpa.onnx;
import java.nio.charset.StandardCharsets;
/** Prototype only: consumes the native SEA-G2P dictionary and pinned Nano metadata. */
public final class BiliNanoText implements AutoCloseable {
    private long handle;
    public BiliNanoText(String directory,String dictionary,int threads) {
        handle=open(utf8(directory),utf8(dictionary),threads);
        if(handle==0)throw new IllegalStateException("Nano text runtime");
    }
    public synchronized float[] synthesize(String text,int steps,int seed) {
        if(handle==0)throw new IllegalStateException("Closed");
        return generate(handle,utf8(text),steps,seed);
    }
    @Override public synchronized void close() { if(handle!=0){close(handle);handle=0;} }
    private static byte[] utf8(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static native long open(byte[] dir,byte[] dictionary,int threads);
    private static native float[] generate(long handle,byte[] text,int steps,int seed);
    private static native void close(long handle);
}
