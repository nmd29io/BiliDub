package io.nmd29.wvttsbridge;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import okhttp3.*;
import org.json.*;

/** Test-only observer of the unchanged BiliSource transport. No credentials used. */
public final class BiliBrowserCompareExport {
    static final String[] VIDEOS={"BV1eCnQ64E2W","BV1R9UGzeEHG"};
    static JSONObject headers(Request req)throws Exception{
        JSONObject out=new JSONObject();
        for(String name:req.headers().names()){
            String n=name.toLowerCase(Locale.ROOT);
            if(n.equals("user-agent")||n.equals("referer")||n.equals("origin")||n.equals("accept")||
                n.equals("accept-encoding")||n.equals("range")||n.startsWith("sec-fetch-"))out.put(n,req.header(name));
            else if(n.equals("cookie")||n.equals("authorization"))out.put(n,"present");
        }
        return out;
    }
    static String safeError(Exception e){
        // Only expose known numeric HTTP/API statuses, not exception text or signed URLs.
        String msg=e.getMessage()==null?"":e.getMessage();
        Matcher m=Pattern.compile("(?:HTTP|API) [-0-9]{1,5}").matcher(msg);
        return e.getClass().getSimpleName()+(m.find()?" "+m.group():"");
    }
    public static void main(String[] args)throws Exception{
        JSONArray output=new JSONArray();
        for(String id:VIDEOS){
            JSONObject entry=new JSONObject().put("id",id);
            JSONArray events=new JSONArray(),payloads=new JSONArray();
            entry.put("events",events).put("payloads",payloads);
            try(BiliSource source=new BiliSource()){
                Field field=BiliSource.class.getDeclaredField("client");
                field.setAccessible(true);
                OkHttpClient original=(OkHttpClient)field.get(source);
                OkHttpClient observed=original.newBuilder().addNetworkInterceptor(chain->{
                    Request req=chain.request();
                    Response res=chain.proceed(req);
                    try{events.put(new JSONObject().put("url",req.url().toString()).put("headers",headers(req))
                        .put("status",res.code()).put("protocol",res.protocol().toString()));}catch(Exception ignored){}
                    return res;
                }).addInterceptor(chain->{
                    Response res=chain.proceed(chain.request());
                    String path=chain.request().url().encodedPath();
                    if(path.endsWith("/playurl")){
                        try{
                            JSONObject j=new JSONObject(res.peekBody(4*1024*1024).string());
                            JSONObject item=new JSONObject().put("code",j.optInt("code",-999)).put("origin","api");
                            JSONObject data=j.optJSONObject("data");
                            if(data!=null){item.put("quality",data.optInt("quality",0));if(data.has("dash"))item.put("dash",data.getJSONObject("dash"));}
                            payloads.put(item);
                        }catch(Exception ignored){}
                    }
                    return res;
                }).build();
                field.set(source,observed);
                JSONObject body=source.resolveMedia("https://www.bilibili.com/video/"+id+"/",s->{},32);
                NativeMedia media=new NativeMedia("test",body.getString("route"),body.getJSONObject("metadata"),body.getJSONObject("media"));
                entry.put("selected",new JSONObject().put("video",media.video).put("audio",media.audio).put("qn",media.apiQuality));
            }catch(Exception e){entry.put("error",safeError(e));}
            output.put(entry);
            System.out.println("Native resolve "+id+" events="+events.length()+" payloads="+payloads.length()+" result="+(entry.has("selected")?"OK":entry.optString("error")));
        }
        // Runner-local temporary file; never uploaded or printed.
        Files.writeString(Paths.get(args[0]),output.toString());
    }
}
