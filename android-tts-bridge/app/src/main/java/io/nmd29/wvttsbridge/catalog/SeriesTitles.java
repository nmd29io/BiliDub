package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.history_storage.TitleRepository;

import android.app.Activity;
import android.view.View;
import android.widget.ListView;
import java.util.*;
import java.util.function.BiConsumer;

/** Translate only committed, visible episode rows using the existing title cache/provider. */
public final class SeriesTitles implements AutoCloseable {
    private final Activity host;
    private final ListView list;
    private final List<SeriesInfo.Episode> rows;
    private final BiConsumer<View,SeriesInfo.Episode> bind;
    private final AutoCloseable events;
    private final Map<String,String> values=new HashMap<>();
    private final Set<String> attempted=new HashSet<>();
    private TitleRepository.Job job;
    private boolean active,closed;
    public SeriesTitles(Activity host,ListView list,List<SeriesInfo.Episode> rows,BiConsumer<View,SeriesInfo.Episode> bind){
        this.host=host;this.list=list;this.rows=rows;this.bind=bind;
        events=AppEvents.observe(change->{if(change!=AppEvents.Change.TITLES&&change!=AppEvents.Change.FEED_CACHE)return;cancel();values.clear();attempted.clear();redraw();visible();});
    }
    public String display(SeriesInfo.Episode e){return TitleRepository.enabled(host)?values.getOrDefault(e.route,e.title):e.title;}
    public void active(boolean value){if(active==value)return;active=value;if(!value){cancel();attempted.clear();}else visible();}
    private void redraw(){
        for(int i=0;i<list.getChildCount();i++){View child=list.getChildAt(i);if(child.getTag() instanceof SeriesInfo.Episode)bind.accept(child,(SeriesInfo.Episode)child.getTag());}
    }
    public void visible(){
        if(closed||!active||!list.isShown()||job!=null||!TitleRepository.enabled(host))return;
        int first=Math.max(0,list.getFirstVisiblePosition()),end=Math.min(rows.size(),first+list.getChildCount());
        List<SeriesInfo.Episode> batch=new ArrayList<>();
        for(int i=first;i<end&&batch.size()<12;i++){
            SeriesInfo.Episode e=rows.get(i);if(TitleRepository.needsTranslation(e.title)&&!values.containsKey(e.route)&&!attempted.contains(e.route))batch.add(e);
        }
        if(batch.isEmpty())return;
        for(SeriesInfo.Episode e:batch)attempted.add(e.route);
        TitleRepository.Job current=new TitleRepository.Job();job=current;
        new Thread(()->current.run(host.getApplicationContext(),batch,new TitleRepository.Result(){
            public void batch(Map<String,String> translated){host.runOnUiThread(()->{if(!closed&&job==current){values.putAll(translated);redraw();}});}
            public void done(String error){host.runOnUiThread(()->{if(!closed&&job==current){job=null;if(error.isEmpty())visible();}});}
        }),"series-titles").start();
    }
    private void cancel(){if(job!=null){job.cancel();job=null;}}
    public void close(){closed=true;AppEvents.forget(events);cancel();}
}
