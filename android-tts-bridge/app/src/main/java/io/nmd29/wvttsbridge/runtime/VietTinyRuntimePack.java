package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.zip.*;

/** Independent optional QuickJS/letters JNI pack. Existing shared Sherpa/ORT
 * manifests and binaries never change; trust only the hash inside the signed APK. */
public final class VietTinyRuntimePack {
    private VietTinyRuntimePack(){}
    public static final String ID="viettiny-quickjs-0.19.0-v1", LIB="libbilidub-viettiny.so", MANIFEST="viettiny-quickjs-sha256.txt";
    private static final long MAX_BYTES=4*1024*1024;
    private static volatile boolean loaded,failed;
    public static File directory(Context c){return new File(c.getFilesDir(),ID);}
    private static String expected(Context c)throws IOException{
        try(InputStream in=c.getAssets().open(MANIFEST)){
            byte[] buf=new byte[128];int used=0,n;
            while(used<buf.length&&(n=in.read(buf,used,buf.length-used))!=-1)used+=n;
            if(used==buf.length)throw new IOException("Manifest QuickJS không hợp lệ");
            String hash=new String(buf,0,used,StandardCharsets.US_ASCII).trim();
            if(!hash.matches("[0-9a-f]{64}"))throw new IOException("Thiếu SHA-256 QuickJS");
            return hash;
        }
    }
    public static boolean supported(Context c){try{expected(c);return true;}catch(IOException e){return false;}}
    public static boolean installed(Context c){
        File d=directory(c),lib=new File(d,LIB);
        try{
            File marker=new File(d,"verified-v1");
            return lib.isFile()&&lib.length()>0&&lib.length()<=MAX_BYTES&&marker.isFile()&&marker.length()==64&&
                expected(c).equals(new String(Files.readAllBytes(marker.toPath()),StandardCharsets.US_ASCII));
        }catch(IOException e){return false;}
    }
    public static boolean ready(Context c){return !failed&&installed(c);}
    private static void verify(Context c,File dir)throws Exception{
        File f=new File(dir,LIB);
        if(!f.isFile()||f.length()<=0||f.length()>MAX_BYTES||!expected(c).equals(PiperModels.sha(f)))
            throw new IOException("Runtime QuickJS sai SHA-256");
    }
    public static synchronized void verify(Context c)throws Exception{verify(c,directory(c));}
    public static synchronized void prepare(Context c)throws Exception{
        if(!ready(c))throw new IOException("Cần nhập runtime QuickJS VietTiny hoặc khởi động lại app");
        if(loaded)return;
        verify(c);
        try{System.load(new File(directory(c),LIB).getCanonicalPath());loaded=true;}
        catch(Exception|LinkageError e){failed=true;throw new IOException("Runtime QuickJS không tương thích; khởi động lại app",e);}
    }
    public static synchronized void install(Context c,InputStream input,PiperCatalog.Job job)throws Exception{
        expected(c);File dst=directory(c);
        if(loaded)throw new IOException("Khởi động lại app trước khi thay runtime VietTiny");
        if(dst.exists())throw new IOException("Xóa runtime VietTiny cũ trước khi nhập lại");
        File stage=Files.createTempDirectory(c.getFilesDir().toPath(),"viettiny-runtime-stage-").toFile();
        try(ZipInputStream zip=new ZipInputStream(input)){
            ZipEntry entry=zip.getNextEntry();
            if(entry==null||entry.isDirectory()||!LIB.equals(entry.getName()))throw new IOException("ZIP QuickJS không hợp lệ");
            File lib=new File(stage,LIB);
            try(OutputStream out=new FileOutputStream(lib)){
                byte[] b=new byte[65536];int n;long total=0;
                while((n=zip.read(b))!=-1){job.check();total+=n;if(total>MAX_BYTES)throw new IOException("Runtime QuickJS quá lớn");out.write(b,0,n);}
            }
            if(zip.getNextEntry()!=null)throw new IOException("ZIP QuickJS chứa file thừa");
            verify(c,stage);job.check();
            if(!lib.setReadOnly())throw new IOException("Không khóa được runtime QuickJS");
            Files.write(new File(stage,"verified-v1").toPath(),expected(c).getBytes(StandardCharsets.US_ASCII),StandardOpenOption.CREATE_NEW);
            Files.move(stage.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE);
        }finally{if(stage.exists())MpvRuntimePack.delete(stage);}
    }
    public static synchronized void remove(Context c)throws Exception{
        if(VietTinyModels.ENGINE.equals(TtsChoices.prefs(c).getString("ttsEngine","")))throw new IOException("Chọn bộ máy TTS khác trước khi xóa runtime VietTiny");
        if(loaded)throw new IOException("Khởi động lại app trước khi xóa runtime VietTiny");
        MpvRuntimePack.delete(directory(c));
    }
}
