package io.nmd29.wvttsbridge;

import io.nmd29.wvttsbridge.subtitle_asr.AsrRuntime;
import io.nmd29.wvttsbridge.runtime.PiperModels;

import java.io.File;

/** Target of the pinned Sherpa wrappers' loadLibrary call. */
public final class SherpaLoader {
    private static String path;
    private static boolean loaded;
    public static synchronized void prepare(File file)throws Exception {
        if(loaded)return;
        String candidate=file.getCanonicalPath();
        if(!file.isFile())throw new java.io.IOException("Chưa cài runtime ASR");
        // Verify the binary before any JNI call; the model manager never loads it.
        if(!AsrRuntime.SHA.equals(PiperModels.sha(file)))throw new java.io.IOException("Runtime ASR sai SHA-256");
        path=candidate;
    }
    public static synchronized void loadLibrary(String name){
        if(!"sherpa-onnx-jni".equals(name)||path==null)throw new UnsatisfiedLinkError("ASR runtime not prepared");
        if(!loaded){System.load(path);loaded=true;}
    }
}
