package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import io.nmd29.wvttsbridge.history_storage.StreamCache;
import io.nmd29.wvttsbridge.playback.StreamQuality;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitlePrefetch;

import android.content.Context;
import android.os.SystemClock;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Resolves one media request, with platform-specific account/cache checks and optional subtitle prefetch. */
public final class MediaSourceResolver {
    private final Context app;
    private final SessionTrace trace;
    private final String raw;
    private final int preference;
    private final boolean xLowQuality,web;
    private final WebStreamResolver.Prepared prepared;
    private final BiliSource source;
    private volatile XSource xResolver;
    private volatile SubtitlePrefetch prefetch;
    private String resolvedScope;
    private boolean resolvedX;
    public MediaSourceResolver(Context app,String raw,SessionTrace trace)throws Exception{
        this.app=app;this.raw=raw;this.trace=trace;
        PreferenceStore prefs=new AndroidPreferenceStore(app);
        preference=prefs.get(PreferenceStore.VIDEO_QUALITY);xLowQuality=prefs.get(PreferenceStore.X_LOW_QUALITY);
        web=!VideoLink.platform(raw);prepared=web?WebStreamResolver.prepared(raw):null;
        if(web&&prepared==null)throw new java.io.IOException("Web · cần chọn lại luồng công khai");
        source=web?null:new BiliSource(app,trace);
    }
    public JSONObject resolve(BooleanSupplier canceled,long started)throws Exception{
        String scope=BiliAccountStore.feedScope(app);long generation=StreamCache.epoch();
        String qualityScope=scope+":qn="+StreamQuality.requestQn(preference);
        boolean x=VideoLink.isX(raw);resolvedX=x;resolvedScope=scope;
        if(!x&&!web){prefetch=new SubtitlePrefetch(app,scope,trace);}
        if(canceled.getAsBoolean())return null;
        JSONObject data=x||web?null:StreamCache.get(qualityScope,raw,System.currentTimeMillis());
        if(web){data=prepared.payload();}
        else if(x){
            String xScope=XSessionStore.scope(app);resolvedScope=xScope;
            XSession xSession=XSessionStore.read(app);
            try(XSource xs=new XSource(xSession)){xResolver=xs;if(canceled.getAsBoolean())return null;data=xs.resolve(raw,xLowQuality);}finally{xResolver=null;}
            if(!xScope.equals(XSessionStore.scope(app)))throw new java.io.IOException("X · tài khoản đã thay đổi");
        }
        else if(data==null){data=source.resolveMedia(raw,step->BridgeLog.add("Mở video · "+step),preference,prefetch::start);
            if(!canceled.getAsBoolean()&&!data.getJSONObject("metadata").optBoolean("preview")&&scope.equals(BiliAccountStore.feedScope(app))){StreamCache.put(qualityScope,raw,data,System.currentTimeMillis(),generation);trace.inc(SessionTrace.Count.STREAM_WRITE);}
        }else{trace.inc(SessionTrace.Count.STREAM_HIT);BridgeLog.add("Mở video · dùng stream cache");prefetch.start(data,"");}
        // Read the persisted catalogue status on this worker, independent of cue loading/ASR.
        if(!x&&!web){JSONObject m=data.getJSONObject("metadata");
            io.nmd29.wvttsbridge.subtitle_asr.SubtitleStatus.Record status=m.optBoolean("preview")?null:io.nmd29.wvttsbridge.subtitle_asr.SubtitleStatus.read(app,scope,m.getString("bvid"),m.getString("aid"),m.getString("cid"),m.getInt("part"));
            data.put("originalSubtitleState",status==null?0:status.state);
        }
        trace.resolved();BridgeLog.add("Mở video · stream sẵn sàng sau "+(SystemClock.elapsedRealtime()-started)+" ms");
        if(!x&&!web&&!scope.equals(BiliAccountStore.feedScope(app)))throw new java.io.IOException("Tài khoản đã thay đổi");
        if(canceled.getAsBoolean())return null;
        return data;
    }
    // Recheck after waiting for service/history; a resolver may have finished under an old account.
    public void checkAccount()throws java.io.IOException{
        if(web)return;
        if(resolvedScope==null||!resolvedScope.equals(resolvedX?XSessionStore.scope(app):BiliAccountStore.feedScope(app)))
            throw new java.io.IOException("Tài khoản đã thay đổi");
    }
    public SubtitlePrefetch prefetch(){return prefetch;}
    public void closeNetwork(){if(source!=null)source.close();XSource x=xResolver;if(x!=null)x.close();}
    public void closePrefetch(){SubtitlePrefetch sub=prefetch;if(sub!=null)sub.close();}
}
