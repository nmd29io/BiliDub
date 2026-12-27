package io.nmd29.wvttsbridge;

import android.content.Context;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Retain the original eSpeak directory. Legacy ZIP libraries are verified and discarded. */
final class PiperNativePack {
    static boolean supported(){return android.os.Process.is64Bit()&&java.util.Arrays.asList(android.os.Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a");}
    static final String ID="piper-1.1-0295dce-arm64-r1",NAME="BiliDub-Piper-1.1-ARM64-runtime.zip";
    static final String MANIFEST="piper-runtime-0295dce.tsv";
    static final String LIB="lib/arm64-v8a/",DATA="assets/espeak-ng-data/";
    static File directory(Context c){return new File(c.getFilesDir(),ID);}
    static File data(Context c){return new File(directory(c),DATA);}
    static boolean available(Context c){
        File d=directory(c);return supported()&&new File(d,"verified").isFile()&&new File(d,DATA+"phontab").isFile()&&new File(d,DATA+"vi_dict").isFile();
    }
    static void removeLegacy(Context c){
        File root=directory(c);
        try{VoiceCommit.removeLegacy(root);}
        catch(IOException e){BridgeLog.add("eSpeak · chưa dọn được thư viện cũ");}
        File stale=new File(c.getCacheDir(),"sherpa-piper-stage");
        new File(stale,"voice.onnx").delete();new File(stale,"tokens.txt").delete();stale.delete();
    }
    static long size(File f){if(f.isFile())return f.length();long n=0;File[] files=f.listFiles();if(files!=null)for(File x:files)n+=size(x);return n;}
    static Map<String,Entry> manifest(Context c)throws IOException{try(InputStream in=c.getAssets().open(MANIFEST)){return manifest(in);}}
    static final class Entry {final String path,sha;final long size;Entry(String p,long s,String h){path=p;size=s;sha=h;}}
    static Map<String,Entry> manifest(InputStream in)throws IOException{
        Map<String,Entry> result=new LinkedHashMap<>();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(in,"UTF-8"))){String line;while((line=r.readLine())!=null){
            String[] a=line.split("\t");if(a.length!=3||!a[2].matches("[a-f0-9]{64}")||!safe(a[0]))throw new IOException("Danh mục Piper lỗi");
            long size=Long.parseLong(a[1]);if(size<0||size>64L*1024*1024||result.put(a[0],new Entry(a[0],size,a[2]))!=null)throw new IOException("Danh mục Piper lỗi");
        }}
        if(result.size()<300||!result.containsKey(LIB+"libpiper_jni.so")||!result.containsKey(LIB+"libonnxruntime.so")||!result.containsKey(DATA+"vi_dict")||!result.containsKey(DATA+"phontab"))throw new IOException("Danh mục Piper thiếu");
        return result;
    }
    static boolean safe(String path){if(!path.startsWith(LIB)&&!path.startsWith(DATA))return false;for(String part:path.split("/",-1))if(part.isEmpty()||part.equals(".")||part.equals("..")||part.contains("\\"))return false;return true;}
    static void verify(File target,Map<String,Entry> entries)throws Exception{
        File root=target.getCanonicalFile();for(Entry e:entries.values()){
            File f=new File(root,e.path);if(!f.isFile()||!f.getCanonicalFile().equals(f))throw new IOException("Thiếu dữ liệu Piper");
            try(InputStream in=new FileInputStream(f)){copy(in,null,e,()->{});}
        }
    }
    static Map<String,Entry> dictionaries(Context c)throws IOException{
        Map<String,Entry> files=manifest(c);files.keySet().removeIf(k->k.startsWith(LIB));return files;
    }
    static void verify(Context c)throws Exception{verify(directory(c),dictionaries(c));}
    static void install(Context c,InputStream in,PiperCatalog.Job job)throws Exception{
        Map<String,Entry> data=dictionaries(c);
        if(valid(directory(c),data))return;
        try(Installer installer=new Installer(directory(c),data)){
            installer.legacy=manifest(c);
            installer.add(in,job::check);job.check();installer.commit();
        }
    }
    static boolean valid(File target,Map<String,Entry> entries){try{if(!new File(target,"verified").isFile())return false;verify(target,entries);return true;}catch(Exception e){return false;}}
    interface Check{void run()throws IOException;}
    static final class Installer implements Closeable {
        final File target,stage;final Map<String,Entry> pending;private Map<String,Entry> legacy;
        Installer(File target,Map<String,Entry> entries)throws IOException{
            this.target=target;pending=new LinkedHashMap<>(entries);File parent=target.getParentFile();
            if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Không tạo được thư mục Piper");
            stage=new File(parent,ID+".stage-"+UUID.randomUUID());if(!stage.mkdir())throw new IOException("Không tạo thư mục tạm");
        }
        void add(InputStream source,Check check)throws Exception{
            try(ZipInputStream zip=new ZipInputStream(source)){ZipEntry item;while((item=zip.getNextEntry())!=null){
                check.run();
                if(item.getName().startsWith(LIB)&&legacy!=null){
                    Entry skip=legacy.remove(item.getName());
                    if(skip==null||item.isDirectory())throw new IOException("Thư viện ngoài danh mục");
                    copy(zip,null,skip,check);zip.closeEntry();continue;
                }
                Entry e=pending.remove(item.getName());if(e==null||item.isDirectory())throw new IOException("Gói Piper có tệp không hợp lệ");
                File f=new File(stage,e.path);if(!f.getParentFile().isDirectory()&&!f.getParentFile().mkdirs())throw new IOException("Không tạo thư mục");
                try(FileOutputStream out=new FileOutputStream(f)){copy(zip,out,e,check);out.getFD().sync();}
                zip.closeEntry();
            }}
        }
        void commit()throws IOException{
            if(!pending.isEmpty())throw new IOException("Gói runtime thiếu "+pending.size()+" tệp");
            if(!new File(stage,"verified").createNewFile())throw new IOException("Không tạo dấu xác minh");
            File backup=new File(target.getParentFile(),ID+".old-"+UUID.randomUUID());boolean old=target.exists();
            if(old&&!target.renameTo(backup))throw new IOException("Không thay thế được Piper runtime");
            if(!stage.renameTo(target)){if(old)backup.renameTo(target);throw new IOException("Không cài được Piper runtime");}erase(backup);
        }
        @Override public void close(){erase(stage);}
    }
    private static void copy(InputStream in,OutputStream out,Entry e,Check check)throws Exception{
        MessageDigest h=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[65536];long count=0;int n;
        while((n=in.read(buf))!=-1){check.run();count+=n;if(count>e.size)throw new IOException("Tệp Piper quá lớn");h.update(buf,0,n);if(out!=null)out.write(buf,0,n);}
        if(count!=e.size||!e.sha.equals(hex(h.digest())))throw new IOException("SHA-256 không khớp: "+e.path);
    }
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
    static void erase(File f){File[] list=f.listFiles();if(list!=null)for(File child:list)erase(child);f.delete();}
    static void delete(Context c)throws IOException{File d=directory(c);erase(d);if(d.exists())throw new IOException("Không xóa được toàn bộ Piper runtime");}
}
