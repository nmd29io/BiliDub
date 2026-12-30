package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.subtitle_asr.AsrJob;
import io.nmd29.wvttsbridge.subtitle_asr.AsrRuntime;
import io.nmd29.wvttsbridge.playback.PlaybackService;


import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.atomic.*;

/** Automatic selected-model residency; file changes remain serialized. */
public final class ModelMemory {
    private static final AtomicBoolean started=new AtomicBoolean();
    private static final AtomicLong asrGeneration=new AtomicLong(),vadGeneration=new AtomicLong();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final AtomicBoolean needsWarm=new AtomicBoolean();
    private static final AtomicLong mtGeneration=new AtomicLong();
    private static final java.util.concurrent.ExecutorService MT=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"mt-model");t.setDaemon(true);return t;});
    public static void startup(Context c){
        if(started.compareAndSet(false,true)){preload(c);PiperRuntime.migrateInstalled(c);}
        else if(needsWarm.getAndSet(false))preload(c);
    }
    private static void warmTranslation(Context app,long generation){
        if(mtGeneration.get()!=generation||RuntimeAccess.busy())return;
        try{TranslationModels.warmSelected(app);}
        catch(Exception|LinkageError e){io.nmd29.wvttsbridge.infrastructure.BridgeLog.add("Dịch offline · nạp trước chưa thành công · "+e.getClass().getSimpleName());}
    }
    public static void preload(Context c){
        Context app=c.getApplicationContext();long ag=asrGeneration.incrementAndGet(),vg=vadGeneration.incrementAndGet(),mg=mtGeneration.incrementAndGet();
        PiperRuntime.warmSelected(app);
        PiperRuntime.afterWork(()->MT.execute(()->{
            warmTranslation(app,mg);
            AsrJob.preload(app,()->asrGeneration.get()==ag,()->vadGeneration.get()==vg);
        }));
    }
    public static void translationSettingsChanged(Context c){
        Context app=c.getApplicationContext();long generation=mtGeneration.incrementAndGet();
        MT.execute(()->warmTranslation(app,generation));
    }
    public static void asrSettingsChanged(Context c){
        // Applied after the previous ASR job ends, never free a model being used.
        Context app=c.getApplicationContext();long ag=asrGeneration.incrementAndGet(),vg=vadGeneration.incrementAndGet();
        AsrJob.preload(app,()->asrGeneration.get()==ag,()->vadGeneration.get()==vg);
    }
    /** Same serialized worker protects deleting an installed ASR model from a pending warmup. */
    public static boolean changeAsrFiles(Runnable change,Runnable complete){
        if(!RuntimeAccess.beginMutation(PlaybackService.playbackInUse()))return false;
        asrGeneration.incrementAndGet();vadGeneration.incrementAndGet();
        AsrJob.unload(true,true,()->{try{change.run();}finally{RuntimeAccess.endMutation();MAIN.post(complete);}});
        return true;
    }
    public static boolean removeSherpa(Context c,java.util.function.Consumer<Boolean> complete){
        if(!RuntimeAccess.beginMutation(PlaybackService.playbackInUse()))return false;
        Context app=c.getApplicationContext();
        asrGeneration.incrementAndGet();vadGeneration.incrementAndGet();
        PiperRuntime.unloadSelected(()->AsrJob.unload(true,true,()->{
            boolean deleted;
            try{deleted=AsrRuntime.file(app).delete();}finally{RuntimeAccess.endMutation();}
            MAIN.post(()->complete.accept(deleted));
        }));
        return true;
    }
    public static void trimIdle(){
        if(PlaybackService.playbackInUse())return;
        needsWarm.set(true);mtGeneration.incrementAndGet();asrGeneration.incrementAndGet();vadGeneration.incrementAndGet();
        MT.execute(()->{if(!PlaybackService.playbackInUse())TranslationRuntime.unload();});
        AsrJob.trimIdle();
    }
}
