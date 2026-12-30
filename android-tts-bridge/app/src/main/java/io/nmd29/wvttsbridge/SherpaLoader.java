package io.nmd29.wvttsbridge;

import android.content.Context;
import io.nmd29.wvttsbridge.subtitle_asr.AsrRuntime;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.runtime.SharedOrtPack;
import java.io.File;
import java.io.IOException;

/** Both Sherpa wrappers and offline MT use exactly one runtime regime per process. */
public final class SherpaLoader {
    private static String path;
    private static boolean loaded,shared,sharedFailed;
    public static synchronized boolean sharedAllowed(){return !sharedFailed&&(shared||!loaded);}
    public static synchronized void prepare(Context c)throws Exception{
        if(loaded)return;
        if(SharedOrtPack.installed(c)&&SharedOrtPack.cppAvailable(c)&&sharedAllowed()){
            try{prepareShared(c);return;}catch(Exception e){if(sharedFailed)throw e;/* verification failed before loading any executable; keep existing Sherpa */}
        }
        if(sharedFailed)throw new IOException("Runtime chung lỗi; xóa gói và khởi động lại app");
        prepare(AsrRuntime.file(c));
    }
    public static synchronized void prepare(File file)throws Exception {
        if(loaded)return;
        if(sharedFailed)throw new IOException("Cần khởi động lại runtime");
        String candidate=file.getCanonicalPath();
        if(!file.isFile())throw new IOException("Chưa cài runtime ASR");
        if(!AsrRuntime.SHA.equals(PiperModels.sha(file)))throw new IOException("Runtime ASR sai SHA-256");
        path=candidate;
    }
    public static synchronized void prepareShared(Context c)throws Exception{
        if(shared)return;
        if(!sharedAllowed())throw new IOException("Buộc dừng rồi mở lại app để đổi runtime chung");
        SharedOrtPack.verify(c);
        File dir=SharedOrtPack.directory(c);
        // Never revert to the statically linked Sherpa after a partial dynamic load.
        sharedFailed=true;
        try{
            System.load(SharedOrtPack.cpp(c).getCanonicalPath());
            for(String lib:SharedOrtPack.LIBRARIES)System.load(new File(dir,lib).getCanonicalPath());
            path=new File(dir,"libsherpa-onnx-jni.so").getCanonicalPath();loaded=true;shared=true;sharedFailed=false;
        }catch(LinkageError e){throw new IOException("Runtime chung không tương thích; cần khởi động lại",e);}
    }
    public static synchronized void loadLibrary(String name){
        if(!"sherpa-onnx-jni".equals(name)||path==null||sharedFailed)throw new UnsatisfiedLinkError("ASR runtime not prepared");
        if(!loaded){System.load(path);loaded=true;}
    }
}
