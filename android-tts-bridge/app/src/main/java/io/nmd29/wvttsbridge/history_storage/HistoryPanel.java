package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.shell.NativeMotion;
import io.nmd29.wvttsbridge.catalog.StreamList;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.player_ui.VideoLayout;
import io.nmd29.wvttsbridge.playback.VideoOpenRequest;
import io.nmd29.wvttsbridge.catalog.VideoRows;

import android.app.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import java.util.function.Consumer;

/** History UI subscribes only while visible. Title translation is the same repository as Explore. */
public final class HistoryPanel implements AutoCloseable {
    public final LinearLayout view;
    private final Activity host;
    private final boolean x;
    private final HistoryAccess history;
    private String platformSession="";
    private final Consumer<VideoOpenRequest> open;
    private final EditText search;
    private int bottom;
    private boolean localOnly,pulling,refreshingLocal;
    private final androidx.swiperefreshlayout.widget.SwipeRefreshLayout pullRefresh;
    private String shownScope="";
    private long lastPull;
    private final TextView notice;
    private final StreamList list;
    private final ArrayList<WatchEntry> all=new ArrayList<>(), visible=new ArrayList<>();
    private final Map<String,String> titles=new HashMap<>();
    private final Set<String> attempted=new HashSet<>(),manualShown=new HashSet<>(),requested=new LinkedHashSet<>();
    private final Map<String,List<WatchEntry>> rowsByScope=new HashMap<>();
    private final Map<String,Long> revisionByScope=new HashMap<>();
    private final Map<String,Map<String,String>> titlesByScope=new HashMap<>();
    private final Map<String,Set<String>> attemptedByScope=new HashMap<>();
    private final Map<String,int[]> scrollByScope=new HashMap<>();
    private final VideoRows adapter;
    private TitleRepository.Job job;
    private AutoCloseable events;
    private boolean active,closed;
    private int readGeneration;
    private String profile="";private long epoch=-1;
    private AutoCloseable historyEvents;
    private void historyChanged(){if(active&&!closed)host.runOnUiThread(()->{if(active&&!closed)reload();});}
    public HistoryPanel(Activity a,Consumer<VideoOpenRequest> open,boolean x){
        host=a;this.x=x;this.open=open;history=new StoreHistoryAccess(a,x);view=new LinearLayout(a);UiStyle.retainPalette(view);view.setOrientation(1);
        view.setPadding(0,0,0,0);
        LinearLayout bar=new LinearLayout(a);
        search=UiStyle.input(a);UiStyle.field(search);search.setSingleLine(true);search.setHint("Tìm video đã xem");
        UiStyle.searchToggle(a,bar,search);
        io.nmd29.wvttsbridge.player_ui.PlayerIconButton menu=new io.nmd29.wvttsbridge.player_ui.PlayerIconButton(a,io.nmd29.wvttsbridge.player_ui.PlayerIconButton.MORE,"Tùy chọn lịch sử");menu.setMinWidth(0);menu.setMinHeight(0);menu.setTextColor(UiStyle.accent(a));menu.setBackground(UiStyle.ripple(a,android.graphics.Color.TRANSPARENT,12));bar.setGravity(Gravity.CENTER_VERTICAL);

        menu.setOnClickListener(this::options);
        bar.addView(menu,new LinearLayout.LayoutParams(UiStyle.dp(a,44),UiStyle.dp(a,48)));view.addView(bar);
        notice=UiStyle.textView(a);notice.setTextSize(13);view.addView(notice);
        pullRefresh=UiStyle.refreshLayout(a);
        view.addView(pullRefresh,new LinearLayout.LayoutParams(-1,0,1));
        java.util.function.IntConsumer openItem=i->{if(i<0||i>=visible.size())return;WatchEntry e=visible.get(i);open.accept(VideoOpenRequest.resume(e.url,e.position));};
        adapter=rows(visible,titles,VideoRows.preference(a,VideoRows.HISTORY),false,openItem,null);
        bar.addView(VideoRows.autoTranslate(a,titleScope(),()->{cancel();attempted.clear();render();translate();}),new LinearLayout.LayoutParams(UiStyle.dp(a,44),UiStyle.dp(a,48)));
        bar.addView(VideoRows.chooser(a,"Lịch sử",()->adapter.layout,this::changeLayout),new LinearLayout.LayoutParams(UiStyle.dp(a,44),UiStyle.dp(a,48)));bar.removeView(menu);bar.addView(menu,new LinearLayout.LayoutParams(UiStyle.dp(a,44),UiStyle.dp(a,48)));
        pullRefresh.setBackgroundColor(UiStyle.bg(a));
        list=new StreamList(a,adapter,null,null);list.setClipToPadding(false);
        pullRefresh.addView(list,new FrameLayout.LayoutParams(-1,-1));
        pullRefresh.setOnChildScrollUpCallback((v,child)->list.canScrollVertically(-1)||!active||closed||pulling||refreshingLocal);
        pullRefresh.setOnRefreshListener(()->{if(active&&!closed&&!pulling&&!refreshingLocal)gestureRefresh();else pullRefresh.setRefreshing(false);});
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){render();}public void afterTextChanged(Editable e){}});
    }
    private String titleScope(){return x?"X.HISTORY":"BILIBILI.HISTORY";}
    public void scrollTop(){list.restore(0,0);}
    private void changeLayout(VideoLayout next){
        if(closed||next==adapter.layout)return;
        VideoRows.save(host,VideoRows.HISTORY,next);adapter.change(list,next);
    }
    private VideoRows rows(List<WatchEntry> data,Map<String,String> saved,VideoLayout layout,boolean cachedOnly,java.util.function.IntConsumer click,java.util.function.IntConsumer longClick){
        return new VideoRows(host,layout,144,81,3,15,false,click,longClick){
            @Override protected boolean optionsAllowed(int i){return !cachedOnly&&active&&!closed&&shownScope.equals(history.scope(localOnly))&&super.optionsAllowed(i);}
            @Override protected void extraOptions(int i,CardActions menu){
                WatchEntry e=data.get(i);String scope=shownScope;
                menu.add("Phát lại từ đầu",()->open.accept(VideoOpenRequest.restart(e.url)));
                menu.add("Xóa khỏi lịch sử",()->{if(scope.equals(shownScope)&&scope.equals(history.scope(localOnly)))history.delete(scope,e);});
            }
            public int size(){return data.size();}
            public Object entry(int i){return data.get(i);}
            public long stableId(int i){return data.get(i).url.hashCode();}
            private boolean showTranslations(WatchEntry e){return TitleRepository.enabled(host,titleScope())||!cachedOnly&&manualShown.contains(e.url);}
            private String authorTranslation(WatchEntry e){return showTranslations(e)?TitleRepository.authorTranslation(e,saved):null;}
            public String title(int i){WatchEntry e=data.get(i);return shownTitle(e.url,e.title,showTranslations(e)?saved.get(e.url):null);}
            protected void bindToggle(int i,TextView link){if(cachedOnly){link.setVisibility(View.GONE);return;}WatchEntry e=data.get(i);String value=showTranslations(e)?saved.get(e.url):null;titleAction(link,e.url,e.title,value,e.author,authorTranslation(e),TitleRepository.cardNeeds(e),requested.contains(e.url),()->{manualShown.add(e.url);if(TitleRepository.cardMissing(e,saved)){requested.add(e.url);attempted.remove(e.url);}notifyDataSetChanged();translate();});}
            public String detail(int i){WatchEntry e=data.get(i);return shownMetadata(e.url,HistoryViewModel.cardSummary(e),e.author,authorTranslation(e));}
            public void cover(int i,ImageView image){String url=data.get(i).cover;if(cachedOnly)image.setImageBitmap(FeedCovers.get(url));else CoverLoader.bind(image,url,FeedCache.epoch());}
        };
    }
    public void inset(int px){bottom=px;list.setPadding(UiStyle.dp(host,UiStyle.COMPACT_GUTTER),0,UiStyle.dp(host,UiStyle.COMPACT_GUTTER),px);}
    private boolean logged(){return history.signedIn();}
    private String session(){return history.session();}
    public void prepareScope(){
        String now=session();if(now.equals(platformSession))return;
        platformSession=now;readGeneration++;cancel();shownScope="";lastPull=0;localOnly=x||!logged();
        all.clear();visible.clear();titles.clear();attempted.clear();manualShown.clear();requested.clear();rowsByScope.clear();revisionByScope.clear();titlesByScope.clear();attemptedByScope.clear();scrollByScope.clear();
        render();
    }
    public boolean handlesSwipe(int direction,float x,float y){return false;}
    private void options(View anchor){
        PopupMenu menu=new PopupMenu(host,anchor);
        if(!localOnly&&history.canSync())menu.getMenu().add(0,1,0,pulling?"Đang đồng bộ…":"Lấy lịch sử Bilibili").setEnabled(!pulling);
        menu.getMenu().add(0,2,1,"Cài đặt lịch sử");
        menu.getMenu().add(0,3,2,"Xóa lịch sử trên máy").setEnabled(!all.isEmpty());
        menu.setOnMenuItemClickListener(item->{
            if(item.getItemId()==1)pull(true);
            else if(item.getItemId()==2)HistoryOptions.show(host);
            else {
                String scope=shownScope;
                UiDialogs.alert(host).setMessage("Xóa lịch sử "+(x?"X":"Bilibili")+" của mục này trên máy? Dữ liệu trên nền tảng không bị xóa.")
                    .setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,k)->history.clear(scope)).show();
            }
            return true;
        });menu.show();
    }
    private String display(WatchEntry entry){return TitleRepository.enabled(host,titleScope())?titles.getOrDefault(entry.url,entry.title):entry.title;}
    public void active(boolean value){
        if(closed)return;if(value)prepareScope();if(active==value)return;active=value;
        if(value){
            String current=TitleRepository.profile(host);long g=FeedCache.epoch();if(!current.equals(profile)||epoch!=g){titles.clear();attempted.clear();manualShown.clear();requested.clear();}profile=current;epoch=g;
            historyEvents=history.observe(this::historyChanged);
            events=AppEvents.observe(change->{if(change==AppEvents.Change.SUBTITLE_CACHE){if(active&&!closed)adapter.refreshSubtitleBadges(list);return;}if(change!=AppEvents.Change.TITLES&&change!=AppEvents.Change.FEED_CACHE)return;if(active&&!closed){cancel();String next=TitleRepository.profile(host);long latestEpoch=FeedCache.epoch();if(!next.equals(profile)||latestEpoch!=epoch)titles.clear();attempted.clear();manualShown.clear();requested.clear();profile=next;epoch=latestEpoch;render();translate();}});
            reload();adapter.refreshSubtitleBadges(list);if(history.canSync()&&!localOnly&&lastPull==0)pull(false);
        }else{
            pullRefresh.setRefreshing(false);refreshingLocal=false;readGeneration++;AppEvents.forget(historyEvents);historyEvents=null;AppEvents.forget(events);events=null;cancel();
        }
    }
    private void reload(){
        prepareScope();boolean logged=logged();localOnly=x||!logged;
        String scope=history.scope(localOnly);
        final int token=++readGeneration;
        if(!scope.equals(shownScope)){
            cancel();
            if(!shownScope.isEmpty()){
                titlesByScope.put(shownScope,new HashMap<>(titles));
                attemptedByScope.put(shownScope,new HashSet<>(attempted));
                scrollByScope.put(shownScope,new int[]{adapter.firstItem(list),
                    list.getChildAt(0)==null?0:list.getChildAt(0).getTop()});
            }
            shownScope=scope;all.clear();titles.clear();attempted.clear();manualShown.clear();requested.clear();
            titles.putAll(titlesByScope.getOrDefault(scope,Collections.emptyMap()));
            attempted.addAll(attemptedByScope.getOrDefault(scope,Collections.emptySet()));
            List<WatchEntry> cached=rowsByScope.get(scope);
            if(cached!=null)all.addAll(cached);
            render();
            int[] scroll=scrollByScope.get(scope);
            if(!visible.isEmpty())adapter.restore(list,scroll==null?0:scroll[0],scroll==null?0:scroll[1]);
            translate();
        }
        long revision=history.revision();
        if(!refreshingLocal&&rowsByScope.containsKey(scope)&&Objects.equals(revisionByScope.get(scope),revision))return;
        history.read(scope,(readScope,next)->{
            host.runOnUiThread(()->{
                if(!active||closed||token!=readGeneration||!readScope.equals(shownScope)||!platformSession.equals(session()))return;
                rowsByScope.put(scope,new ArrayList<>(next));
                revisionByScope.put(scope,revision);
                applyRows(next);
                if(refreshingLocal){refreshingLocal=false;pullRefresh.setRefreshing(false);}
            });
        },error->host.runOnUiThread(()->{if(active&&!closed&&token==readGeneration){refreshingLocal=false;pullRefresh.setRefreshing(false);BridgeLog.add("Lịch sử · "+error.getClass().getSimpleName());}}));
    }
    private void applyRows(List<WatchEntry> next){
        Map<String,WatchEntry> previous=new HashMap<>();for(WatchEntry e:all)previous.put(e.url,e);
        if(!all.isEmpty()&&HistoryViewModel.sameStructure(all,next)){
            int offset=0;boolean badgeIdentityChanged=false,authorChanged=false;
            for(int i=0;i<all.size();i++){
                WatchEntry old=all.get(i),updated=next.get(i);
                if(!old.author.equals(updated.author)){attempted.remove(updated.url);authorChanged=true;}
                if(offset>=visible.size()||visible.get(offset)!=old)continue;
                visible.set(offset,updated);
                if(!old.cid.equals(updated.cid)||!old.aid.equals(updated.aid))badgeIdentityChanged=true;
                if(old.position!=updated.position||old.at!=updated.at||old.duration!=updated.duration||!old.publication().equals(updated.publication()))adapter.updateDetail(list,offset,adapter.detail(offset));
                offset++;
            }
            all.clear();all.addAll(next);if(authorChanged)adapter.notifyDataSetChanged();if(badgeIdentityChanged)adapter.refreshSubtitleBadges(list);translate();return;
        }
        all.clear();all.addAll(next);
        Set<String> keys=new HashSet<>(),translationKeys=new HashSet<>();
        for(WatchEntry e:all){
            WatchEntry old=previous.get(e.url);
            if(old!=null&&!old.title.equals(e.title)){titles.remove(e.url);attempted.remove(e.url);}
            if(old!=null&&!old.author.equals(e.author))attempted.remove(e.url);
            keys.add(e.url);translationKeys.add(e.url);if(e.authorEligible())translationKeys.add(e.authorTranslationId());
        }
        titles.keySet().retainAll(translationKeys);attempted.retainAll(keys);requested.retainAll(keys);
        render();translate();
    }
    private void render(){
        int first=adapter.firstItem(list);View child=list.getChildAt(0);int top=child==null?0:child.getTop();
        visible.clear();visible.addAll(HistoryViewModel.filter(all,titles,search.getText().toString()));
        notice.setText(all.isEmpty()?(x?"Chưa có video X trên máy":"Chưa có video"):visible.isEmpty()?"Không tìm thấy video":"");notice.setVisibility(notice.length()==0?View.GONE:View.VISIBLE);
        adapter.notifyDataSetChanged();if(!visible.isEmpty())adapter.restore(list,first,top);
    }
    private void gestureRefresh(){
        if(!localOnly&&history.canSync())pull(true);
        else {refreshingLocal=true;reload();}
    }
    private void pull(boolean manual){
        if(pulling||closed||!history.canSync())return;pulling=true;lastPull=System.currentTimeMillis();
        history.pull(manual,message->host.runOnUiThread(()->{if(closed)return;pulling=false;pullRefresh.setRefreshing(false);if(active){reload();Toast.makeText(host,message,Toast.LENGTH_SHORT).show();}}));
    }
    private void cancel(){if(job!=null){job.cancel();job=null;}}
    private void translate(){
        if(!active||closed||job!=null||(!TitleRepository.enabled(host,titleScope())&&requested.isEmpty()))return;
        List<WatchEntry> pending=new ArrayList<>();
        boolean manual=!requested.isEmpty();for(WatchEntry entry:all)if(TitleRepository.cardMissing(entry,titles)&&(manual?requested.contains(entry.url):!attempted.contains(entry.url)))pending.add(entry);
        if(pending.isEmpty()){if(manual){requested.clear();adapter.notifyDataSetChanged();translate();}return;}
        final var work=TitleRepository.cardWork(pending,titles);
        TitleRepository.Job t=new TitleRepository.Job(manual,titleScope());job=t;
        new Thread(()->t.run(host.getApplicationContext(),work,new TitleRepository.Result(){
            public void batch(Map<String,String> values){host.runOnUiThread(()->{if(active&&!closed&&job==t){titles.putAll(values);render();}});}
            public void done(String error){host.runOnUiThread(()->{if(active&&!closed&&job==t){job=null;for(WatchEntry e:pending){attempted.add(e.url);requested.remove(e.url);}adapter.notifyDataSetChanged();if(!error.isEmpty())BridgeLog.add("Lịch sử · "+error);translate();}});}
        }),"history-titles").start();
    }
    @Override public void close(){active(false);closed=true;}
}

