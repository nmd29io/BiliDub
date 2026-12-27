package io.nmd29.wvttsbridge.runtime;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Version-pinned trusted native package. No executable bytes are used before validation. */
public final class MpvRuntimePack {
    public static final String ID="mpv-0.2.1-arm64-r1";
    static final String NAME="BiliDub-MPV-0.2.1-arm64-runtime.zip";
    public static final class Entry {
        public final String name,sha;public final long size;
        public Entry(String n,long s,String h){name=n;size=s;sha=h;}
    }
    // Dependency order: dependencies before dependants. Pinned from signed 0.8.9 Lite.
    static final Entry[] ENTRIES={
        new Entry("libc++_shared.so",1867712,"847810e36da84d5f3c4e5feb6bb7e5c83218cb6f38869093317c9211f5a66053"),
        new Entry("libavutil.so",751624,"a51d06bd5a949c43c1111d85352f45777188dbc17fd013f0ba77e900e0d39c99"),
        new Entry("libswresample.so",101344,"9d316361eeab3af3afacd0c00aee45b5d28231461b049b07b610de3fd259a00d"),
        new Entry("libswscale.so",1331664,"a00e3f200fcc453d45772d955ee1f33708c59dff65bd1841bef1ced3ee440e0d"),
        new Entry("libavcodec.so",12522008,"4015d0a7b77da400c63ec511d08ac32747bb5cb151def4520d6eb3a1d135a98e"),
        new Entry("libavformat.so",3405792,"608ad8edd76da25269be31bd0114d3237ae6114ff086478c92e596f8ff747729"),
        new Entry("libavdevice.so",9264,"ed81ad27e27909c8d1bc540c8cdda234f16fbd95c2e48840ab70f7c1e8face63"),
        new Entry("libavfilter.so",4345968,"3478443995e9bdbcb37a6861751be2e57a4895b26d8e7505168475f4fa00afc2"),
        new Entry("libmpv.so",15552952,"dd72e1d2de8cca79268121958cfa8c2f0118b7420684c50edbe0f7cec3167455"),
        new Entry("libplayer.so",34560,"960a6d5e9cb6b52ddc95dcc39a15df1695306650f0b49362cfe41564af354814"),
    };
    // Official AAR contains the unstripped build of this same dependency.
    private static final long UPSTREAM_CPP_SIZE=9485032L;
    private static final String UPSTREAM_CPP_SHA="7466ed097631a564ed6bff0b47768caa76bf03270d2047b5a65c03f497b824df";
    private static boolean sizeMatches(Entry e,long n){return n==e.size||"libc++_shared.so".equals(e.name)&&n==UPSTREAM_CPP_SIZE;}
    public static long bytes(File dir){long n=0;for(Entry e:ENTRIES)n+=new File(dir,e.name).length();return n;}
    public static boolean available(File dir){
        if(!new File(dir,"verified").isFile())return false;
        for(Entry e:ENTRIES){File f=new File(dir,e.name);if(!f.isFile()||!sizeMatches(e,f.length()))return false;}
        return true;
    }
    public static void verify(File dir)throws Exception{
        for(Entry e:ENTRIES){
            File f=new File(dir,e.name);
            try(InputStream in=new FileInputStream(f)){copy(in,null,e);}
        }
    }
    public static void install(InputStream source,File target)throws Exception{install(source,target,false,()->{});}
    public interface Check {void run()throws IOException;}
    public static synchronized void install(InputStream source,File target,boolean upstream,Check check)throws Exception{
        if(available(target)){try{verify(target);return;}catch(Exception invalid){/* repair the corrupt pack */}}
        File parent=target.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Không tạo được thư mục MPV");
        File stage=new File(parent,ID+".stage-"+UUID.randomUUID()),backup=new File(parent,ID+".old-"+UUID.randomUUID());
        if(!stage.mkdir())throw new IOException("Không tạo được thư mục tạm");
        try{
            Map<String,Entry> wanted=new HashMap<>();for(Entry e:ENTRIES)wanted.put(e.name,e);
            try(ZipInputStream zip=new ZipInputStream(source)){
                ZipEntry item;while((item=zip.getNextEntry())!=null){
                    check.run();
                    String name=item.getName();
                    if(upstream){String prefix="jni/arm64-v8a/";if(!name.startsWith(prefix))throw new IOException("Không đúng vùng ARM64");name=name.substring(prefix.length());}
                    Entry entry=wanted.remove(name);
                    if(entry==null||item.isDirectory())throw new IOException("Gói MPV chứa tệp không hợp lệ");
                    File dst=new File(stage,entry.name);
                    try(FileOutputStream out=new FileOutputStream(dst)){copy(zip,out,entry,check);out.getFD().sync();}
                    if(!dst.setReadOnly())throw new IOException("Không khóa được thư viện MPV");
                    zip.closeEntry();
                }
            }
            check.run();
            if(!wanted.isEmpty())throw new IOException("Gói MPV thiếu thư viện");
            if(!new File(stage,"verified").createNewFile())throw new IOException("Không tạo được dấu xác minh");
            boolean old=target.exists();if(old&&!target.renameTo(backup))throw new IOException("Không thay thế được runtime");
            if(!stage.renameTo(target)){if(old)backup.renameTo(target);throw new IOException("Không cài được runtime");}
            remove(backup);
        }finally{remove(stage);}
    }
    private static void copy(InputStream in,OutputStream out,Entry e)throws Exception{copy(in,out,e,()->{});}
    private static void copy(InputStream in,OutputStream out,Entry e,Check check)throws Exception{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");long total=0;byte[] buf=new byte[65536];int n;
        while((n=in.read(buf))!=-1){check.run();total+=n;if(total>("libc++_shared.so".equals(e.name)?UPSTREAM_CPP_SIZE:e.size))throw new IOException("Tệp MPV quá lớn: "+e.name);sha.update(buf,0,n);if(out!=null)out.write(buf,0,n);}
        StringBuilder hex=new StringBuilder();for(byte v:sha.digest())hex.append(String.format(Locale.ROOT,"%02x",v&255));
        if(!(total==e.size&&e.sha.equals(hex.toString()))&&!("libc++_shared.so".equals(e.name)&&total==UPSTREAM_CPP_SIZE&&UPSTREAM_CPP_SHA.equals(hex.toString())))throw new IOException("SHA-256 không khớp: "+e.name);
    }
    public static synchronized void delete(File target)throws IOException{
        if(!target.exists())return;
        File trash=new File(target.getParentFile(),ID+".deleted-"+UUID.randomUUID());
        if(!target.renameTo(trash))throw new IOException("Không xóa được runtime");
        remove(trash);
        if(trash.exists())throw new IOException("Không dọn hết runtime cũ");
    }
    private static void remove(File f){File[] list=f.listFiles();if(list!=null)for(File child:list)remove(child);f.delete();}
}
