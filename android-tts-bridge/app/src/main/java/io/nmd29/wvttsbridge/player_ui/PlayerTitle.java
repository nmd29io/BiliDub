package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.TitleRef;
import io.nmd29.wvttsbridge.history_storage.TitleRepository;

import android.app.Activity;
import java.util.Collections;
import java.util.Map;
import java.util.function.Consumer;

/** One title translation across all watch surfaces; never blocks player startup. */
final class PlayerTitle implements AutoCloseable {
    private final Activity host;
    private final TitleRef item;
    private final AutoCloseable subscription;
    private final Consumer<String> display;
    private TitleRepository.Job job;
    private boolean closed,manualShown;private Runnable settled=()->{};
    void settled(Runnable action){settled=action;}
    boolean loading(){return job!=null;}
    void manual(){manualShown=true;refresh(true);}
    private String profile="";

    PlayerTitle(Activity host,TitleRef media,Consumer<String> display){
        this.host=host;this.display=display;
        item=media;subscription=AppEvents.observe(change->{if(change==AppEvents.Change.TITLES)refresh();else if(change==AppEvents.Change.FEED_CACHE)cancel();});
    }
    void refresh(){refresh(false);}
    private void refresh(boolean explicit){
        if(closed)return;
        cancel();String next=TitleRepository.profile(host);
        if(!next.equals(profile)){manualShown=explicit;display.accept(item.originalTitle());profile=next;}if(!TitleRepository.enabled(host)&&!manualShown&&!explicit)display.accept(item.originalTitle());
        boolean manual=explicit||manualShown;if((!manual&&!TitleRepository.enabled(host))||!TitleRepository.needsTranslation(item))return;
        TitleRepository.Job current=new TitleRepository.Job(manual);job=current;
        new Thread(()->current.run(host.getApplicationContext(),Collections.singletonList(item),new TitleRepository.Result(){
            public void batch(Map<String,String> values){
                String translated=values.get(item.titleId());
                if(translated!=null)host.runOnUiThread(()->{if(!closed&&job==current&&(manual||TitleRepository.enabled(host)))display.accept(translated);});
            }
            public void done(String error){host.runOnUiThread(()->{if(!closed&&job==current){job=null;settled.run();if(!error.isEmpty())BridgeLog.add("Tiêu đề video · "+error);}});}
        }),"player-title").start();
    }
    private void cancel(){if(job!=null){job.cancel();job=null;}}
    @Override public void close(){closed=true;AppEvents.forget(subscription);cancel();}
}
