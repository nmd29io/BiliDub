package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Optional ARM64 speech runtimes. Only hashes embedded in the signed APK are trusted. */
public enum SpeechRuntimePack {
    TINYASR("tinyasr", "TinyASR · Rust / VAD", "libbilidub-tinyasr.so", "silero_vad.onnx"),
    DONG("donglao", "DongLaoTTS · ggml / SEA G2P", "libbilidub-donglao.so", "sea_g2p.bin", "bich-tinh.f32");

    public final String id, title, zipName;
    private final String[] names;
    private boolean loaded, failed;
    SpeechRuntimePack(String id,String title,String...names){
        this.id=id;this.title=title;this.names=names;zipName="BiliDub-"+id+"-arm64.zip";
    }
    static SpeechRuntimePack forModel(HuggingFacePolicy.Spec spec){return spec.asr()?TINYASR:DONG;}
    public File directory(Context c){return new File(c.getFilesDir(),id+"-runtime-v1");}
    public File file(Context c,String name){
        if(!Arrays.asList(names).contains(name))throw new IllegalArgumentException("Unknown runtime file");
        return new File(directory(c),name);
    }
    private static final long MAX_BYTES=96L*1024*1024;
    private static final String MARKER="verified-v1";
    private static final class Part {
        final long bytes;final String sha;
        Part(long bytes,String sha){this.bytes=bytes;this.sha=sha;}
    }
    private Map<String,Part> expected(Context c)throws Exception{
        if(!MpvRuntime.supported())throw new IOException("Runtime chỉ hỗ trợ ARM64");
        Map<String,Part> parts=new LinkedHashMap<>();long total=0;
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(c.getAssets().open(id+"-runtime-sha256.txt"),StandardCharsets.US_ASCII))){
            for(int i=0;i<names.length;i++){
                String line=reader.readLine();if(line==null||line.length()>160)throw new IOException("Thiếu manifest runtime");
                String[] fields=line.split(" ");
                if(fields.length!=3||!fields[0].matches("[0-9a-f]{64}")||!fields[1].matches("[1-9][0-9]{0,8}")||!Arrays.asList(names).contains(fields[2]))throw new IOException("Manifest runtime không hợp lệ");
                long size=Long.parseLong(fields[1]);total+=size;
                if(total>MAX_BYTES||parts.put(fields[2],new Part(size,fields[0]))!=null)throw new IOException("Manifest runtime trùng file hoặc quá lớn");
            }
            if(reader.readLine()!=null)throw new IOException("Manifest runtime có file thừa");
        }
        return parts;
    }
    private String fingerprint(Map<String,Part> parts){
        StringBuilder b=new StringBuilder();for(String name:names){Part p=parts.get(name);b.append(p.sha).append(' ').append(p.bytes).append(' ').append(name).append('\n');}return b.toString();
    }
    public boolean supported(Context c){try{expected(c);return true;}catch(Exception e){return false;}}
    public synchronized boolean installed(Context c){
        try{
            Map<String,Part> parts=expected(c);File dir=directory(c);
            byte[] mark=fingerprint(parts).getBytes(StandardCharsets.US_ASCII);File marker=new File(dir,MARKER);
            if(marker.length()!=mark.length||!Arrays.equals(mark,Files.readAllBytes(marker.toPath())))return false;
            for(String name:names){File f=new File(dir,name);if(!f.isFile()||f.length()!=parts.get(name).bytes)return false;}
            return true;
        }catch(Exception e){return false;}
    }
    public synchronized boolean ready(Context c){return !failed&&installed(c);}
    public long bytes(Context c){try{long n=0;for(Part p:expected(c).values())n+=p.bytes;return n;}catch(Exception e){return 0;}}
    private void verify(File dir,Map<String,Part> parts,PiperCatalog.Job job)throws Exception{
        for(String name:names){
            if(job!=null)job.check();File f=new File(dir,name);Part p=parts.get(name);
            if(!f.isFile()||f.length()!=p.bytes||!p.sha.equals(PiperModels.sha(f)))throw new IOException("Sai SHA-256 runtime · "+name);
            if(job!=null)job.check();
        }
    }
    public synchronized void verify(Context c,PiperCatalog.Job job)throws Exception{verify(directory(c),expected(c),job);}
    public synchronized void prepare(Context c)throws Exception{
        if(!ready(c))throw new IOException("Cần nhập "+zipName+" đúng bản APK");
        if(loaded)return;
        verify(c,null);
        try{System.load(file(c,names[0]).getCanonicalPath());loaded=true;}
        catch(Exception|LinkageError e){failed=true;throw new IOException("Runtime không tương thích; khởi động lại app",e);}
    }
    public synchronized void install(Context c,InputStream input,PiperCatalog.Job job)throws Exception{
        Map<String,Part> parts=expected(c);File dest=directory(c);
        if(loaded||failed)throw new IOException("Buộc dừng và mở lại BiliDub trước khi thay runtime");
        if(dest.exists())throw new IOException("Xóa runtime cũ trước khi nhập lại");
        if(c.getFilesDir().getUsableSpace()<bytes(c)+4L*1024*1024)throw new IOException("Không đủ bộ nhớ trống");
        File stage=Files.createTempDirectory(c.getFilesDir().toPath(),id+"-runtime-stage-").toFile();
        try(ZipInputStream zip=new ZipInputStream(input)){
            Set<String> seen=new HashSet<>();ZipEntry e;byte[] buffer=new byte[65536];
            while((e=zip.getNextEntry())!=null){
                job.check();String name=e.getName();Part p=parts.get(name);
                if(e.isDirectory()||p==null||!seen.add(name))throw new IOException("ZIP runtime chứa file lạ hoặc trùng");
                File f=new File(stage,name);long total=0;
                try(OutputStream out=new FileOutputStream(f)){
                    int n;while((n=zip.read(buffer))!=-1){job.check();total+=n;if(total>p.bytes)throw new IOException("File runtime quá lớn");out.write(buffer,0,n);}
                }
                if(total!=p.bytes||!f.setReadOnly())throw new IOException("File runtime không hợp lệ");
                zip.closeEntry();
            }
            if(seen.size()!=parts.size())throw new IOException("ZIP thiếu file runtime");
            verify(stage,parts,job);job.check();
            Files.write(new File(stage,MARKER).toPath(),fingerprint(parts).getBytes(StandardCharsets.US_ASCII),StandardOpenOption.CREATE_NEW);
            Files.move(stage.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE);
        }finally{if(stage.exists())MpvRuntimePack.delete(stage);}
    }
    public synchronized void remove(Context c)throws Exception{
        android.content.SharedPreferences prefs=c.getSharedPreferences("bridge",Context.MODE_PRIVATE);
        if(this==TINYASR&&HuggingFaceModels.isTiny(prefs.getString("asrModel",""))||this==DONG&&HuggingFacePolicy.DONG_ID.equals(prefs.getString("ttsEngine","")))throw new IOException("Chọn model/engine khác trước khi xóa");
        if(loaded||failed)throw new IOException("Buộc dừng và mở lại BiliDub trước khi xóa runtime");
        MpvRuntimePack.delete(directory(c));
    }
}
