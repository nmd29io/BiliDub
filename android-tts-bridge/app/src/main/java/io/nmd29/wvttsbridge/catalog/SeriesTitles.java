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
    private final Set<String> attempted=new HashSet<>(),manualShown=new HashSet<>(),requested=new LinkedHashSet<>(),originals=new HashSet<>();
    private TitleRepository.Job job;
    private boolean active,closed;
    public SeriesTitles(Activity host,ListView list,List<SeriesInfo.Episode> rows,BiConsumer<View,SeriesInfo.Episode> bind){
        this.host=host;this.list=list;this.rows=rows;this.bind=bind;
        events=AppEvents.observe(change->{if(change==AppEvents.Change.SUBTITLE_CACHE){if(active)redraw();return;}if(change!=AppEvents.Change.TITLES&&change!=AppEvents.Change.FEED_CACHE)return;cancel();values.clear();attempted.clear();manualShown.clear();requested.clear();originals.clear();redraw();visible();});
    }
    private boolean showTranslations(SeriesInfo.Episode e){return TitleRepository.enabled(host,"SERIES")||manualShown.contains(e.route);}
    public String display(SeriesInfo.Episode e){return showTranslations(e)&&!originals.contains(e.route)?values.getOrDefault(e.route,e.title):e.title;}
    public String detail(SeriesInfo.Episode e){return showTranslations(e)&&!originals.contains(e.route)?TitleRepository.authorMetadata(e.detail(),e.author,TitleRepository.authorTranslation(e,values)):e.detail();}
    public void bindAction(android.widget.TextView action,SeriesInfo.Episode e){
        boolean available=showTranslations(e)&&TitleRepository.cardTranslated(e,values),loading=requested.contains(e.route);
        action.setVisibility(available||TitleRepository.cardNeeds(e)?View.VISIBLE:View.GONE);
        if(action instanceof io.nmd29.wvttsbridge.player_ui.PlayerIconButton){io.nmd29.wvttsbridge.player_ui.PlayerIconButton icon=(io.nmd29.wvttsbridge.player_ui.PlayerIconButton)action;icon.busy(loading);icon.crossed(!loading&&(!available||originals.contains(e.route)));icon.setTextColor(loading||available&&!originals.contains(e.route)?io.nmd29.wvttsbridge.shell.UiStyle.accent(host):io.nmd29.wvttsbridge.shell.UiStyle.inactive(host));String label=loading?"Đang dịch tập và tác giả":available&&!originals.contains(e.route)?"Xem bản gốc":"Dịch tập và tác giả";icon.setContentDescription(label);icon.setTooltipText(label);}
        action.setEnabled(!loading);
        action.setOnClickListener(v->{if(available){if(!originals.add(e.route))originals.remove(e.route);}else{manualShown.add(e.route);if(TitleRepository.cardMissing(e,values))requested.add(e.route);originals.remove(e.route);attempted.remove(e.route);}redraw();visible();});
    }
    public void settingsChanged(){cancel();attempted.clear();redraw();visible();}
    public void active(boolean value){if(active==value)return;active=value;if(!value){cancel();attempted.clear();}else visible();}
    private void redraw(){
        if(list.getAdapter() instanceof android.widget.BaseAdapter)((android.widget.BaseAdapter)list.getAdapter()).notifyDataSetChanged();
    }
    public void visible(){
        if(closed||!active||!list.isShown()||job!=null||(!TitleRepository.enabled(host,"SERIES")&&requested.isEmpty()))return;
        int first=Math.max(0,list.getFirstVisiblePosition()),end=Math.min(rows.size(),first+list.getChildCount());
        List<SeriesInfo.Episode> batch=new ArrayList<>();
        boolean manual=!requested.isEmpty();if(manual){for(SeriesInfo.Episode e:rows)if(requested.contains(e.route)&&batch.size()<12)batch.add(e);}
        else for(int i=first;i<end&&batch.size()<12;i++){
            SeriesInfo.Episode e=rows.get(i);if(TitleRepository.cardMissing(e,values)&&!attempted.contains(e.route))batch.add(e);
        }
        if(batch.isEmpty())return;
        for(SeriesInfo.Episode e:batch)attempted.add(e.route);
        final var work=TitleRepository.cardWork(batch,values);
        TitleRepository.Job current=new TitleRepository.Job(manual,"SERIES");job=current;
        new Thread(()->current.run(host.getApplicationContext(),work,new TitleRepository.Result(){
            public void batch(Map<String,String> translated){host.runOnUiThread(()->{if(!closed&&job==current){values.putAll(translated);redraw();}});}
            public void done(String error){host.runOnUiThread(()->{if(!closed&&job==current){job=null;for(SeriesInfo.Episode e:batch)requested.remove(e.route);redraw();if(error.isEmpty()||!requested.isEmpty())visible();}});}
        }),"series-titles").start();
    }
    private void cancel(){if(job!=null){job.cancel();job=null;}}
    public void close(){closed=true;AppEvents.forget(events);cancel();}
}
