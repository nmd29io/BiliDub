package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.widget.*;
import java.util.*;
import java.util.function.*;

/** Platform feeds and account video lists use the same renderer, layouts and title cache as Bilibili. */
final class PlatformVideoRows extends VideoRows implements AutoCloseable {
    private final List<VideoListItem> rows;
    private final ListView list;
    private final String preference;
    private final Supplier<String> accountScope;
    private final AutoCloseable events;
    private final Map<String,String> translated=new HashMap<>();
    private final Set<String> attempted=new HashSet<>();
    private TitleRepository.Job job;
    private String profile="",scope="";
    private long epoch=-1;
    private boolean active,accounts,closed;
    PlatformVideoRows(Activity host,ListView list,List<VideoListItem> rows,String preference,Supplier<String> accountScope,IntConsumer click){
        super(host,VideoRows.preference(host,preference),144,81,3,15,false,click,null);
        this.list=list;this.rows=rows;this.preference=preference;this.accountScope=accountScope;
        list.setAdapter(this);list.setOnItemClickListener((p,v,i,id)->activate(i-list.getHeaderViewsCount(),false));
        events=AppEvents.observe(change->{if(closed)return;cancel();attempted.clear();if(validScope())sync();notifyDataSetChanged();translate();});
    }
    int size(){return rows.size();}
    Object entry(int i){return rows.get(i);}
    @Override public boolean hasStableIds(){return false;}
    long stableId(int i){return rows.get(i).key().hashCode();}
    String title(int i){VideoListItem r=rows.get(i);return TitleRepository.enabled(host)?translated.getOrDefault(r.key(),r.title()):r.title();}
    String detail(int i){return rows.get(i).detail();}
    boolean hasCoverSlot(int i){return !rows.get(i).url().isEmpty();}
    void cover(int i,ImageView target){String url=rows.get(i).cover();if(active&&validScope()){if(rows.get(i) instanceof WebVideoMetadata.Item)CoverLoader.bindWeb(target,url,FeedCache.epoch());else CoverLoader.bind(target,url,FeedCache.epoch());}else{target.setTag(null);target.setImageBitmap(FeedCovers.get(url));}}
    boolean validScope(){return scope.equals(accountScope.get());}
    PlayerIconButton chooser(String text){return VideoRows.chooser(host,text,()->layout,next->{if(!accounts&&!closed){VideoRows.save(host,preference,next);change(list,next);}});}
    void accounts(boolean value){accounts=value;change(list,value?VideoLayout.LIST:VideoRows.preference(host,preference));}
    void active(boolean value){
        if(closed)return;
        boolean changed=active!=value;active=value;
        if(!value){cancel();return;}
        sync();accounts(accounts);if(changed)notifyDataSetChanged();translate();
    }
    private void sync(){
        String next=TitleRepository.profile(host),session=accountScope.get();long currentEpoch=FeedCache.epoch();
        if(!next.equals(profile)||!session.equals(scope)||epoch!=currentEpoch){cancel();translated.clear();attempted.clear();profile=next;scope=session;epoch=currentEpoch;}
    }
    void reset(){cancel();translated.clear();attempted.clear();notifyDataSetChanged();}
    void rowsChanged(){notifyDataSetChanged();translate();}
    private void cancel(){if(job!=null){job.cancel();job=null;}}
    private void translate(){
        if(closed||!active||!validScope()||job!=null||!TitleRepository.enabled(host))return;
        List<VideoListItem> pending=new ArrayList<>();
        for(VideoListItem row:rows)if(TitleRepository.needsTranslation(row)&&!translated.containsKey(row.key())&&!attempted.contains(row.key()))pending.add(row);
        if(pending.isEmpty())return;
        final TitleRepository.Job task=new TitleRepository.Job();job=task;
        new Thread(()->task.run(host.getApplicationContext(),pending,new TitleRepository.Result(){
            public void batch(Map<String,String> values){host.runOnUiThread(()->{if(!closed&&active&&job==task&&validScope()){translated.putAll(values);notifyDataSetChanged();}});}
            public void done(String error){host.runOnUiThread(()->{if(closed||!active||job!=task||!validScope())return;job=null;for(VideoListItem row:pending)attempted.add(row.key());if(error.isEmpty())translate();});}
        }),"platform-titles").start();
    }
    public void close(){closed=true;cancel();AppEvents.forget(events);translated.clear();attempted.clear();}
}
