package io.nmd29.wvttsbridge;

import android.content.Context;
import java.io.*;

/** Strategy: runtime-specific storage, integrity and acquisition. No UI responsibilities. */
enum RuntimeModule {
    MPV("MPV","0.2.1 · ARM64","18,31 MiB"){
        boolean installed(Context c){return MpvRuntime.available(c);}
        boolean bundled(Context c){return MpvRuntime.bundled(c);}
        File directory(Context c){return MpvRuntime.directory(c);}
        long bytes(Context c){return MpvRuntimePack.bytes(directory(c));}
        void verify(Context c)throws Exception{MpvRuntimePack.verify(directory(c));}
        void download(Context c,PiperCatalog.Job j,PiperCatalog.Progress p)throws Exception{MpvRuntimeDownload.download(directory(c),c.getCacheDir(),j,p);MpvRuntime.changed();}
        void install(Context c,InputStream in,PiperCatalog.Job j)throws Exception{MpvRuntimePack.install(in,directory(c),false,j::check);MpvRuntime.changed();}
        void remove(Context c)throws Exception{MpvRuntimePack.delete(directory(c));MpvRuntime.changed();}
    },
    PIPER("Piper","1.1 · ARM64 · ONNX / eSpeak","41,53 MiB"){
        boolean installed(Context c){return PiperRuntime.available(c);}
        boolean bundled(Context c){return PiperRuntime.bundled(c);}
        File directory(Context c){return PiperNativePack.directory(c);}
        long bytes(Context c){return PiperNativePack.size(directory(c));}
        void verify(Context c)throws Exception{PiperNativePack.verify(c);}
        void download(Context c,PiperCatalog.Job j,PiperCatalog.Progress p)throws Exception{PiperNativeDownload.download(c,j,p);}
        void install(Context c,InputStream in,PiperCatalog.Job j)throws Exception{PiperNativePack.install(c,in,j);}
        void remove(Context c)throws Exception{PiperRuntime.deleteDownloaded(c);}
    };
    private volatile boolean damaged;
    boolean damaged(){return damaged;}
    void setDamaged(boolean value){damaged=value;}
    final String title,version,downloadSize;
    RuntimeModule(String title,String version,String size){this.title=title;this.version=version;downloadSize=size;}
    abstract boolean installed(Context c);
    abstract boolean bundled(Context c);
    abstract File directory(Context c);
    abstract long bytes(Context c);
    abstract void verify(Context c)throws Exception;
    abstract void download(Context c,PiperCatalog.Job j,PiperCatalog.Progress p)throws Exception;
    abstract void install(Context c,InputStream in,PiperCatalog.Job j)throws Exception;
    abstract void remove(Context c)throws Exception;
}
