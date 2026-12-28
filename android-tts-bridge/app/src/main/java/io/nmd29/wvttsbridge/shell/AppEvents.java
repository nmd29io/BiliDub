package io.nmd29.wvttsbridge.shell;

import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Process-local observer; UI subscriptions are explicitly closed with their owner. */
public final class AppEvents {
    public enum Change { TITLES, TITLE_LIST, FEED_CACHE, SUBTITLE_CACHE, X_LIKE, X_BOOKMARK, X_FOLLOW, BILI_LIKE, BILI_SAVE, SOCIAL_STATE }
    private static final java.util.concurrent.atomic.AtomicLong revision=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong subtitleRevision=new java.util.concurrent.atomic.AtomicLong();
    public static long subtitleRevision(){return subtitleRevision.get();}
    public static long titleRevision(){return revision.get();}
    private static final CopyOnWriteArrayList<Consumer<Change>> listeners=new CopyOnWriteArrayList<>();
    public static AutoCloseable observe(Consumer<Change> listener){listeners.add(listener);return ()->listeners.remove(listener);}
    public static void forget(AutoCloseable subscription){if(subscription!=null)try{subscription.close();}catch(Exception ignored){}}
    public static void publish(Change change){
        if(change==Change.TITLES)revision.incrementAndGet();
        if(change==Change.SUBTITLE_CACHE)subtitleRevision.incrementAndGet();
        Runnable dispatch=()->{for(Consumer<Change> listener:listeners)listener.accept(change);};
        if(Looper.myLooper()==Looper.getMainLooper())dispatch.run();else new Handler(Looper.getMainLooper()).post(dispatch);
    }
}
