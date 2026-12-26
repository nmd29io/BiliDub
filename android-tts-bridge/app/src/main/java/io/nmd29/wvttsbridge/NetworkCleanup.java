package io.nmd29.wvttsbridge;

import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;

/** TLS socket close/cancel can write close_notify. Never do it on Android UI threads. */
final class NetworkCleanup {
    private static final ExecutorService worker=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"bili-net-cleanup");t.setDaemon(true);return t;});
    private static void safe(Runnable op){try{op.run();}catch(RuntimeException e){BridgeLog.add("Dọn kết nối · "+e.getClass().getSimpleName());}}
    static void run(Runnable op){worker.execute(()->safe(op));}
    static void cancel(Call call){if(call!=null)run(call::cancel);}
    /** Snapshot the exact calls before queuing work; a new playback generation must not be cancelled. */
    static void cancelSnapshot(OkHttpClient client,Call tracked){
        Set<Call> calls=new HashSet<>(client.dispatcher().runningCalls());
        calls.addAll(client.dispatcher().queuedCalls());if(tracked!=null)calls.add(tracked);
        if(!calls.isEmpty())run(()->{for(Call call:calls)safe(call::cancel);});
    }
    /** Used for disposable clients, never for shared translation/download clients. */
    static void close(OkHttpClient client,Collection<Call> tracked){
        List<Call> exact=new ArrayList<>(tracked);
        run(()->{
            for(Call call:exact)safe(call::cancel);
            safe(()->client.dispatcher().cancelAll());
            safe(()->client.connectionPool().evictAll());
            safe(()->client.dispatcher().executorService().shutdown());
        });
    }
    /** A BiliSource owns its dispatcher, but idle TLS connections belong to the shared pool. */
    static void closeRetainingPool(OkHttpClient client,Call tracked){
        run(()->{if(tracked!=null)safe(tracked::cancel);safe(()->client.dispatcher().cancelAll());safe(()->client.dispatcher().executorService().shutdown());});
    }
    static void close(OkHttpClient client,Call tracked){close(client,tracked==null?Collections.emptyList():Collections.singletonList(tracked));}
}
