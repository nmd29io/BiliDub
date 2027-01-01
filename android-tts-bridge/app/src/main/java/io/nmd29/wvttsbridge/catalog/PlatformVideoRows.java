package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.history_storage.CoverLoader;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.history_storage.FeedCovers;
import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleStatus;
import io.nmd29.wvttsbridge.history_storage.TitleRepository;
import io.nmd29.wvttsbridge.player_ui.VideoLayout;

import android.app.Activity;
import android.widget.*;
import java.util.*;
import java.util.function.*;

/** Platform feeds and account video lists use the same renderer, layouts and title cache as Bilibili. */
final class PlatformVideoRows extends VideoRows implements AutoCloseable {
    private final List<VideoListItem> rows;
    private ListView list;private StreamList stream;
    private final String preference,titleScope;private final boolean followedChannelPicker;
    private final Supplier<String> accountScope;
    private final AutoCloseable events;
    private final Map<String,String> translated=new HashMap<>();
    private final Set<String> attempted=new HashSet<>(),manualShown=new HashSet<>(),requested=new LinkedHashSet<>();
    private TitleRepository.Job job;
    private String profile="",scope="";
    private long epoch=-1;
    private boolean active,accounts,closed,lastAuto;
    private final io.nmd29.wvttsbridge.history_storage.HistoryAccess watchHistory;
    private final Map<String,io.nmd29.wvttsbridge.history_storage.WatchEntry> watched=new HashMap<>();
    private AutoCloseable watchEvents;private int watchGeneration;private long watchRevision=-1;private String watchScope="";
    private void readWatched(){
        if(watchHistory==null||!active||closed||!validScope())return;
        String target=watchHistory.scope(false);long revision=watchHistory.revision();
        if(target.equals(watchScope)&&watchRevision==revision)return;
        if(!target.equals(watchScope))watched.clear();
        watchScope=target;watchRevision=revision;int token=++watchGeneration;
        watchHistory.read(target,(readScope,entries)->host.runOnUiThread(()->{
            if(closed||!active||!validScope()||token!=watchGeneration||!readScope.equals(watchHistory.scope(false)))return;
            watched.clear();for(io.nmd29.wvttsbridge.history_storage.WatchEntry w:entries)watched.put(w.url,w);
            notifyDataSetChanged();
        }),error->host.runOnUiThread(()->{if(token==watchGeneration)watchRevision=-1;}));
    }
    @Override protected int watchedPercent(int i){
        if(watchHistory==null||!watchScope.equals(watchHistory.scope(false)))return 0;
        VideoListItem row=rows.get(i);io.nmd29.wvttsbridge.playback.VideoId video=io.nmd29.wvttsbridge.playback.VideoId.parse(row.url());
        if(video==null)return 0;
        io.nmd29.wvttsbridge.history_storage.WatchEntry w=watched.get(video.url());
        if(w==null||w.duration<=0)return 0;
        String cid=row.timelineCid();if(!cid.isEmpty()&&!w.cid.isEmpty()&&!cid.equals(w.cid))return 0;
        return (int)(100*w.position/w.duration);
    }
    PlatformVideoRows(Activity host,ListView list,List<VideoListItem> rows,String preference,String titleScope,Supplier<String> accountScope,IntConsumer click){
        this(host,rows,preference,titleScope,accountScope,click,null);
        this.list=list;list.setAdapter(this);list.setOnItemClickListener((p,v,i,id)->activate(i-list.getHeaderViewsCount(),false));
    }
    PlatformVideoRows(Activity host,List<VideoListItem> rows,String preference,String titleScope,Supplier<String> accountScope,IntConsumer click,IntConsumer longClick){
        super(host,VideoRows.preference(host,preference),144,81,3,15,false,click,longClick);
        followedChannelPicker=titleScope.equals("BILIBILI.FOLLOWED_USERS");
        watchHistory=!followedChannelPicker&&(titleScope.startsWith("BILIBILI.")||titleScope.startsWith("X."))?new io.nmd29.wvttsbridge.history_storage.StoreHistoryAccess(host,titleScope.startsWith("X.")):null;
        this.rows=rows;this.preference=preference;this.titleScope=titleScope;this.accountScope=accountScope;lastAuto=TitleRepository.enabled(host,titleScope);
        events=AppEvents.observe(change->{if(change==AppEvents.Change.TITLE_LIST){boolean enabled=TitleRepository.enabled(host,titleScope);if(enabled==lastAuto)return;lastAuto=enabled;if(!closed){cancel();attempted.clear();notifyDataSetChanged();translate();}return;}if(change==AppEvents.Change.SUBTITLE_CACHE){if(active&&!closed){if(stream!=null)refreshSubtitleBadges(stream);else notifyDataSetChanged();}return;}if(change!=AppEvents.Change.TITLES&&change!=AppEvents.Change.FEED_CACHE)return;if(closed)return;cancel();attempted.clear();if(validScope())sync();notifyDataSetChanged();translate();});
    }
    void attach(StreamList stream){this.stream=stream;}
    private void changeLayout(VideoLayout next){if(stream!=null)change(stream,next);else if(list!=null)change(list,next);}
    public int size(){return rows.size();}
    public Object entry(int i){return rows.get(i);}
    @Override public boolean hasStableIds(){return false;}
    public long stableId(int i){return rows.get(i).key().hashCode();}
    public String title(int i){VideoListItem r=rows.get(i);return shownTitle(r,translation(i));}
    private boolean showTranslations(VideoListItem row){return TitleRepository.enabled(host,titleScope)||manualShown.contains(row.titleId());}
    private String translation(int i){VideoListItem row=rows.get(i);return showTranslations(row)?translated.get(row.titleId()):null;}
    private String authorTranslation(VideoListItem row){return showTranslations(row)?TitleRepository.authorTranslation(row,translated):null;}
    protected void bindToggle(int i,TextView link){if(followedChannelPicker){link.setVisibility(android.view.View.GONE);link.setOnClickListener(null);return;}VideoListItem row=rows.get(i);String key=row.titleId();titleAction(link,row.key(),row.title(),translation(i),row.originalAuthor(),authorTranslation(row),TitleRepository.cardNeeds(row),requested.contains(key),()->{manualShown.add(key);if(TitleRepository.cardMissing(row,translated)){requested.add(key);attempted.remove(key);}notifyDataSetChanged();translate();});}
    int subtitleState(int i){if(followedChannelPicker)return 0;return SubtitleStatus.state(accountScope.get(),rows.get(i));}
    public String detail(int i){VideoListItem row=rows.get(i);return shownMetadata(row.key(),row.detail(),row.originalAuthor(),authorTranslation(row));}
    boolean accountAvatar(){return followedChannelPicker;}
    boolean hasCoverSlot(int i){return followedChannelPicker||!rows.get(i).url().isEmpty();}
    public void cover(int i,ImageView target){String url=rows.get(i).cover();if(active&&validScope()){if(rows.get(i).webCover())CoverLoader.bindWeb(target,url,FeedCache.epoch());else CoverLoader.bind(target,url,FeedCache.epoch());}else{target.setTag(null);target.setImageBitmap(FeedCovers.get(url));}}
    boolean validScope(){return scope.equals(accountScope.get());}
    @Override protected boolean optionsAllowed(int index){return active&&!closed&&validScope()&&super.optionsAllowed(index);}
    PlayerIconButton chooser(String text){return VideoRows.chooser(host,text,()->layout,next->{if(!accounts&&!closed){VideoRows.save(host,preference,next);changeLayout(next);}});}
    PlayerIconButton autoTranslate(){return VideoRows.autoTranslate(host,titleScope,()->{});}
    void accounts(boolean value){accounts=value;changeLayout(value?VideoLayout.LIST:VideoRows.preference(host,preference));}
    void active(boolean value){
        if(closed)return;
        boolean changed=active!=value;active=value;
        if(!value){cancel();watchGeneration++;watchRevision=-1;AppEvents.forget(watchEvents);watchEvents=null;return;}
        sync();if(watchHistory!=null&&watchEvents==null)watchEvents=watchHistory.observe(()->host.runOnUiThread(this::readWatched));readWatched();accounts(accounts);if(changed)notifyDataSetChanged();translate();
    }
    private void sync(){
        String next=TitleRepository.profile(host),session=accountScope.get();long currentEpoch=FeedCache.epoch();
        if(!next.equals(profile)||!session.equals(scope)||epoch!=currentEpoch){cancel();translated.clear();attempted.clear();manualShown.clear();requested.clear();profile=next;scope=session;epoch=currentEpoch;}
    }
    void reset(){cancel();translated.clear();attempted.clear();manualShown.clear();requested.clear();notifyDataSetChanged();}
    void rowsChanged(){Set<String> keys=new HashSet<>();for(VideoListItem row:rows)keys.add(row.titleId());requested.retainAll(keys);manualShown.retainAll(keys);notifyDataSetChanged();translate();}
    private void cancel(){if(job!=null){job.cancel();job=null;}}
    private void translate(){
        if(followedChannelPicker||closed||!active||!validScope()||job!=null||(!TitleRepository.enabled(host,titleScope)&&requested.isEmpty()))return;
        List<VideoListItem> pending=new ArrayList<>();
        boolean manual=!requested.isEmpty();
        for(VideoListItem row:rows)if(TitleRepository.cardMissing(row,translated)&&(manual?requested.contains(row.titleId()):!attempted.contains(row.titleId())))pending.add(row);
        if(pending.isEmpty()){if(manual){requested.clear();notifyDataSetChanged();translate();}return;}
        final var work=TitleRepository.cardWork(pending,translated);
        final TitleRepository.Job task=new TitleRepository.Job(manual,titleScope);job=task;
        new Thread(()->task.run(host.getApplicationContext(),work,new TitleRepository.Result(){
            public void batch(Map<String,String> values){host.runOnUiThread(()->{if(!closed&&active&&job==task&&validScope()){translated.putAll(values);notifyDataSetChanged();}});}
            public void done(String error){host.runOnUiThread(()->{if(closed||!active||job!=task||!validScope())return;job=null;for(VideoListItem row:pending){attempted.add(row.titleId());requested.remove(row.titleId());}notifyDataSetChanged();if(error.isEmpty()||!requested.isEmpty())translate();});}
        }),"platform-titles").start();
    }
    public void close(){closed=true;watchGeneration++;AppEvents.forget(watchEvents);watchEvents=null;watched.clear();cancel();AppEvents.forget(events);translated.clear();attempted.clear();manualShown.clear();requested.clear();}
}
