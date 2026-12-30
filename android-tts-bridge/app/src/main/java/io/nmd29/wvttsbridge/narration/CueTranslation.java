package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;

import android.content.Context;
import android.os.SystemClock;
import org.json.JSONArray;
import java.util.*;

/** Owns translator lifetime and immutable cue-cache context. No playback/session ownership. */
public final class CueTranslation implements AutoCloseable {
    private final Context app;
    private final DiskCache disk;
    private volatile Softsub active;private volatile boolean requesting;private volatile int[] requestRange=new int[0];
    int[] requestRange(){return requestRange;}
    boolean requesting(){return requesting;}
    public CueTranslation(Context context,DiskCache disk){app=context.getApplicationContext();this.disk=disk;}
    // Configuration calls are serialized by the caller's playback lock.
    public boolean configure(Settings config,boolean force){
        Softsub old=active;
        if(!force&&old!=null&&config.same(old.settings))return false;
        active=translator(config);if(old!=null)old.stop();return true;
    }
    public final class Snapshot {
        private final Softsub source;
        public final Settings settings;
        public Snapshot(Softsub source){this.source=source;settings=source.settings;}
        public String translate(String language,JSONArray items,CueContext ctx)throws Exception{return translateCue(source,language,items,ctx);}
    }
    public Snapshot snapshot(){return new Snapshot(active);}
    int batchSize(){Softsub s=active;return s==null?8:s.settings.batch;}
    public Map<Integer,String> restore(String track,String source,String group,String[] keys){
        Softsub s=active;return s==null||!s.settings.translates(source)?Collections.emptyMap():disk.restoreCues(DiskCache.cueScope(s.settings,group),keys,group.equals(track)?"":DiskCache.scope(s.settings,track));
    }
    public void cancel(){Softsub s=active;if(s!=null)s.cancelPending();}
    public void close(){Softsub s=active;if(s!=null)s.stop();}
    private Softsub translator(Settings config){
        String key="";if(config.isApi())try{key=ApiSecret.read(app,config);}catch(Exception e){BridgeLog.add("API key không đọc được · nhập lại trong Bộ dịch");}
        return new Softsub(config,key,(id,text,current)->io.nmd29.wvttsbridge.runtime.TranslationModels.translate(app,id,text,current));
    }
    private String translateCue(Softsub translator,String language,JSONArray items,CueContext ctx)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        Settings config=translator.settings;SessionTrace trace=ctx==null?SessionTrace.OFF:ctx.trace;
        long start=SystemClock.elapsedRealtime();
        String text;
        String label=config.translates(language)?config.translationLabel():"Không dịch";
        try{
            String original=items.getString(0);
            if(MusicCue.onlyNotes(original)||!config.translates(language))text=original;
            else if(ctx==null){requesting=true;try{text=translator.first(language,items);}finally{requesting=false;}}
            else {
                String legacy=DiskCache.scope(config,ctx.track);
                String scope=DiskCache.cueScope(config,ctx.group);
                boolean stable=ctx.keys.length>0&&!ctx.group.isEmpty();
                String hit=ctx.force?null:ctx.existing!=null?ctx.existing:stable?(ctx.group.equals(ctx.track)?disk.cue(scope,ctx.keys[0]):disk.cueOrLegacy(scope,ctx.keys[0],legacy,ctx.index)):disk.translation(legacy,ctx.index);
                if(hit!=null){if(stable)disk.noteMedia(scope,ctx.mediaRoute,ctx.mediaCid,ctx.asr);trace.inc(SessionTrace.Count.TRANSLATE_HIT);BridgeLog.add("Cache dịch · cue "+(ctx.index+1));return hit;}
                JSONArray batch=new JSONArray();int remaining=4000;
                for(int i=0;i<Math.min(ctx.force?1:config.batch,items.length());i++){
                    if(i>0&&(stable?(ctx.group.equals(ctx.track)?disk.cue(scope,ctx.keys[i]):disk.cueOrLegacy(scope,ctx.keys[i],legacy,ctx.index+i)):disk.translation(legacy,ctx.index+i))!=null)break;
                    String row=items.getString(i).trim();remaining-=row.length()+6;
                    if(remaining<0&&batch.length()>0)break;
                    batch.put(row);
                }
                StringBuilder following=new StringBuilder();
                for(int i=batch.length();i<Math.min(items.length(),batch.length()+4);i++)following.append(CueContext.bounded(items.getString(i),300)).append('\n');
                following.append(ctx.following);
                CueContext bounded=ctx.withFollowing(CueContext.bounded(following.toString(),1200));
                trace.inc(SessionTrace.Count.TRANSLATE_REQUEST);JSONArray output;requestRange=new int[]{ctx.index,ctx.index+batch.length()};requesting=true;try{output=translator.batchLanguage(language,batch,bounded,ctx.force);}finally{requesting=false;requestRange=new int[0];}
                // A completed translation belongs to this immutable context even if playback was closed.
                trace.inc(SessionTrace.Count.TRANSLATE_WRITE);if(stable){disk.cues(scope,ctx.keys,output);disk.noteMedia(scope,ctx.mediaRoute,ctx.mediaCid,ctx.asr);}else disk.translations(legacy,ctx.index,output);
                text=output.getString(0);
            }
        }
        catch(Exception e){BridgeLog.add(label+" · lỗi · "+(SystemClock.elapsedRealtime()-start)+" ms");throw new Playback.RenderFailure("Lỗi dịch · "+label+" · "+e.getMessage(),e);}
        BridgeLog.add(label+" · "+(SystemClock.elapsedRealtime()-start)+" ms");
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        return text;
    }
}
