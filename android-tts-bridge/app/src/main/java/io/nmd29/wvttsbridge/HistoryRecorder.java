package io.nmd29.wvttsbridge;
import android.content.Context;

/** One recorder per play session. Avoid repeated writes while paused and stale session saves. */
final class HistoryRecorder {
    private static final java.util.concurrent.ExecutorService IO=java.util.concurrent.Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-history"));
    private long lastQueued;
    synchronized void enqueue(Context c,double position,long now,boolean force){
        if(!force&&now-lastQueued<15000)return;
        lastQueued=now;Context app=c.getApplicationContext();
        IO.execute(()->checkpoint(app,position,now,force));
    }
    static void afterPending(Runnable task){IO.execute(task);}
    private double saved=Double.NaN;
    private long last;
    private final NativeMedia media;
    HistoryRecorder(NativeMedia media){this.media=media;}
    void checkpoint(Context c,double position,long now,boolean force){
        if(!Double.isFinite(position)||(!force&&now-last<15000))return;
        if(Double.isFinite(saved)&&Math.abs(position-saved)<.5)return;
        WatchEntry entry=HistoryRepository.save(c,media,position);last=now;if(entry!=null){saved=position;HistorySync.report(c,media,entry);}
    }
}
