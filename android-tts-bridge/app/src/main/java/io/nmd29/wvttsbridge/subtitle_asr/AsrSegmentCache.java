package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.history_storage.StorageInventory;
import io.nmd29.wvttsbridge.catalog.XSessionStore;

import android.content.Context;
import java.io.File;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import org.json.JSONArray;
import java.util.List;
import java.util.ArrayList;

/** Bounded, account/model/track-scoped recognition results. PCM and stream URLs are not stored. */
public final class AsrSegmentCache {
    private static final long QUOTA=16L*1024*1024,TTL=7L*24*60*60*1000;
    private static final int MAX_BYTES=32*1024,MAX_FILES=8192;
    private static long generation;
    public static synchronized long epoch(){return generation;}
    private static File dir(Context c){return new File(c.getCacheDir(),"asr-segments-v1");}
    public static String scope(Context c,NativeMedia media,AsrConfig cfg,boolean vad)throws Exception{
        String profile;
        if("offline".equals(cfg.mode)){
            profile=cfg.model;
            for(AsrModels.Pack pack:AsrModels.list(c))if(pack.id.equals(cfg.model)){profile+=":"+pack.revision;break;}
        }else profile=AsrConfig.endpoint(cfg.url)+":"+cfg.apiModel;
        String base=CueContext.hash("asr-segment-v1",media.route,media.cid,Double.toString(media.duration),
            media.isWeb?"web-public":media.isX?XSessionStore.scope(c):BiliAccountStore.feedScope(c),cfg.mode,profile,cfg.language);
        return vad?CueContext.hash(base,AsrVad.PROFILE):base;
    }
    public static String scope(Context c,NativeMedia m,AsrConfig cfg,boolean vad,boolean filter)throws Exception{
        String base=scope(c,m,cfg,vad);
        return filter?CueContext.hash(base,AsrClassifier.PROFILE):base;
    }
    private static String key(String scope,double start,double end){return CueContext.hash("asr-window-v1",scope,Long.toString(Math.round(start*1000)),Long.toString(Math.round(end*1000)));}
    public static final class Segment {
        public final double a,b;public final String text,language;
        public Segment(double a,double b,String text){this(a,b,text,"auto");}
        public Segment(double a,double b,String text,String language){this.a=a;this.b=b;this.text=text;this.language=AsrConfig.detected(language);}
    }
    public static synchronized List<Segment> read(Context c,String scope,double start,double end,long epoch){
        if(epoch!=generation)return null;
        byte[] data=FeedCache.readBlob(dir(c),key(scope,start,end),MAX_BYTES);
        if(data==null)return null;
        try{
            JSONObject j=new JSONObject(new String(data,StandardCharsets.UTF_8));long at=j.getLong("at"),now=System.currentTimeMillis();
            if(at<=0||at>now+60000||now-at>TTL)return null;
            JSONArray rows=j.optJSONArray("segments");if(rows==null)rows=new JSONArray().put(j);
            if(rows.length()>64)return null;
            List<Segment> result=new ArrayList<>();double last=start;
            for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);double a=row.getDouble("a"),b=row.getDouble("b");String t=row.getString("text");
            if(at<=0||at>now+60000||now-at>TTL||!Double.isFinite(a)||!Double.isFinite(b)||a<last-.001||b>end+.001||a<0||b<=a||t.length()>3995)return null;
            if(!t.isEmpty())result.add(new Segment(Math.max(start,a),Math.min(end,b),t,row.optString("language","auto")));
            last=b;}
            return result;
        }catch(Exception ignored){return null;}
    }
    public static synchronized void save(Context c,String scope,double start,double end,List<Segment> segments,long epoch){
        if(epoch!=generation||segments.size()>64)return;
        try{
            JSONArray rows=new JSONArray();
            for(Segment segment:segments){if(segment.text.length()>3995)return;rows.put(new JSONObject().put("a",segment.a).put("b",segment.b).put("text",segment.text).put("language",segment.language));}
            byte[] data=new JSONObject().put("at",System.currentTimeMillis()).put("segments",rows).toString().getBytes(StandardCharsets.UTF_8);
            if(data.length<=MAX_BYTES)FeedCache.writeBlob(dir(c),key(scope,start,end),data,QUOTA,MAX_FILES);
        }catch(Exception ignored){}
    }
    public static synchronized long bytes(Context c){return StorageInventory.bytes(dir(c));}
    public static synchronized void clear(Context c){generation++;File[] files=dir(c).listFiles();if(files!=null)for(File f:files)if(f.isFile())f.delete();}
}
