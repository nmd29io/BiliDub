package io.nmd29.wvttsbridge;

import android.content.Context;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import okhttp3.*;

/** Download only the pinned ARM64 and compact eSpeak byte ranges of the upstream APK. */
final class PiperNativeDownload {
    static final String URL="https://github.com/piper-tts-apps/piper-app-android/releases/download/latest/piper-android-1.1-0295dce.apk";
    static final long APK_SIZE=126796105L,TOTAL=43549827L;
    static final class Range{final long start,end;final String sha;Range(long a,long b,String h){start=a;end=b;sha=h;}long size(){return end-start+1;}}
    static final Range[] RANGES={
        new Range(2537617,39943911,"3f9a25a25143efe05476315150fe2b8d5068b5733892a5d4107d141c34070e80"),
        new Range(110249016,112571108,"4ae4ab9a6d0701a78c2755436a40e38f658d623226ec1240707ee88afdd3ec98"),
        new Range(115879165,118384160,"d00dc8e5c67b177bf1514c51e98ba796da1ee4de84adf0029762501d4cd3ac57"),
        new Range(119767605,119954449,"394387635205989a1ee852b03c275b793fefe4fff7174174220d5fc694ac78dc"),
        new Range(125337457,126467054,"ae2dc6709a095d0d59849d71c6ab1733894c027482309d983e8beb0040ca06e5")
    };
    static boolean validRange(Range a,String header,long length){return ("bytes "+a.start+"-"+a.end+"/"+APK_SIZE).equalsIgnoreCase(header.trim())&&(length==-1||length==a.size());}
    static void download(Context c,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        File target=PiperNativePack.directory(c),cache=c.getCacheDir();Map<String,PiperNativePack.Entry> manifest=PiperNativePack.manifest(c);
        if(PiperNativePack.valid(target,manifest))return;
        if(cache.getUsableSpace()<105L*1024*1024)throw new IOException("Cần khoảng 105 MiB bộ nhớ trống");
        long passed=0;
        try(PiperNativePack.Installer installer=new PiperNativePack.Installer(target,manifest)){
            for(Range range:RANGES){
                job.check();final long base=passed;File temp=File.createTempFile("piper-range-",".part",cache);
                try{
                    Request req=new Request.Builder().url(URL).header("Range","bytes="+range.start+"-"+range.end).header("Accept-Encoding","identity").build();
                    try(Response r=job.open(PiperCatalog.HTTP,req)){
                        if(r.code()!=206||r.body()==null||!validRange(range,r.header("Content-Range",""),r.body().contentLength()))throw new IOException("Nguồn Piper không hỗ trợ đúng Range (HTTP "+r.code()+") · nhập ZIP để thay thế");
                        try(InputStream in=r.body().byteStream();OutputStream out=new FileOutputStream(temp)){receive(range,in,out,job,(n,total)->{if(progress!=null)progress.update(base+n,TOTAL);});}
                    }
                    job.check();try(InputStream in=new FileInputStream(temp)){installer.add(in,job::check);}
                    passed+=range.size();
                }finally{temp.delete();}
            }
            job.check();installer.commit();
        }
    }
    static void receive(Range range,InputStream in,OutputStream out,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");long count=0,last=0;byte[] buf=new byte[65536];int n;
        while((n=in.read(buf))!=-1){job.check();count+=n;if(count>range.size())throw new IOException("Vùng tải quá lớn");out.write(buf,0,n);digest.update(buf,0,n);long now=System.nanoTime();if(progress!=null&&now-last>200000000L){progress.update(count,range.size());last=now;}}
        if(count!=range.size()||!range.sha.equals(PiperNativePack.hex(digest.digest())))throw new IOException("SHA-256 vùng tải Piper không khớp");
        if(progress!=null)progress.update(count,range.size());
    }
}
