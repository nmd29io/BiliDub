package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import android.content.Context;

/** Event-driven history. The IO queue serializes opening/closing with history UI operations. */
public final class HistoryRecorder {
    private static final java.util.concurrent.ExecutorService IO=java.util.concurrent.Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-history"));
    private final HistoryCheckpoint cadence=new HistoryCheckpoint();
    private double saved=Double.NaN;
    private final HistoryMedia media;
    private final java.util.function.BooleanSupplier current;
    public HistoryRecorder(HistoryMedia media,java.util.function.BooleanSupplier current){this.media=media;this.current=current;}
    public void enqueue(Context c,double position,long now,boolean force){
        if(media.isWeb()||!force||!current.getAsBoolean()||!Double.isFinite(position))return;
        Context app=c.getApplicationContext();IO.execute(()->checkpoint(app,position));
    }
    public void observe(Context c,double position,long now,boolean running,boolean stopped){
        if(cadence.due(position,now,running,stopped))enqueue(c,position,now,true);
    }
    public static void afterPending(Runnable task){IO.execute(task);}
    private void checkpoint(Context c,double position){
        if(Double.isFinite(saved)&&Math.abs(position-saved)<.5)return;
        WatchEntry entry=HistoryRepository.save(c,media,position);if(entry!=null){media.historyTrace().inc(SessionTrace.Count.HISTORY_SAVE);saved=position;HistorySync.report(c,media,entry);}
    }
}
