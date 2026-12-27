package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import okhttp3.*;

/** Fetch only the pinned ARM64 ZIP records from the upstream GitHub release; Maven is fallback. */
final class MpvRuntimeDownload {
    static final String URL="https://github.com/abdallahmehiz/mpv-android/releases/download/v0.2.1/mpv-android-lib-v0.2.1.aar";
    static final String FALLBACK_URL="https://repo.maven.apache.org/maven2/io/github/abdallahmehiz/mpv-android-lib-android/0.2.1/mpv-android-lib-android-0.2.1.aar";
    static final long START=3068016L,END=22267095L,SIZE=END-START+1,AAR_SIZE=81120729L;
    static final String RANGE_SHA="d2f151f2de016f28c938b6f73c11d0a2f2130a3cd9e89319a80d44a1b4394b28";
    static void download(File target,File cache,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        job.check();
        if(MpvRuntimePack.available(target)){try{MpvRuntimePack.verify(target);return;}catch(Exception invalid){job.check();}}
        if(cache.getUsableSpace()<SIZE+60L*1024*1024)throw new IOException("Cần ít nhất 80 MiB bộ nhớ trống");
        File temp=File.createTempFile("mpv-arm64-",".part",cache);
        try{
            try{downloadRange(URL,temp,job,progress);}
            catch(IOException githubFailure){
                job.check(); // Never start a fallback after cancellation.
                BridgeLog.add("MPV runtime · GitHub lỗi, thử Maven dự phòng");
                if(progress!=null)progress.update(0,SIZE);
                try{downloadRange(FALLBACK_URL,temp,job,progress);}
                catch(IOException fallbackFailure){fallbackFailure.addSuppressed(githubFailure);throw fallbackFailure;}
            }
            job.check();
            try(InputStream in=new FileInputStream(temp)){MpvRuntimePack.install(in,target,true,job::check);}
        }finally{temp.delete();}
    }
    private static void downloadRange(String url,File temp,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        Request req=new Request.Builder().url(url).header("Range","bytes="+START+"-"+END).header("Accept-Encoding","identity").header("User-Agent","BiliDub Runtime").build();
        try(Response r=job.open(PiperCatalog.HTTP,req)){
            if(r.code()!=206||r.body()==null||!validRange(r.header("Content-Range",""),r.body().contentLength()))
                throw new IOException("Nguồn không hỗ trợ đúng vùng tải ARM64 (HTTP "+r.code()+") · có thể nhập ZIP");
            try(InputStream in=r.body().byteStream();OutputStream out=new FileOutputStream(temp)){receive(in,out,job,progress);}
        }
    }
    static boolean validRange(String header,long length){return ("bytes "+START+"-"+END+"/"+AAR_SIZE).equalsIgnoreCase(header.trim())&&(length==SIZE||length==-1);}
    static void receive(InputStream in,OutputStream out,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        byte[] buf=new byte[65536];int n;long count=0,last=0;
        while((n=in.read(buf))!=-1){
            job.check();count+=n;if(count>SIZE)throw new IOException("Vùng tải quá lớn");
            out.write(buf,0,n);digest.update(buf,0,n);
            long now=System.nanoTime();if(progress!=null&&now-last>200000000L){progress.update(count,SIZE);last=now;}
        }
        StringBuilder hex=new StringBuilder();for(byte v:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",v&255));
        if(count!=SIZE||!RANGE_SHA.equals(hex.toString()))throw new IOException("SHA-256 vùng tải không khớp");
        if(progress!=null)progress.update(count,SIZE);
    }
}
