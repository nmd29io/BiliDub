package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.catalog.BiliPlaySession;
import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.infrastructure.NetworkCleanup;

import android.media.MediaDataSource;
import java.io.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;

/** HTTP Range transport only for the existing validated Bilibili audio URL. */
final class AsrHttpDataSource extends MediaDataSource {
    private static final OkHttpClient TRANSPORT=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(8,TimeUnit.SECONDS).readTimeout(10,TimeUnit.SECONDS).callTimeout(12,TimeUnit.SECONDS).build();
    private final OkHttpClient client=NetworkCleanup.scopedClient(TRANSPORT);
    private final AsrRangeReader reader=new AsrRangeReader(this::fetch);
    private final HttpUrl url;
    private volatile Call active;
    private volatile boolean closed;
    volatile IOException failure;
    AsrHttpDataSource(String raw)throws Exception{url=HttpUrl.get(NativeMedia.cdn(raw));}
    private AsrRangeReader.Part fetch(long first,long last)throws IOException{
        HttpUrl target=url;
        for(int redirect=0;redirect<4;redirect++){
            try{NativeMedia.cdn(target.toString());}catch(Exception e){throw new AsrRangeReader.BiliRangeException("CDN chuyển hướng không hợp lệ");}
            if(closed)throw new IOException("Đã hủy");
            Request request=new Request.Builder().url(target).header("Range","bytes="+first+"-"+last)
                .header("User-Agent",BiliPlaySession.PLAYBACK_UA).header("Referer",BiliPlaySession.REFERER)
                .header("Accept-Encoding","identity").build();
            Call call=client.newCall(request);active=call;
            if(closed){call.cancel();throw new IOException("Đã hủy");}
            try(Response r=call.execute()){
                if(r.code()>=300&&r.code()<400){
                    String location=r.header("Location");HttpUrl next=location==null?null:target.resolve(location);
                    if(next==null)throw new AsrRangeReader.BiliRangeException("CDN chuyển hướng không hợp lệ");
                    target=next;continue;
                }
                if(r.code()!=206)throw new AsrRangeReader.BiliRangeException("HTTP "+r.code()+" (cần 206)");
                ResponseBody b=r.body();long max=last-first+1;
                if(b==null||b.contentLength()>max||b.source().request(max+1))throw new AsrRangeReader.BiliRangeException("Range body quá lớn/rỗng");
                return new AsrRangeReader.Part(r.code(),r.header("Content-Range"),b.bytes());
            }finally{active=null;}
        }
        throw new AsrRangeReader.BiliRangeException("CDN chuyển hướng quá nhiều");
    }
    @Override public long getSize()throws IOException{try{return reader.size();}catch(IOException e){failure=e;throw e;}}
    @Override public int readAt(long pos,byte[] b,int offset,int size)throws IOException{
        if(closed)throw new IOException("Đã hủy");
        try{return reader.read(pos,b,offset,size);}catch(IOException e){failure=e;throw e;}
    }
    void check()throws IOException{if(failure!=null)throw failure;}
    @Override public synchronized void close(){if(closed)return;closed=true;NetworkCleanup.closeRetainingPool(client,active);}
}
