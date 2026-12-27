package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.infrastructure.NetworkCleanup;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import org.json.*;

/** User-confirmed QR sign-in. No password, refresh ticket persistence or telemetry. */
public final class BiliLogin implements AutoCloseable {
    public static final String UA="Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    static final HttpUrl NAV=HttpUrl.parse("https://api.bilibili.com/x/web-interface/nav");
    private static final String BASE="https://passport.bilibili.com/x/passport-login/web/qrcode/";
    private final OkHttpClient client=new OkHttpClient.Builder().connectTimeout(10,TimeUnit.SECONDS).readTimeout(12,TimeUnit.SECONDS).callTimeout(16,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
    private volatile boolean closed;
    private volatile Call activeCall;
    public static final class Qr {public final String url,key;public Qr(String u,String k){url=u;key=k;}}
    public static final class Poll {public final int code;public final String cookie;public Poll(int c,String s){code=c;cookie=s;}}
    public static final class Account {public final boolean valid,vip;public final String name;public Account(boolean v,String n,boolean p){valid=v;name=n;vip=p;}}
    private Response get(HttpUrl url,String cookie)throws Exception{
        if(closed)throw new IOException("Đã hủy");
        if(!BiliCookie.api(url)&&!BiliCookie.passport(url))throw new IOException("Địa chỉ xác thực không hợp lệ");
        Request.Builder req=new Request.Builder().url(url).header("User-Agent",UA).header("Referer","https://www.bilibili.com/").header("Accept","application/json, text/html, */*");
        if(BiliCookie.api(url)&&!cookie.isEmpty())req.header("Cookie",BiliCookie.normalize(cookie));
        return execute(req.build());
    }
    public static JSONObject body(Response r)throws Exception{
        if(!r.isSuccessful())throw new IOException("HTTP "+r.code());
        ResponseBody b=r.body();if(b==null||b.contentLength()>1024*1024||b.source().request(1024*1024+1L))throw new IOException("Phản hồi không hợp lệ");
        return new JSONObject(b.string());
    }
    public static JSONObject data(JSONObject root)throws IOException{
        if(root.optInt("code",-1)!=0||root.optJSONObject("data")==null)throw new IOException("Bilibili API "+root.optInt("code",-1));
        return root.optJSONObject("data");
    }
    public Qr generate()throws Exception{
        try(Response r=get(HttpUrl.parse(BASE+"generate"),"")){
            JSONObject d=data(body(r));String url=d.getString("url"),key=d.getString("qrcode_key");
            if(!BiliCookie.loginUrl(HttpUrl.parse(url))||url.length()>271||!key.matches("[A-Za-z0-9_-]{8,256}"))throw new IOException("QR không hợp lệ");
            return new Qr(url,key);
        }
    }
    public Poll poll(Qr q)throws Exception{
        HttpUrl u=HttpUrl.parse(BASE+"poll").newBuilder().addQueryParameter("qrcode_key",q.key).build();
        Map<String,String> cookies=new HashMap<>();
        JSONObject d;
        try(Response r=get(u,"")){
            d=data(body(r));int code=d.optInt("code",-1);
            if(code!=0)return new Poll(code,"");
            BiliCookie.collect(cookies,u,r.headers("Set-Cookie"));
        }
        HttpUrl ticket=HttpUrl.parse(d.optString("url",""));
        if(ticket!=null){
            BiliCookie.query(cookies,ticket);
            if(!cookies.containsKey("SESSDATA")&&BiliCookie.crossDomain(ticket)){
                // Current ticket exchange: only exact official passport endpoints, never follow arbitrary redirect.
                for(int i=0;i<4&&BiliCookie.crossDomain(ticket);i++){
                    try(Response r=get(ticket,"")){
                        BiliCookie.collect(cookies,ticket,r.headers("Set-Cookie"));
                        if(cookies.containsKey("SESSDATA"))break;
                        String next=r.header("Location");ticket=next==null?null:ticket.resolve(next);
                    }
                }
            }
        }
        return new Poll(0,BiliCookie.header(cookies));
    }
    public Account verify(String cookie)throws Exception{
        try(Response r=get(NAV,cookie)){return account(body(r));}
    }
    public static Account account(JSONObject root)throws Exception{
        int code=root.optInt("code",-1);
        if(code==-101)return new Account(false,"",false);
        JSONObject d=data(root);if(!d.optBoolean("isLogin"))return new Account(false,"",false);
        String name=d.optString("uname","Tài khoản Bilibili").replaceAll("[\\p{Cntrl}]","").trim();
        if(name.length()>60)name=name.substring(0,60);
        return new Account(true,name,d.optInt("vipStatus",0)==1||d.optInt("vip_status",0)==1);
    }
    private Response execute(Request req)throws IOException{
        Call call=client.newCall(req);activeCall=call;
        if(closed){call.cancel();throw new IOException("Đã hủy");}
        return call.execute();
    }
    @Override public synchronized void close(){if(closed)return;closed=true;NetworkCleanup.close(client,activeCall);}
}
