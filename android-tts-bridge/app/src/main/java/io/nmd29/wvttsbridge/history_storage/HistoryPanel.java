package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.shell.NativeMotion;
import io.nmd29.wvttsbridge.shell.NativeTabs;
import io.nmd29.wvttsbridge.player_ui.PageSwipePolicy;
import io.nmd29.wvttsbridge.catalog.StreamList;
import io.nmd29.wvttsbridge.shell.SwipePager;
import io.nmd29.wvttsbridge.shell.TabRail;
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
    private final Button account,device;
    private final TabRail tabs;
    private final SwipePager pager;
    private View preview; private float swipeOffset; private android.animation.ValueAnimator swipeMotion;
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
        host=a;this.x=x;this.open=open;history=new StoreHistoryAccess(a,x);view=new LinearLayout(a);view.setOrientation(1);
        int pad=(int)(12*a.getResources().getDisplayMetrics().density);view.setPadding(pad,0,pad,pad);
        LinearLayout bar=new LinearLayout(a);
        search=new EditText(a);UiStyle.field(search);search.setSingleLine(true);search.setHint("Tìm video đã xem");
        bar.addView(search,new LinearLayout.LayoutParams(0,-2,1));UiStyle.searchToggle(a,bar,search);
        Button menu=new Button(a);menu.setText("⋮");menu.setTextSize(23);menu.setContentDescription("Tùy chọn lịch sử");
        NativeTabs.style(menu,false);menu.setOnClickListener(this::options);
        bar.addView(menu,new LinearLayout.LayoutParams(pad*4,pad*4));view.addView(bar);
        TabRail strip=new TabRail(a);tabs=strip;
        account=new Button(a);device=new Button(a);
        account.setText(x?"Tài khoản · trên máy":"Tài khoản");device.setText("Thiết bị");
        for(Button tab:new Button[]{account,device}){
            tab.setAllCaps(false);tab.setOnClickListener(v->{if(localOnly==(v==device))scrollTop();else select(v==device);});
            strip.addView(tab,new LinearLayout.LayoutParams(0,pad*4,1));
        }
        view.addView(strip);
        notice=new TextView(a);notice.setTextSize(13);view.addView(notice);
        pullRefresh=new androidx.swiperefreshlayout.widget.SwipeRefreshLayout(a);
        pullRefresh.setColorSchemeColors(UiStyle.accent(a));
        pager=new SwipePager(a,new SwipePager.Host(){
            public boolean canStart(int direction,float x,float y){return canSwipe(direction);}
            public boolean busy(){return swipeMotion!=null;}
            public void drag(float dx){dragHistory(dx);}
            public void release(float speed,boolean cancelled){releaseHistory(speed,cancelled);}
        });
        pager.addView(pullRefresh,new FrameLayout.LayoutParams(-1,-1));view.addView(pager,new LinearLayout.LayoutParams(-1,0,1));
        java.util.function.IntConsumer openItem=i->{if(i<0||i>=visible.size())return;WatchEntry e=visible.get(i);open.accept(VideoOpenRequest.resume(e.url,e.position));};
        java.util.function.IntConsumer longItem=i->{if(i<0||i>=visible.size())return;WatchEntry e=visible.get(i);String scope=shownScope;
            new AlertDialog.Builder(a).setTitle(display(e)).setItems(new String[]{"Phát lại từ đầu","Xóa khỏi lịch sử"},(d,k)->{
                if(k==0)open.accept(VideoOpenRequest.restart(e.url));
                else history.delete(scope,e);
            }).show();};
        adapter=rows(visible,titles,VideoRows.preference(a,VideoRows.HISTORY),false,openItem,longItem);
        bar.addView(VideoRows.autoTranslate(a,titleScope(),()->{cancel();attempted.clear();render();translate();}),new LinearLayout.LayoutParams(pad*4,pad*4));
        bar.addView(VideoRows.chooser(a,"Lịch sử",()->adapter.layout,this::changeLayout),new LinearLayout.LayoutParams(pad*4,pad*4));bar.removeView(menu);bar.addView(menu,new LinearLayout.LayoutParams(pad*4,pad*4));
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
        cancelHistorySwipe();VideoRows.save(host,VideoRows.HISTORY,next);adapter.change(list,next);
    }
    private VideoRows rows(List<WatchEntry> data,Map<String,String> saved,VideoLayout layout,boolean cachedOnly,java.util.function.IntConsumer click,java.util.function.IntConsumer longClick){
        return new VideoRows(host,layout,116,68,3,15,true,click,longClick){
            public int size(){return data.size();}
            public Object entry(int i){return data.get(i);}
            public long stableId(int i){return data.get(i).url.hashCode();}
            public String title(int i){WatchEntry e=data.get(i);return shownTitle(e.url,e.title,TitleRepository.enabled(host,titleScope())||!cachedOnly&&manualShown.contains(e.url)?saved.get(e.url):null);}
            protected void bindToggle(int i,TextView link){if(cachedOnly){link.setVisibility(View.GONE);return;}WatchEntry e=data.get(i);String value=TitleRepository.enabled(host,titleScope())||manualShown.contains(e.url)?saved.get(e.url):null;titleAction(link,e.url,e.title,value,TitleRepository.needsTranslation(e),requested.contains(e.url),()->{manualShown.add(e.url);if(!saved.containsKey(e.url)){requested.add(e.url);attempted.remove(e.url);}notifyDataSetChanged();translate();});}
            public String detail(int i){return HistoryViewModel.summary(data.get(i));}
            public void cover(int i,ImageView image){String url=data.get(i).cover;if(cachedOnly)image.setImageBitmap(FeedCovers.get(url));else CoverLoader.bind(image,url,FeedCache.epoch());}
        };
    }
    public void inset(int px){bottom=px;list.setPadding(UiStyle.dp(host,UiStyle.COMPACT_GUTTER),0,UiStyle.dp(host,UiStyle.COMPACT_GUTTER),px);}
    private boolean logged(){return history.signedIn();}
    private String session(){return history.session();}
    public void prepareScope(){
        String now=session();if(now.equals(platformSession))return;
        platformSession=now;readGeneration++;cancel();cancelHistorySwipe();shownScope="";lastPull=0;localOnly=x||!logged();
        all.clear();visible.clear();titles.clear();attempted.clear();manualShown.clear();requested.clear();rowsByScope.clear();revisionByScope.clear();titlesByScope.clear();attemptedByScope.clear();scrollByScope.clear();
        render();
    }
    private boolean canSwipe(int direction){return false;}
    public boolean handlesSwipe(int direction,float x,float y){
        int[] loc=new int[2];pager.getLocationOnScreen(loc);
        return canSwipe(direction)&&x>=loc[0]&&x<loc[0]+pager.getWidth()&&y>=loc[1]&&y<loc[1]+pager.getHeight();
    }
    private View cachedPreview(){
        String scope=history.scope(!localOnly);
        Map<String,String> saved=titlesByScope.getOrDefault(scope,Collections.emptyMap());
        List<WatchEntry> rows=HistoryViewModel.filter(rowsByScope.getOrDefault(scope,Collections.emptyList()),saved,search.getText().toString());
        ListView cached=new ListView(host);cached.setBackgroundColor(UiStyle.bg(host));
        View padding=new View(host);padding.setLayoutParams(new AbsListView.LayoutParams(-1,bottom));cached.addFooterView(padding,null,false);
        VideoRows cachedRows=rows(rows,saved,adapter.layout,true,null,null);cached.setAdapter(cachedRows);
        int[] scroll=scrollByScope.get(scope);if(scroll!=null&&!rows.isEmpty())cachedRows.restore(cached,scroll[0],scroll[1]);
        return cached;
    }
    private void dragHistory(float dx){
        int direction=PageSwipePolicy.direction(dx);
        if(!canSwipe(direction)){clearHistorySwipe();return;}
        if(preview==null){preview=cachedPreview();preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);pager.addView(preview,new FrameLayout.LayoutParams(-1,-1));}
        positionHistory(dx,direction);
    }
    private void positionHistory(float dx,int direction){
        swipeOffset=dx;pullRefresh.setTranslationX(dx);
        if(preview!=null)preview.setTranslationX(dx+direction*pager.getWidth());
        tabs.position((localOnly?1:0)-dx/Math.max(1,pager.getWidth()),false);
    }
    private void releaseHistory(float speed,boolean cancelled){
        float from=swipeOffset;int direction=PageSwipePolicy.direction(from);
        boolean commit=!cancelled&&preview!=null&&SwipePager.commit(pager,from,speed);
        if(preview==null||!NativeMotion.enabled()){finishHistorySwipe(commit);return;}
        swipeMotion=SwipePager.settle(from,commit?Math.signum(from)*pager.getWidth():0,dx->positionHistory(dx,direction),()->{swipeMotion=null;finishHistorySwipe(commit);});swipeMotion.start();
    }
    private void clearHistorySwipe(){if(preview!=null){pager.removeView(preview);preview=null;}swipeOffset=0;NativeMotion.reset(pullRefresh);tabs.position(localOnly?1:0,false);}
    private void finishHistorySwipe(boolean commit){clearHistorySwipe();if(commit){select(!localOnly,false);tabs.position(localOnly?1:0,false);}}
    private void cancelHistorySwipe(){if(swipeMotion!=null){swipeMotion.cancel();swipeMotion=null;}clearHistorySwipe();}
    private void select(boolean local){
        cancelHistorySwipe();if(localOnly==local)return;
        if(!NativeMotion.enabled()||pager.getWidth()==0||!canSwipe(local?1:-1)){select(local,false);return;}
        int direction=local?1:-1;dragHistory(-direction);
        swipeMotion=SwipePager.settle(-direction,-direction*pager.getWidth(),dx->positionHistory(dx,direction),()->{swipeMotion=null;finishHistorySwipe(true);});swipeMotion.start();
    }
    private void select(boolean local,boolean animate){
        if(localOnly==local)return;
        pullRefresh.setRefreshing(false);refreshingLocal=false;localOnly=local;cancel();reload();if(animate)NativeMotion.enter(pullRefresh,local?1:-1,200);
    }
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
                new AlertDialog.Builder(host).setMessage("Xóa lịch sử "+(x?"X":"Bilibili")+" của mục này trên máy? Dữ liệu trên nền tảng không bị xóa.")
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
            reload();if(history.canSync()&&!localOnly&&lastPull==0)pull(false);
        }else{
            cancelHistorySwipe();pullRefresh.setRefreshing(false);refreshingLocal=false;readGeneration++;AppEvents.forget(historyEvents);historyEvents=null;AppEvents.forget(events);events=null;cancel();
        }
    }
    private void reload(){
        prepareScope();boolean logged=logged();localOnly=x||!logged;
        String scope=history.scope(localOnly);
        tabs.setVisibility(View.GONE);
        tabs.style(account,!localOnly);tabs.style(device,localOnly);if(preview==null)tabs.position(localOnly?1:0,true);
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
        Map<String,String> previous=new HashMap<>();for(WatchEntry e:all)previous.put(e.url,e.title);
        if(!all.isEmpty()&&HistoryViewModel.sameStructure(all,next)){
            int offset=0;
            for(int i=0;i<all.size();i++){
                WatchEntry old=all.get(i),updated=next.get(i);
                if(offset>=visible.size()||visible.get(offset)!=old)continue;
                visible.set(offset,updated);
                if(old.position!=updated.position||old.at!=updated.at||old.duration!=updated.duration)adapter.updateDetail(list,offset,HistoryViewModel.summary(updated));
                offset++;
            }
            all.clear();all.addAll(next);translate();return;
        }
        all.clear();all.addAll(next);
        for(WatchEntry e:all)if(previous.containsKey(e.url)&&!Objects.equals(previous.get(e.url),e.title)){titles.remove(e.url);attempted.remove(e.url);}
        Set<String> keys=new HashSet<>();for(WatchEntry e:all)keys.add(e.url);titles.keySet().retainAll(keys);attempted.retainAll(keys);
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
        boolean manual=!requested.isEmpty();for(WatchEntry entry:all)if(TitleRepository.needsTranslation(entry)&&!titles.containsKey(entry.url)&&(manual?requested.contains(entry.url):!attempted.contains(entry.url)))pending.add(entry);
        if(pending.isEmpty())return;
        TitleRepository.Job t=new TitleRepository.Job(manual,titleScope());job=t;
        new Thread(()->t.run(host.getApplicationContext(),pending,new TitleRepository.Result(){
            public void batch(Map<String,String> values){host.runOnUiThread(()->{if(active&&!closed&&job==t){titles.putAll(values);render();}});}
            public void done(String error){host.runOnUiThread(()->{if(active&&!closed&&job==t){job=null;for(WatchEntry e:pending){attempted.add(e.url);requested.remove(e.url);}adapter.notifyDataSetChanged();if(!error.isEmpty())BridgeLog.add("Lịch sử · "+error);translate();}});}
        }),"history-titles").start();
    }
    @Override public void close(){active(false);closed=true;}
}

