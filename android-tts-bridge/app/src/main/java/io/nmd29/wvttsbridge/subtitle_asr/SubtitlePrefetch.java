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
    private final BiliSource source;
    private FutureTask<JSONObject> task;
    private boolean closed;
    public SubtitlePrefetch(Context context,String scope,SessionTrace trace){
        app=context.getApplicationContext();this.scope=scope;this.trace=trace;source=new BiliSource(app,trace);
    }
    boolean sameAccount(){return scope.equals(BiliAccountStore.feedScope(app));}
    public synchronized void start(JSONObject identity,String key){
        if(closed||task!=null)return;
        trace.inc(SessionTrace.Count.SUB_START);
        task=new FutureTask<>(()->{
            long started=SystemClock.elapsedRealtime();
            try{
                if(!sameAccount())throw new IOException("Tài khoản đã thay đổi");
                BridgeLog.add("Phụ đề · kiểm tra nguồn song song");
                JSONObject track=source.resolveSubtitles(identity,BridgeLog::add,key);
                if(!sameAccount())throw new IOException("Tài khoản đã thay đổi");
                BridgeLog.add("Phụ đề · kiểm tra nguồn hoàn tất sau "+(SystemClock.elapsedRealtime()-started)+" ms");
                return track;
            }catch(Exception e){BridgeLog.add("Phụ đề · kiểm tra nguồn bị gián đoạn hoặc lỗi · "+e.getClass().getSimpleName());throw e;}finally{source.close();trace.inc(SessionTrace.Count.SUB_END);}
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
        source.close();
    }
}
