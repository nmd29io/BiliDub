package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.json.JSONObject;

/** Optional shared Sherpa/MT native pack. Only a manifest embedded in the signed APK is trusted. */
public final class SharedOrtPack {
    private SharedOrtPack(){}
    public static final String[] LIBRARIES={"libonnxruntime.so","libsherpa-onnx-jni.so","libbilidub-mt.so"};
    public static final String ID="shared-ort-sherpa-2.0.4-v1";
    public static File directory(Context c){return new File(c.getFilesDir(),ID);}
    private static JSONObject manifest(Context c)throws Exception{return manifest(c,"shared-ort-manifest.json");}
    private static JSONObject manifest(Context c,String asset)throws Exception{
        try(InputStream in=c.getAssets().open(asset)){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[1024];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>8192)throw new IOException("Manifest quá lớn");out.write(buffer,0,n);}byte[] bytes=out.toByteArray();
            JSONObject result=new JSONObject(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));
            if(!"sherpa-2.0.4-mt-v1".equals(result.getString("abi")))throw new IOException("Runtime không tương thích");
            JSONObject files=result.getJSONObject("files");
            if(files.length()!=LIBRARIES.length)throw new IOException("Manifest không hợp lệ");
            for(String lib:LIBRARIES)if(!files.getString(lib).matches("[a-f0-9]{64}"))throw new IOException("SHA-256 không hợp lệ");
            return files;
        }
    }
    public static boolean supported(Context c){try{manifest(c);return true;}catch(Exception e){return false;}}
    public static boolean installed(Context c){
        if(!supported(c)||!new File(directory(c),"verified-v1").isFile())return false;
        for(String lib:LIBRARIES)if(!new File(directory(c),lib).isFile())return false;
        return true;
    }
    private static void verify(Context c,File dir)throws Exception{
        JSONObject current=manifest(c),previous=null;
        try{previous=manifest(c,"shared-ort-compat-178.json");}catch(Exception ignored){}
        boolean matchesCurrent=true,matchesPrevious=previous!=null;
        for(String lib:LIBRARIES){
            String hash=PiperModels.sha(new File(dir,lib));
            matchesCurrent&=current.getString(lib).equals(hash);
            if(previous!=null)matchesPrevious&=previous.getString(lib).equals(hash);
        }
        if(!matchesCurrent&&!matchesPrevious)throw new IOException("Runtime sai SHA-256 hoặc không cùng bộ thư viện");
    }
    public static boolean cppAvailable(Context c){
        return new File(MpvRuntime.directory(c),"libc++_shared.so").isFile();
    }
    public static File cpp(Context c)throws Exception{
        File f=new File(MpvRuntime.directory(c),"libc++_shared.so");
        String hash=PiperModels.sha(f);
        if(!hash.equals("847810e36da84d5f3c4e5feb6bb7e5c83218cb6f38869093317c9211f5a66053")&&!hash.equals("7466ed097631a564ed6bff0b47768caa76bf03270d2047b5a65c03f497b824df"))throw new IOException("C++ runtime MPV không tương thích");
        return f;
    }
    public static synchronized void verify(Context c)throws Exception{verify(c,directory(c));cpp(c);}
    public static synchronized void install(Context c,InputStream input,PiperCatalog.Job job)throws Exception{
        manifest(c);File dst=directory(c);if(installed(c))throw new IOException("Xóa runtime hiện tại trước khi nhập lại");
        File tmp=Files.createTempDirectory(c.getFilesDir().toPath(),"shared-ort-").toFile();
        try(ZipInputStream zip=new ZipInputStream(input)){
            Set<String> names=new HashSet<>(Arrays.asList(LIBRARIES));ZipEntry e;long total=0;
            while((e=zip.getNextEntry())!=null){
                if(e.isDirectory()||!names.remove(e.getName()))throw new IOException("ZIP runtime không hợp lệ");
                File out=new File(tmp,e.getName());
                try(OutputStream stream=new FileOutputStream(out)){
                    byte[] b=new byte[65536];int n;while((n=zip.read(b))!=-1){job.check();total+=n;if(total>120L*1024*1024)throw new IOException("Runtime quá lớn");stream.write(b,0,n);}
                }
                if(!out.setReadOnly())throw new IOException("Không khóa được thư viện");
            }
            if(!names.isEmpty())throw new IOException("Thiếu thư viện runtime");
            verify(c,tmp);job.check();new File(tmp,"verified-v1").createNewFile();
            if(dst.exists())MpvRuntimePack.delete(dst);
            Files.move(tmp.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE);
        }finally{if(tmp.exists())MpvRuntimePack.delete(tmp);}
    }
    public static void remove(Context c)throws Exception{
        TranslationRuntime.unload();MpvRuntimePack.delete(directory(c));
    }
}
