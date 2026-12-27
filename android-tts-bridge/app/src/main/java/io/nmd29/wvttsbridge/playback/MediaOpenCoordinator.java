package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.HistoryRecorder;
import io.nmd29.wvttsbridge.history_storage.HistoryRepository;
import io.nmd29.wvttsbridge.catalog.MediaSourceResolver;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.runtime.RuntimeAccess;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import io.nmd29.wvttsbridge.catalog.VideoLink;

import android.content.Context;
import java.util.concurrent.Executor;
import android.content.Intent;
import android.os.SystemClock;
import org.json.JSONObject;

/** Owns one cancellable API resolution and transfers its service session exactly once. */
final class MediaOpenCoordinator implements MediaOpenAccess.Job {
    private final Context app;
    private final Executor main;
    private final SessionTrace trace;
    private final MediaOpenAccess.Listener listener;
    private volatile boolean canceled;
    private volatile MediaSourceResolver resolver;
    private volatile String session;
    private volatile double position;
    public double position(){return position;}
    private boolean held,transferred,openingLease;
    final long started=SystemClock.elapsedRealtime();

    MediaOpenCoordinator(Context context,Executor main,MediaOpenAccess.Listener listener){
        app=context.getApplicationContext();this.main=main;this.listener=listener;
        trace=new AndroidPreferenceStore(app).get(PreferenceStore.DEEP_DIAGNOSTICS)?new SessionTrace(true,SystemClock::elapsedRealtime,android.os.Process::getElapsedCpuTime,BridgeLog::add):SessionTrace.OFF;
    }
    public long started(){return started;}
    public void start(String raw,double requested){
        try{
            VideoLink.validate(raw);if(!RuntimeAccess.beginOpen())throw new java.io.IOException("Đang thay đổi runtime · thử lại sau");openingLease=true;PlaybackService.acquireUse();held=true;
            app.startForegroundService(new Intent(app,PlaybackService.class));
            MediaSourceResolver source=new MediaSourceResolver(app,raw,trace);resolver=source;
            new Thread(()->{
                boolean adopted=false;
                try{
                    JSONObject data=source.resolve(()->canceled,started);
                    if(data==null||canceled)return;
                    if(!PlaybackService.awaitReady(()->canceled,6000)){if(canceled)return;throw new java.io.IOException("Trình phát chưa sẵn sàng");}
                    // Wait for the old session's final history write before accepting replacement.
                    java.util.concurrent.CountDownLatch history=new java.util.concurrent.CountDownLatch(1);
                    HistoryRecorder.afterPending(history::countDown);
                    if(!history.await(3,java.util.concurrent.TimeUnit.SECONDS)){if(canceled)return;throw new java.io.IOException("Chưa đóng được lịch sử phiên trước");}
                    if(canceled)return;
                    source.checkAccount();
                    String accepted=PlaybackService.acceptShared(data,()->canceled,trace,source.prefetch());
                    adopted=true;
                    NativeMedia current=PlaybackService.currentMedia();
                    position=requested>=0?requested:current!=null&&accepted.equals(current.id)
                        ?HistoryRepository.resumePosition(app,current):0;
                    session=accepted;
                    if(canceled){PlaybackService.closeMedia(session);return;}
                    if(current!=null&&accepted.equals(current.id))HistoryRepository.opened(app,current,position,()->PlaybackService.currentMedia()==current);
                    trace.handoff();BridgeLog.add("Mở video · bàn giao phiên phát sau "+(SystemClock.elapsedRealtime()-started)+" ms");
                    main.execute(()->{if(!canceled)listener.available(session);});
                }catch(Exception e){if(!canceled){trace.finish("open-error");BridgeLog.add("Mở video · không mở được phiên · "+e.getClass().getSimpleName());BridgeLog.flushNow();}main.execute(()->{if(!canceled){release();listener.failed(e);}});}
                finally{source.closeNetwork();if(!adopted)source.closePrefetch();}
            },"bili-open-media").start();
        }catch(Exception e){trace.finish("open-error");release();listener.failed(e);}
    }
    public String session(){return session;}
    public void transfer(){transferred=true;release();}
    private void release(){if(held){held=false;PlaybackService.releaseUse();}if(openingLease){openingLease=false;RuntimeAccess.endOpen();}}
    @Override public void close(){
        canceled=true;PlaybackService.wakeOpenWaiters();MediaSourceResolver source=resolver;if(source!=null)source.closeNetwork();
        if(!transferred){if(source!=null)source.closePrefetch();if(session!=null)PlaybackService.closeMedia(session);trace.finish("open-cancel");if(trace.enabled())BridgeLog.flushNow();}
        release();
    }
}
