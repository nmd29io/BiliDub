package io.nmd29.wvttsbridge;
import android.content.Context;

/** Event-driven history. The IO queue serializes opening/closing with history UI operations. */
final class HistoryRecorder {
    private static final java.util.concurrent.ExecutorService IO=java.util.concurrent.Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-history"));
    private double saved=Double.NaN;
    private final NativeMedia media;
    HistoryRecorder(NativeMedia media){this.media=media;}
    void enqueue(Context c,double position,long now,boolean force){
        if(!force||PlaybackService.currentMedia()!=media||!Double.isFinite(position))return;
        Context app=c.getApplicationContext();IO.execute(()->checkpoint(app,position));
    }
    static void afterPending(Runnable task){IO.execute(task);}
    private void checkpoint(Context c,double position){
        if(Double.isFinite(saved)&&Math.abs(position-saved)<.5)return;
        WatchEntry entry=HistoryRepository.save(c,media,position);if(entry!=null){media.trace.inc(SessionTrace.Count.HISTORY_SAVE);saved=position;HistorySync.report(c,media,entry);}
    }
}
