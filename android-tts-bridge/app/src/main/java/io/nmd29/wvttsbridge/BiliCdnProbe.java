package io.nmd29.wvttsbridge;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
/** Opt-in single GET range probe after a real MPV 403. Never supplies cookies or logs signed URLs. */
final class BiliCdnProbe implements AutoCloseable {
    private final OkHttpClient client=new OkHttpClient.Builder().connectTimeout(1200,TimeUnit.MILLISECONDS).readTimeout(1200,TimeUnit.MILLISECONDS).callTimeout(1500,TimeUnit.MILLISECONDS).followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
    private final String url,referer;
    private volatile Call call;
    private volatile boolean closed;
    BiliCdnProbe(String url,String referer){this.url=url;this.referer=referer;}
    void start(){new Thread(()->{
        try{
            String valid=NativeMedia.cdn(url);
            Request request=new Request.Builder().url(valid).header("User-Agent",BiliPlaySession.WEB_UA).header("Referer",referer).header("Origin",BiliPlaySession.ORIGIN).header("Range","bytes=0-1048575").build();
            HttpUrl parsed=request.url();String rawDeadline=parsed.queryParameter("deadline");String expiry="không rõ";if(rawDeadline!=null)try{long remaining=Long.parseLong(rawDeadline)-System.currentTimeMillis()/1000;expiry=remaining<=0?"hết hạn":"còn hạn";}catch(NumberFormatException ignored){}
            call=client.newCall(request);if(closed){call.cancel();return;}
            try(Response r=call.execute()){
                if(!closed){int code=r.code();String reason="";if(code==403){try{reason=" · lý do "+reason(r.peekBody(2048).string());}catch(Exception ignored){reason=" · lý do không đọc được";}}BridgeLog.add("CDN chẩn đoán · "+StartupSources.host(url)+" · Android Range 0-1048575 HTTP "+code+" · URL "+expiry+reason+" · "+(code==403?"CDN cũng từ chối request Android":code==200||code==206?"Android đọc được · kiểm tra khác biệt MPV/network":"phản hồi khác MPV"));}
            }
        }catch(Exception ex){if(!closed)BridgeLog.add("CDN chẩn đoán · "+ex.getClass().getSimpleName());}
        finally{close();}
    },"bili-cdn-diagnostic").start();}
    // Only classified reasons; never log raw response bodies, URLs, IPs or credentials.
    static String reason(String body){
        String s=body.toLowerCase(java.util.Locale.ROOT);
        if(s.contains("signature")||s.contains("invalid token")||s.contains("authenticationfailed"))return "chữ ký/token";
        if(s.contains("expired")||s.contains("expiretime"))return "hết hạn";
        if(s.contains("referer")||s.contains("referrer"))return "referer";
        if(s.contains("range"))return "range";
        if(s.contains("accessdenied")||s.contains("access denied")||s.contains("forbidden"))return "access denied";
        return "không rõ";
    }
    @Override public synchronized void close(){if(closed)return;closed=true;NetworkCleanup.close(client,call);}
}
