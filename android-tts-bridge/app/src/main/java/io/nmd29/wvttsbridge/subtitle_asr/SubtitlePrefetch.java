package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.catalog.BiliSource;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;

import android.content.Context;
import android.os.SystemClock;
import java.io.IOException;
import java.util.concurrent.*;
import org.json.JSONObject;

/** A single cancellable raw-track request. Ownership moves from opening coordinator to service. */
public final class SubtitlePrefetch implements AutoCloseable {
    private final Context app;
    private final String scope;
    private final SessionTrace trace;
    private BiliSource source;
    private String identityKey;
    private FutureTask<JSONObject> task;
    private boolean closed;
    public SubtitlePrefetch(Context context,String scope,SessionTrace trace){
        app=context.getApplicationContext();this.scope=scope;this.trace=trace;
    }
    boolean sameAccount(){return scope.equals(BiliAccountStore.feedScope(app));}
    public synchronized void start(JSONObject identity,String key){
        if(closed)return;
        JSONObject m=identity.optJSONObject("metadata");
        if(m==null)return;
        String next=identity.optString("route")+"|"+m.optString("aid")+"|"+m.optString("cid")+"|"+m.optInt("part")+"|"+m.optDouble("duration");
        if(task!=null&&next.equals(identityKey))return;
        if(task!=null&&!task.isDone()){trace.inc(SessionTrace.Count.SUB_CANCEL);task.cancel(true);}
        if(source!=null)source.close();
        identityKey=next;
        BiliSource request=new BiliSource(app,trace);source=request;
        trace.inc(SessionTrace.Count.SUB_START);
        task=new FutureTask<>(()->{
            long started=SystemClock.elapsedRealtime();
            try{
                if(!sameAccount())throw new IOException("Tài khoản đã thay đổi");
                BridgeLog.add("Phụ đề · kiểm tra nguồn song song");
                JSONObject track=request.resolveSubtitles(identity,BridgeLog::add,key);
                if(!sameAccount())throw new IOException("Tài khoản đã thay đổi");
                BridgeLog.add("Phụ đề · kiểm tra nguồn hoàn tất sau "+(SystemClock.elapsedRealtime()-started)+" ms");
                return track;
            }catch(Exception e){BridgeLog.add("Phụ đề · kiểm tra nguồn bị gián đoạn hoặc lỗi · "+e.getClass().getSimpleName());throw e;}finally{request.close();trace.inc(SessionTrace.Count.SUB_END);}
        });
        new Thread(task,"bili-subtitles-prefetch").start();
    }
    public JSONObject await()throws Exception{
        FutureTask<JSONObject> current;
        synchronized(this){if(closed||task==null)throw new IOException("Đã hủy phụ đề");current=task;}
        try{return current.get();}
        catch(ExecutionException e){if(e.getCause() instanceof Exception)throw (Exception)e.getCause();throw e;}
    }
    @Override public synchronized void close(){
        if(closed)return;closed=true;
        if(task!=null&&!task.isDone()){trace.inc(SessionTrace.Count.SUB_CANCEL);task.cancel(true);}
        if(source!=null)source.close();
    }
}
