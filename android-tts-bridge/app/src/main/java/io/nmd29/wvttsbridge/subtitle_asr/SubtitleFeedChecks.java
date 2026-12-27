package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.catalog.BiliFeed;
import io.nmd29.wvttsbridge.catalog.BiliSource;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.catalog.VideoListItem;

import android.content.Context;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;

/** Only committed visible rows; at most two running probes, no unbounded scroll queue. */
public final class SubtitleFeedChecks {
    private static final ExecutorService WORK=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"subtitle-card");t.setDaemon(true);return t;});
    private final Context app;private final Handler main=new Handler(Looper.getMainLooper());private final Runnable changed;
    private final String scope;private final long epoch;
    private final LinkedHashMap<String,BiliFeed.Item> wanted=new LinkedHashMap<>();
    private final HashMap<String,BiliSource> active=new HashMap<>();
    private final LinkedHashMap<String,Long> tried=new LinkedHashMap<>();
    private final HashSet<String> prefetched=new HashSet<>();
    private boolean suspended;
    public SubtitleFeedChecks(Context c,Runnable changed){app=c.getApplicationContext();scope=BiliAccountStore.feedScope(app);epoch=FeedCache.epoch();this.changed=changed;}
    public void visible(List<? extends VideoListItem> rows){
        suspended=false;wanted.clear();for(VideoListItem row:rows)if(row instanceof BiliFeed.Item){BiliFeed.Item i=(BiliFeed.Item)row;wanted.put(i.id,i);}pump();
    }
    public void suspend(){suspended=true;wanted.clear();for(Map.Entry<String,BiliSource> job:active.entrySet()){tried.remove(job.getKey());job.getValue().close();}}
    private boolean valid(){return !suspended&&FeedCache.usable(epoch)&&scope.equals(BiliAccountStore.feedScope(app));}
    private void pump(){
        if(!valid())return;
        long now=System.currentTimeMillis();
        for(BiliFeed.Item i:wanted.values()){
            if(active.size()>=2)return;
            if(active.containsKey(i.id)||SubtitleStatus.state(scope,i)!=BiliSubtitle.Availability.UNKNOWN||now-tried.getOrDefault(i.id,0L)<60000)continue;
            tried.put(i.id,now);while(tried.size()>512)tried.remove(tried.keySet().iterator().next());launch(i,false);
        }
        if(!active.isEmpty())return;
        // Only two successful, prioritized cards per feed lifetime; after catalogue checks.
        if(prefetched.size()<2)for(BiliFeed.Item i:wanted.values()){
            if(prefetched.contains(i.id)||SubtitleStatus.state(scope,i)!=BiliSubtitle.Availability.HAS)continue;
            prefetched.add(i.id);launch(i,true);break;
        }
    }
    private void launch(BiliFeed.Item item,boolean raw){
        BiliSource source=new BiliSource(app);active.put(item.id,source);
        WORK.execute(()->{try{if(raw)source.prefetchFeedSubtitles(item);else source.checkFeedSubtitles(item);}catch(Exception ignored){}
            finally{source.close();main.post(()->{active.remove(item.id);if(valid()){changed.run();pump();}});}});
    }
}
