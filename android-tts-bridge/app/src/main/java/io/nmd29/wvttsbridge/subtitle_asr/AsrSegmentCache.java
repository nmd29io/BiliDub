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
    private static final int MAX_BYTES=32*1024,MAX_FILES=8192,MAX_REFS=128,MAX_MARKER=16*1024;
    private static long generation;
    public static synchronized long epoch(){return generation;}
    private static File legacy(Context c){return new File(c.getCacheDir(),AsrCacheFiles.DIRECTORY);}
    private static File persistent(Context c){return new File(c.getFilesDir(),AsrCacheFiles.DIRECTORY);}
    private static File dir(Context c){return AsrCacheFiles.migrate(legacy(c),persistent(c));}
    public static synchronized void migrate(Context c){dir(c);}
    private static File existing(Context c,String key){return existing(dir(c),legacy(c),key);}
    private static File existing(File directory,File old,String key){
        File current=new File(directory,key);if(current.isFile())return current;
        return new File(old,key);
    }
    private static byte[] readWindow(Context c,String key,int max){
        File current=existing(c,key);return FeedCache.readBlob(current.getParentFile(),key,max);
    }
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
    private static String mediaKey(String route,String account){return CueContext.hash("asr-media-v1",route,account);}
    static String account(Context c,NativeMedia media){return media.isWeb?"web-public":media.isX?XSessionStore.scope(c):BiliAccountStore.feedScope(c);}
    public static synchronized void noteMedia(Context c,NativeMedia media,String account,String scope,double start,double end,long epoch,List<Segment> segments){
        if(media.preview()||epoch!=generation||segments.isEmpty()||!account.equals(account(c,media)))return;
        String k=mediaKey(media.route,account),window=key(scope,start,end);boolean had=hasMedia(c,media.route,account,media.cid);
        if(!existing(c,window).isFile())return;
        try{
            JSONArray refs=new JSONArray();refs.put(window);
            byte[] old=readWindow(c,k,MAX_MARKER);
            if(old!=null){JSONObject prev=new JSONObject(new String(old,StandardCharsets.UTF_8));
                if(media.cid.equals(prev.optString("cid"))){JSONArray saved=prev.optJSONArray("windows");if(saved!=null)for(int i=0;i<saved.length()&&refs.length()<MAX_REFS;i++){String ref=saved.optString(i);if(!window.equals(ref)&&ref.matches("[a-f0-9]{64}"))refs.put(ref);}}
            }
            byte[] bytes=new JSONObject().put("cid",media.cid).put("windows",refs).toString().getBytes(StandardCharsets.UTF_8);
            FeedCache.writeBlob(dir(c),k,bytes,QUOTA,MAX_FILES);
            if(!had)io.nmd29.wvttsbridge.shell.AppEvents.publish(io.nmd29.wvttsbridge.shell.AppEvents.Change.SUBTITLE_CACHE);
        }catch(Exception ignored){}
    }
    public static synchronized boolean hasMedia(Context c,String route,String account,String cid){
        try{
            File directory=dir(c),old=legacy(c);
            File marker=existing(directory,old,mediaKey(route,account));
            if(marker.length()<=0||marker.length()>MAX_MARKER)return false;
            JSONObject j=new JSONObject(new String(java.nio.file.Files.readAllBytes(marker.toPath()),StandardCharsets.UTF_8));
            if(!cid.isEmpty()&&!cid.equals(j.optString("cid")))return false;
            JSONArray refs=j.getJSONArray("windows");long now=System.currentTimeMillis();
            for(int i=0;i<Math.min(refs.length(),MAX_REFS);i++){
                String ref=refs.optString(i);if(!ref.matches("[a-f0-9]{64}"))continue;
                File f=existing(directory,old,ref);if(f.length()<=0||f.length()>MAX_BYTES)continue;
                JSONObject row=new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));
                long at=row.optLong("at");JSONArray segments=row.optJSONArray("segments");
                if(at>0&&at<=now&&now-at<=TTL&&(segments!=null?segments.length()>0:!row.optString("text").isEmpty()))return true;
            }
        }catch(Exception ignored){}return false;
    }
    private static String key(String scope,double start,double end){return CueContext.hash("asr-window-v1",scope,Long.toString(Math.round(start*1000)),Long.toString(Math.round(end*1000)));}
    public static final class Segment {
        public final double a,b;public final String text,language;
        public Segment(double a,double b,String text){this(a,b,text,"auto");}
        public Segment(double a,double b,String text,String language){this.a=a;this.b=b;this.text=text;this.language=AsrConfig.detected(language);}
    }
    // The thumbnail marker only references recent non-empty windows. Rebuild the
    // complete transcript from exact scoped filenames, including pre-upgrade files.
    static java.util.Set<String> filenames(Context c){
        java.util.Set<String> names=new java.util.HashSet<>();
        for(File folder:new File[]{dir(c),legacy(c)}){
            String[] list=folder.list();
            if(list!=null)java.util.Collections.addAll(names,list);
        }
        return names;
    }
    static boolean contains(java.util.Set<String> names,String scope,double start,double end){
        return names.contains(key(scope,start,end));
    }
    public static synchronized List<Segment> read(Context c,String scope,double start,double end,long epoch){
        if(epoch!=generation)return null;
        byte[] data=readWindow(c,key(scope,start,end),MAX_BYTES);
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
    public static synchronized long bytes(Context c){dir(c);return StorageInventory.bytes(persistent(c))+StorageInventory.bytes(legacy(c));}
    public static synchronized void clear(Context c){generation++;AsrCacheFiles.clear(persistent(c));AsrCacheFiles.clear(legacy(c));io.nmd29.wvttsbridge.shell.AppEvents.publish(io.nmd29.wvttsbridge.shell.AppEvents.Change.SUBTITLE_CACHE);}
}
