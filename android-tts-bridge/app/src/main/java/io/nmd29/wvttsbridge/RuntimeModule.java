package io.nmd29.wvttsbridge;

import android.content.Context;
import java.io.*;

/** Strategy: runtime-specific storage, integrity and acquisition. No UI responsibilities. */
enum RuntimeModule {
    PIPER("Âm vị Piper","eSpeak · dữ liệu phát âm","5,86 MiB"){
        boolean installed(Context c){return PiperNativePack.available(c);}
        boolean bundled(Context c){return false;}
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
