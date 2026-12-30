package io.nmd29.wvttsbridge;

import android.content.Context;
import io.nmd29.wvttsbridge.runtime.SharedOrtPack;
import java.io.File;
import java.io.IOException;

/** One verified shared ONNX Runtime per process for Sherpa and offline MT. */
public final class SherpaLoader {
    private static volatile boolean loaded,sharedFailed;
    public static boolean isLoaded(){return loaded&&!sharedFailed;}
    public static boolean ready(Context c){return !sharedFailed&&SharedOrtPack.installed(c)&&SharedOrtPack.cppAvailable(c);}
    public static synchronized void prepare(Context c)throws Exception{
        if(!ready(c))throw new IOException(sharedFailed?"Runtime chung lỗi; cần khởi động lại":"Chưa cài ONNX Runtime chung hoặc thiếu C++ runtime MPV");
        if(loaded)return;
        SharedOrtPack.verify(c);
        File dir=SharedOrtPack.directory(c);
        try{
            System.load(SharedOrtPack.cpp(c).getCanonicalPath());
            for(String lib:SharedOrtPack.LIBRARIES)System.load(new File(dir,lib).getCanonicalPath());
            loaded=true;
        }catch(Exception|LinkageError e){sharedFailed=true;throw new IOException("Runtime chung không tương thích; cần khởi động lại",e);}
    }
    public static synchronized void loadLibrary(String name){
        if(!"sherpa-onnx-jni".equals(name)||!isLoaded())throw new UnsatisfiedLinkError("Shared ONNX runtime not prepared");
    }
}
