package io.nmd29.wvttsbridge;
import java.util.*;
import org.json.JSONObject;
import okhttp3.HttpUrl;
/** Short-lived, private stream descriptors, never downloads media or probes a CDN. */
final class StreamCache {
    static final long TTL=5*60*1000L;
    private static final LinkedHashMap<String,Entry> rows=new LinkedHashMap<>(16,.75f,true);
    private static long epoch;
    private static final class Entry {final String json;final long expires;final VideoId id;Entry(String j,long e,VideoId id){json=j;expires=e;this.id=id;}}
    static synchronized long epoch(){return epoch;}
    static synchronized void clear(){rows.clear();epoch++;}
    static String key(String scope,VideoId id){return scope+":"+id.route();}
    static long expiry(String url,long now){
        long end=now+TTL;HttpUrl u=HttpUrl.parse(url);if(u!=null)for(String name:new String[]{"deadline","expires","expire","wsTime"}){
            String x=u.queryParameter(name);if(x==null)continue;
            try{long n=Long.parseLong(x,"wsTime".equals(name)?16:10);if(n<100000000000L)n*=1000;end=Math.min(end,n-30000);}catch(Exception ignored){}
        }return end;
    }
    static synchronized JSONObject get(String scope,String raw,long now){
        VideoId id=VideoId.parse(raw);if(id==null)return null;String key=key(scope,id);Entry e=rows.get(key);
        if(e==null)return null;if(e.expires<=now){rows.remove(key);return null;}try{return new JSONObject(e.json);}catch(Exception err){rows.remove(key);return null;}
    }
    static synchronized void put(String scope,String raw,JSONObject body,long now,long generation){
        if(generation!=epoch)return;
        try{
            NativeMedia media=new NativeMedia("",body.getString("route"),body.getJSONObject("metadata"),body.getJSONObject("media"));
            if(media.videoId==null)return;
            long end=now+TTL;for(StreamQuality q:media.qualities){for(String v:q.videoUrls)end=Math.min(end,expiry(v,now));for(String a:q.audioUrls)end=Math.min(end,expiry(a,now));}
            String json=body.toString();if(end<=now||json.length()>256*1024)return;
            Entry e=new Entry(json,end,media.videoId);rows.put(key(scope,media.videoId),e);
            VideoId request=VideoId.parse(raw);if(media.videoId.matches(request,media.aid))rows.put(key(scope,request),e);
            while(rows.size()>16)rows.remove(rows.keySet().iterator().next());
        }catch(Exception ignored){}
    }
    static synchronized void invalidate(String scope,VideoId id){
        if(id==null)return;rows.entrySet().removeIf(e->e.getKey().startsWith(scope+":")&&e.getValue().id.equals(id));epoch++;
    }
}
