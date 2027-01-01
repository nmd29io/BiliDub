package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Optional official prompt archive, independent of the existing model and signed JNI runtime. */
public final class DongLaoVoicePack {
    private static volatile Map<String,DongLaoVoiceData.Voice> catalogue;
    private DongLaoVoicePack(){}
    public static Map<String,DongLaoVoiceData.Voice> catalogue(Context c)throws IOException{
        Map<String,DongLaoVoiceData.Voice> found=catalogue;
        if(found!=null)return found;
        synchronized(DongLaoVoicePack.class){
            if(catalogue==null)catalogue=DongLaoVoiceData.catalogue(new InputStreamReader(c.getAssets().open("donglao-voices.tsv"),StandardCharsets.UTF_8));
            return catalogue;
        }
    }
    public static File file(Context c){return new File(c.getFilesDir(),"donglao-voices-v1.npz");}
    public static boolean installed(Context c){File f=file(c);return f.isFile()&&!Files.isSymbolicLink(f.toPath())&&f.length()==DongLaoVoiceData.ARCHIVE_BYTES;}
    public static long bytes(){return DongLaoVoiceData.ARCHIVE_BYTES;}
    public static void verify(Context c)throws Exception{DongLaoVoiceData.verifyArchive(file(c),catalogue(c));}
    public static synchronized void download(Context c,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        File stage=Files.createTempFile(c.getFilesDir().toPath(),"donglao-voices-stage-",".part").toFile();
        try{
            PiperCatalog.download(job,DongLaoVoiceData.URL,stage,bytes(),(n,t)->{if(progress!=null)progress.update(n,bytes());});
            job.check();DongLaoVoiceData.verifyArchive(stage,catalogue(c));job.check();
            if(!stage.setReadOnly())throw new IOException("Không bảo vệ được gói giọng");
            Files.move(stage.toPath(),file(c).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(stage.toPath());}
    }
    public static synchronized void remove(Context c)throws Exception{
        if(DongLaoRuntime.selected(c)&&!DongLaoVoiceData.DEFAULT.equals(DongLaoRuntime.voice(c)))throw new IOException("Chọn Bích Tịnh hoặc bộ máy khác trước khi xóa");
        Files.deleteIfExists(file(c).toPath());
    }
    static byte[] prompt(Context c,String id)throws Exception{
        if(!catalogue(c).containsKey(id))throw new IOException("Giọng không thuộc danh mục DongLao");
        verify(c);
        return DongLaoVoiceData.extract(file(c),id);
    }
}
