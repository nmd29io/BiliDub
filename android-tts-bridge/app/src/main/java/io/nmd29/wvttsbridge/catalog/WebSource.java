package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.narration.CueContext;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import org.json.*;

/** No cookie jar, credentials or JavaScript. Bound requests to public HTTPS hosts, incl. redirect/DNS checks. */
public final class WebSource implements AutoCloseable {
    static final int MAX_SOURCES=24;
    public static final OkHttpClient HTTP=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .dns(host->{List<InetAddress> ips=Dns.SYSTEM.lookup(host);for(InetAddress ip:ips)if(!publicAddress(ip))throw new UnknownHostException("Private address");return ips;})
        .connectTimeout(6,TimeUnit.SECONDS).readTimeout(8,TimeUnit.SECONDS).callTimeout(12,TimeUnit.SECONDS).build();
    static boolean publicAddress(InetAddress ip){
        if(ip.isAnyLocalAddress()||ip.isLoopbackAddress()||ip.isLinkLocalAddress()||ip.isSiteLocalAddress()||ip.isMulticastAddress())return false;
        byte[] b=ip.getAddress();int a=b[0]&255,c=b[1]&255;
        if(b.length==4)return a!=0&&a!=10&&a!=127&&a<224&&!(a==100&&c>=64&&c<=127)&&!(a==169&&c==254)&&!(a==172&&c>=16&&c<=31)&&!(a==192&&(c==0||c==168))&&!(a==198&&(c==18||c==19));
        // Public global-unicast addresses only; avoid local/IPv4-mapped/special-purpose prefixes.
        return (a&224)==32&&!(a==32&&c==1&&(b[2]&255)==13&&(b[3]&255)==184);
    }
    public static final class Config{
        public final String id,name,url;final WebVideoMetadata.Selectors selectors;
        public Config(String id,String name,String url,WebVideoMetadata.Selectors selectors){
            this.id=id;this.name=WebVideoMetadata.text(name,80);this.url=WebVideoMetadata.publicLink(url,url);this.selectors=selectors;
            if(!id.matches("[a-f0-9-]{36}")||this.name.isEmpty()||this.url.isEmpty())throw new IllegalArgumentException("Tên hoặc HTTPS không hợp lệ");
            selectors.validate();
        }
        public String key(){return CueContext.hash("web-source-v1",id,url,selectors.item,selectors.title,selectors.link,selectors.image);}
        public JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("name",name).put("url",url).put("item",selectors.item).put("title",selectors.title).put("link",selectors.link).put("image",selectors.image);}
        public static Config read(JSONObject j)throws JSONException{return new Config(j.getString("id"),j.getString("name"),j.getString("url"),new WebVideoMetadata.Selectors(j.optString("item"),j.optString("title"),j.optString("link"),j.optString("image")));}
    }
    public static final class Body{public final String url,content,referrerPolicy;public Body(String url,String content){this(url,content,"");}Body(String url,String content,String referrerPolicy){this.url=url;this.content=content;this.referrerPolicy=referrerPolicy;}}
    private volatile Call call;
    private volatile boolean closed;
    public static String next(String base,String location){return WebVideoMetadata.publicLink(base,location);}
    public Body fetch(String raw)throws IOException{return fetch(raw,"");}
    Body fetchFrame(String raw,String root)throws IOException{
        String origin=WebPlaybackContext.origin(root);if(origin.isEmpty())throw new IOException("Phạm vi iframe không hợp lệ");
        return fetch(raw,origin);
    }
    private Body fetch(String raw,String scope)throws IOException{
        String url=WebVideoMetadata.publicLink(raw,raw);
        for(int redirects=0;redirects<=3;redirects++){
            if(closed||url.isEmpty())throw new IOException("URL không hỗ trợ");
            if(!scope.isEmpty()&&!scope.equals(WebPlaybackContext.origin(url)))throw new IOException("Iframe chuyển hướng ngoài nguồn");
            Call next=HTTP.newCall(new Request.Builder().url(url).header("User-Agent","BiliDub/0.12.61 (public metadata)").header("Accept","text/html,application/rss+xml,application/atom+xml,application/xml,text/xml;q=0.9,*/*;q=0.1").build());
            call=next;if(closed){next.cancel();throw new IOException("Đã dừng");}
            try(Response r=next.execute()){
                if(r.isRedirect()){url=next(url,r.header("Location",""));continue;}
                if(!r.isSuccessful()||r.body()==null)throw new IOException("HTTP "+r.code());
                ResponseBody b=r.body();MediaType type=b.contentType();
                if(type!=null&&(type.type().equals("video")||type.type().equals("audio")||type.type().equals("image")))throw new IOException("Không phải trang metadata");
                if(b.source().request(WebVideoMetadata.MAX_BODY+1L))throw new IOException("Trang quá lớn");
                return new Body(url,b.string(),String.join(",",r.headers("Referrer-Policy")));
            }finally{call=null;}
        }
        throw new IOException("Quá nhiều chuyển hướng");
    }
    public List<WebVideoMetadata.Item> browse(Config c)throws IOException{
        Body initial=fetch(c.url);WebVideoMetadata.Result parsed=WebVideoMetadata.parse(initial.content,initial.url,c.selectors);
        if(parsed.feed||c.selectors.custom())return parsed.rows;
        int tried=0;for(String feed:parsed.feeds){if(closed||tried++>=2)break;try{Body b=fetch(feed);WebVideoMetadata.Result rss=WebVideoMetadata.parse(b.content,b.url,c.selectors);if(rss.feed&&!rss.rows.isEmpty())return rss.rows;}catch(IOException ignored){}}
        return parsed.rows;
    }
    public WebVideoMetadata.Item detail(String raw)throws IOException{Body body=fetch(raw);return WebVideoMetadata.detail(body.content,body.url);}
    public void close(){closed=true;Call c=call;if(c!=null)c.cancel();}
}


