package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.TitleRef;

import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import java.util.HashSet;
import java.util.concurrent.*;

/** UI-owned cache, populated only by bound transcript rows. ICU stays on a serial worker. */
final class TranscriptPinyin {
    private final LruCache<String,String> cache=new LruCache<>(128);
    private final HashSet<String> pending=new HashSet<>();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,
        new LinkedBlockingQueue<>(),r->new Thread(r,"transcript-pinyin"));
    private volatile int generation;
    private boolean unavailable;
    private static final class Icu {
        static final ThreadLocal<android.icu.text.Transliterator> han=ThreadLocal.withInitial(
            ()->android.icu.text.Transliterator.getInstance("Han-Latin"));
        static String convert(String source){return han.get().transliterate(source);}
    }
    String get(String source,Runnable refresh){
        if(android.os.Build.VERSION.SDK_INT<29||source==null||source.isEmpty())return "";
        String hit=cache.get(source);
        if(hit!=null)return hit;
        if(unavailable||pending.size()>=32||!TitleRef.hasHan(source)||!pending.add(source))return "";
        int token=generation;
        worker.execute(()->{
            if(token!=generation)return;
            String result;
            try{result=Icu.convert(source);}
            catch(RuntimeException|LinkageError e){result=null;}
            String value=result;
            ui.post(()->{
                if(token!=generation)return;
                pending.remove(source);
                if(value==null){unavailable=true;BridgeLog.add("Pinyin · ICU không khả dụng");return;}
                cache.put(source,value);refresh.run();
            });
        });
        return "";
    }
    void cancel(){generation++;worker.getQueue().clear();pending.clear();cache.evictAll();}
}
