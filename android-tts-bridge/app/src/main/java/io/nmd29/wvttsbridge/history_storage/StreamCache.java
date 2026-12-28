package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.playback.StreamQuality;
import io.nmd29.wvttsbridge.playback.VideoId;
import java.util.*;
import org.json.JSONObject;
import okhttp3.HttpUrl;
/** Short-lived, private stream descriptors, never downloads media or probes a CDN. */
public final class StreamCache {
    public static final long TTL=5*60*1000L;
    private static final LinkedHashMap<String,Entry> rows=new LinkedHashMap<>(16,.75f,true);
    private static long epoch;
    private static final class Entry {final String json;final long expires;final VideoId id;Entry(String j,long e,VideoId id){json=j;expires=e;this.id=id;}}
    public static synchronized long epoch(){return epoch;}
    public static synchronized void clear(){rows.clear();epoch++;}
    public static String key(String scope,VideoId id){return scope+":"+id.route();}
    public static long expiry(String url,long now){
        long end=now+TTL;HttpUrl u=HttpUrl.parse(url);if(u!=null)for(String name:new String[]{"deadline","expires","expire","wsTime"}){
            String x=u.queryParameter(name);if(x==null)continue;
            try{long n=Long.parseLong(x,"wsTime".equals(name)?16:10);if(n<100000000000L)n*=1000;end=Math.min(end,n-30000);}catch(Exception ignored){}
        }return end;
    }
    public static synchronized JSONObject get(String scope,String raw,long now){
        VideoId id=VideoId.parse(raw);if(id==null)return null;String key=key(scope,id);Entry e=rows.get(key);
        if(e==null)return null;if(e.expires<=now){rows.remove(key);return null;}try{return new JSONObject(e.json);}catch(Exception err){rows.remove(key);return null;}
    }
    public static synchronized void put(String scope,String raw,JSONObject body,long now,long generation){
        if(generation!=epoch)return;
        try{
            NativeMedia media=new NativeMedia("",body.getString("route"),body.getJSONObject("metadata"),body.getJSONObject("media"));
            if(media.videoId==null)return;
            VideoId request=VideoId.parse(raw);
            if(request!=null&&!media.videoId.matches(request,media.aid))return;
            long end=now+TTL;for(StreamQuality q:media.qualities){end=Math.min(end,expiry(q.video,now));if(!q.audio.isEmpty())end=Math.min(end,expiry(q.audio,now));}
            for(NativeMedia.Segment part:media.segments)end=Math.min(end,expiry(part.url,now));
            String json=body.toString();if(end<=now||json.length()>256*1024)return;
            Entry e=new Entry(json,end,media.videoId);rows.put(key(scope,media.videoId),e);
            if(media.videoId.matches(request,media.aid))rows.put(key(scope,request),e);
            while(rows.size()>16)rows.remove(rows.keySet().iterator().next());
        }catch(Exception ignored){}
    }
    public static synchronized void invalidate(String scope,VideoId id){
        if(id==null)return;rows.entrySet().removeIf(e->(e.getKey().startsWith(scope+":qn=")||e.getKey().startsWith(scope+":/"))&&e.getValue().id.equals(id));epoch++;
    }
}
