package dev.ihorshevchuk.piper.engine;

/**
 * JNI ABI adapter for piper-kotlin's libpiper_jni from the upstream Android
 * 1.1 (0295dce) release. All calls are confined to BiliDub's Piper worker.
 * See PIPER-NOTICES.md for upstream GPL source and provenance.
 */
public final class PiperEngine {
    private static boolean loaded;
    public static synchronized void load(java.io.File dir){
        if(loaded)return;
        if(dir==null)System.loadLibrary("piper_jni");
        else {System.load(new java.io.File(dir,"libonnxruntime.so").getAbsolutePath());System.load(new java.io.File(dir,"libpiper_jni.so").getAbsolutePath());}
        loaded=true;
    }
    public native long nativeCreate(String modelPath,String configPath,String espeakDataPath,String dataDir,String g2pwModelDir,int threads);
    public native void nativeDestroy(long handle);
    public native float[] nativeDefaultOptions(long handle);
    public native int nativeSynthesizeStart(long handle,String text,int speakerId,float lengthScale,float noiseScale,float noiseWScale);
    public native float[] nativeSynthesizeNext(long handle);
    public native int nativeLastChunkSampleRate(long handle);
    public native void nativeEndSession(long handle);
    public native String nativeVersion();
}
