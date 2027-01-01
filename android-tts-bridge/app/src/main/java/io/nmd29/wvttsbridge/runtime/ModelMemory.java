package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.subtitle_asr.AsrJob;
import io.nmd29.wvttsbridge.playback.PlaybackService;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** Open native models on demand; only their owning worker may release them. */
public final class ModelMemory {
    private static final AtomicBoolean started=new AtomicBoolean();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService MT=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"mt-model");t.setDaemon(true);return t;});
    private static final AtomicBoolean trimPending=new AtomicBoolean();
    private static final Runnable IDLE=()->{
        if(!PlaybackService.playbackInUse()){
            PiperRuntime.trimIdle();DongLaoRuntime.releaseMemory();
            trimTranslation(false);
        }
    };
    public static void startup(Context c){
        if(started.compareAndSet(false,true))PiperRuntime.migrateInstalled(c);
    }
    public static void translationSettingsChanged(Context c){
        Context app=c.getApplicationContext();
        MT.execute(()->{
            try{TranslationModels.releaseIfUnselected(app);}
            catch(Exception|LinkageError e){io.nmd29.wvttsbridge.infrastructure.BridgeLog.add("Dịch offline · chưa giải phóng model · "+e.getClass().getSimpleName());}
        });
    }
    /** Same serialized worker protects deleting installed ASR files from active inference. */
    public static boolean changeAsrFiles(Runnable change,Runnable complete){
        if(!RuntimeAccess.beginMutation(PlaybackService.playbackInUse()))return false;
        AsrJob.unload(true,true,()->{try{change.run();}finally{RuntimeAccess.endMutation();MAIN.post(complete);}});
        return true;
    }
    private static void trimTranslation(boolean pressure){
        if(!trimPending.compareAndSet(false,true))return;
        MT.execute(()->{try{TranslationRuntime.trimMemory(pressure);}finally{trimPending.set(false);}});
    }
    public static void trimOnPressure(){trimTranslation(true);if(!PlaybackService.playbackInUse())DongLaoRuntime.releaseMemory();}
    public static synchronized void scheduleIdleTrim(){
        MAIN.removeCallbacks(IDLE);
        MAIN.postDelayed(IDLE,PiperRetention.IDLE_GRACE_MS+1000);
    }
}
