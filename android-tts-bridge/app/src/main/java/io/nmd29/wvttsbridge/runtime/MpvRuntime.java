package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import java.io.*;
import is.xyz.mpv.MPV;

/** Runtime survives normal APK updates in the app's private files directory. */
public final class MpvRuntime {
    public static File directory(Context c){return new File(c.getFilesDir(),MpvRuntimePack.ID);}
    static boolean bundled(Context c){return new File(c.getApplicationInfo().nativeLibraryDir,"libplayer.so").isFile();}
    public static boolean supported(){return android.os.Process.is64Bit()&&java.util.Arrays.asList(android.os.Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a");}
    public static boolean available(Context c){return supported()&&(bundled(c)||MpvRuntimePack.available(directory(c)));}
    private static boolean loaded,restartRequired;
    static synchronized boolean restartRequired(){return restartRequired||failed!=null;}
    public static synchronized void changed(){if(loaded||failed!=null)restartRequired=true;}
    public static boolean usable(Context c){return available(c)&&!RuntimeModule.MPV.damaged()&&!restartRequired();}
    private static Throwable failed;
    public static synchronized void ensureLoaded(Context c)throws Exception {
        if(!supported())throw new IOException("MPV chỉ hỗ trợ Android ARM64 64-bit");
        if(restartRequired())throw new IOException("Cần buộc dừng BiliDub và mở lại để nạp runtime");
        if(RuntimeModule.MPV.damaged())throw new IOException("MPV runtime cần sửa");
        if(bundled(c)||loaded)return;
        if(failed!=null)throw new IOException("MPV chưa tải được · khởi động lại ứng dụng",failed);
        File dir=directory(c);
        if(!MpvRuntimePack.available(dir))throw new IOException("Chưa cài MPV Runtime");
        MpvRuntimePack.verify(dir);
        // The pinned MPV 0.2.1 wrapper normally calls loadLibrary in its constructor.
        // Preload the exact ELF dependencies and mark only this wrapper's loader flag.
        java.lang.reflect.Field flag=MPV.class.getDeclaredField("systemLibraryLoaded");
        if(flag.getType()!=boolean.class||!java.lang.reflect.Modifier.isStatic(flag.getModifiers()))throw new IOException("MPV wrapper không tương thích");
        flag.setAccessible(true);
        try{
            for(MpvRuntimePack.Entry e:MpvRuntimePack.ENTRIES)System.load(new File(dir,e.name).getAbsolutePath());
            flag.setBoolean(null,true);loaded=true;
        }catch(Throwable e){failed=e;throw new IOException("Không nạp được MPV runtime: "+e.getClass().getSimpleName(),e);}
    }
}
