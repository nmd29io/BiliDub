package io.nmd29.wvttsbridge;

import android.app.*;
import com.google.android.material.tabs.TabLayout;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import okhttp3.*;

/** Native list with recycled rows, cancellable JSON requests and a small cookie-free cover cache. */
final class FeedPanel {
    private final Activity a;
    final LinearLayout view;
    private final TabLayout tabs;
    private final TextView status,titleStatus;
    private final ProgressBar progress;
    private final Switch translateTitles;
    private final Map<String,String> translatedTitles=new HashMap<>();
    private TitleRepository.Job titleJob;
    private final AutoCloseable titleEvents;
    private int titleGeneration;
    private final EditText search;
    private final Button more, refresh, submit;
    private final ListView list;
    private final androidx.swiperefreshlayout.widget.SwipeRefreshLayout pullRefresh;
    private final SwipePager pager;
    private View preview;private BiliFeed.Mode previewMode;private float swipeOffset;private android.animation.ValueAnimator swipeMotion;
    private static final BiliFeed.Mode[] SWIPE_MODES={BiliFeed.Mode.RECOMMEND,BiliFeed.Mode.POPULAR};
    private BiliFeed.Mode previousMode=BiliFeed.Mode.RECOMMEND;
    void openSearch(){if(mode!=BiliFeed.Mode.SEARCH){previousMode=mode;nav().edit().putString(cacheScope+"-previous",mode.name()).apply();select(BiliFeed.Mode.SEARCH);}search.requestFocus();search.post(()->((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(search,InputMethodManager.SHOW_IMPLICIT));}
    boolean back(){if(mode!=BiliFeed.Mode.SEARCH)return false;((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);search.clearFocus();select(previousMode);return true;}
    void inset(int px){if(list.getPaddingBottom()!=px){list.setClipToPadding(false);list.setPadding(0,0,0,px);}}
    private final ArrayList<BiliFeed.Item> items=new ArrayList<>();
    private final HashSet<String> ids=new HashSet<>();
    private final VideoRows adapter;
    private final SubtitleFeedChecks subtitleChecks;
    private final Handler ui=new Handler(Looper.getMainLooper());

    private BiliSource job;
    private BiliFeed.Mode mode=BiliFeed.Mode.RECOMMEND;
    private String query="",cursor="";
    private int page=0,generation=0;
    private volatile boolean closed;
    private boolean hasMore=true,loading,retryReset;
    private final String cacheScope;private final long cacheEpoch;
    private String cacheKey="",titleProfile="";private long updated;
    private boolean suspended,syncingPreference;
    private FeedCache.Snapshot lastSaved;
    private boolean followingOnly;
    static FeedPanel following(Activity a,Consumer<String> open){
        FeedPanel panel=new FeedPanel(a,open);
        panel.followingOnly=true;
        panel.selectSaved(BiliFeed.Mode.FOLLOWING);
        return panel;
    }
    static FeedPanel embed(Activity a,Consumer<String> open){
        FeedPanel f=new FeedPanel(a,open);
        f.select(f.savedMode());return f;
    }
    private int dp(int v){return Math.round(a.getResources().getDisplayMetrics().density*v);}
    private Button button(String title,Runnable click){Button b=new Button(a);b.setAllCaps(false);b.setText(title);b.setTextSize(14);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(5),0,dp(5),0);b.setOnClickListener(v->click.run());return b;}
    private FeedPanel(Activity a,Consumer<String> open){
        this.a=a;this.cacheScope=FeedCache.scope(a);try{BiliFeed.Mode m=BiliFeed.Mode.valueOf(nav().getString(cacheScope+"-previous","RECOMMEND"));if(m!=BiliFeed.Mode.SEARCH&&m!=BiliFeed.Mode.RELATED&&m!=BiliFeed.Mode.FOLLOWING)previousMode=m;}catch(IllegalArgumentException ignored){}this.cacheEpoch=FeedCache.epoch();this.titleProfile=profile();
        view=new LinearLayout(a);LinearLayout root=view;root.setOrientation(1);root.setPadding(dp(12),0,dp(12),dp(4));root.setBackgroundColor(UiStyle.bg(a));
        refresh=button("Làm mới",()->{if(mode==BiliFeed.Mode.SEARCH&&query.isEmpty())return;load(true);});
        tabs=new TabLayout(UiStyle.material(a));
        tabs.setTabMode(TabLayout.MODE_FIXED);tabs.setBackgroundColor(UiStyle.bg(a));
        tabs.addTab(tabs.newTab().setText("Đề xuất"));
        tabs.addTab(tabs.newTab().setText("Thịnh hành"));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){
            public void onTabSelected(TabLayout.Tab tab){
                if(!followingOnly&&mode!=SWIPE_MODES[tab.getPosition()])select(SWIPE_MODES[tab.getPosition()]);
            }
            public void onTabUnselected(TabLayout.Tab tab){}
            public void onTabReselected(TabLayout.Tab tab){}
        });
        root.addView(tabs,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout searchRow=new LinearLayout(a);searchRow.setGravity(Gravity.CENTER_VERTICAL);
        search=new EditText(a);UiStyle.field(search);search.setSingleLine(true);search.setTextSize(15);search.setHint("Tìm video Bilibili");search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        Button backSearch=button("‹",()->back());backSearch.setContentDescription("Quay lại khám phá");searchRow.addView(backSearch,new LinearLayout.LayoutParams(dp(44),dp(44)));searchRow.addView(search,new LinearLayout.LayoutParams(0,-2,1));submit=button("Tìm",this::search);searchRow.addView(submit);root.addView(searchRow);
        search.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEARCH){search();return true;}return false;});
        LinearLayout titleBar=new LinearLayout(a);titleBar.setGravity(Gravity.CENTER_VERTICAL);
        translateTitles=new Switch(a);translateTitles.setText("Dịch tiêu đề");translateTitles.setTextSize(14);translateTitles.setChecked(TitleRepository.enabled(a));titleBar.addView(translateTitles,new LinearLayout.LayoutParams(-2,dp(44)));
        titleStatus=new TextView(a);titleStatus.setTextSize(12);titleStatus.setPadding(dp(10),0,0,0);titleBar.addView(titleStatus,new LinearLayout.LayoutParams(0,-2,1));root.addView(titleBar);
        translateTitles.setOnCheckedChangeListener((v,checked)->{if(syncingPreference)return;TitleRepository.setEnabled(a,checked);});
        status=new TextView(a);status.setTextSize(13);status.setPadding(dp(5),dp(6),dp(5),dp(6));root.addView(status);
        progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);progress.setVisibility(View.GONE);
        root.addView(progress,new LinearLayout.LayoutParams(-1,dp(4)));
        java.util.function.IntConsumer openItem=pos->{if(pos<0||pos>=items.size())return;String url=items.get(pos).url();remember();ui.post(()->{if(a.isFinishing()||a.isDestroyed())return;try{open.accept(url);}catch(RuntimeException|LinkageError err){BridgeLog.add("Mở từ Khám phá · "+err.getClass().getSimpleName());Toast.makeText(a,"Không mở được video · "+err.getClass().getSimpleName(),Toast.LENGTH_LONG).show();}});};
        java.util.function.IntConsumer longItem=i->{if(i<0||i>=items.size())return;String url=items.get(i).url();new AlertDialog.Builder(a).setItems(new String[]{"Sao chép link","Chia sẻ"},(d,n)->{if(n==0){((ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Bilibili",url));Toast.makeText(a,"Đã sao chép link",Toast.LENGTH_SHORT).show();}else a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,url),"Chia sẻ video"));}).show();};
        adapter=rows(items,translatedTitles,VideoRows.preference(a,VideoRows.EXPLORE),false,openItem,longItem);
        list=new ListView(a);list.setNestedScrollingEnabled(true);list.setDividerHeight(dp(1));list.setAdapter(adapter);
        list.setOnItemClickListener((parent,v,pos,id)->adapter.activate(pos,false));
        list.setOnItemLongClickListener((parent,v,pos,id)->adapter.activate(pos,true));
        titleBar.addView(VideoRows.chooser(a,"Khám phá",()->adapter.layout,this::changeLayout),new LinearLayout.LayoutParams(dp(44),dp(44)));
        pullRefresh=new androidx.swiperefreshlayout.widget.SwipeRefreshLayout(a);
        pullRefresh.addView(list,new FrameLayout.LayoutParams(-1,-1));
        pullRefresh.setColorSchemeColors(UiStyle.accent(a));
        pullRefresh.setProgressBackgroundColorSchemeColor(UiStyle.surface(a));
        pullRefresh.setOnChildScrollUpCallback((parent,child)->list.canScrollVertically(-1)||!canRefresh());
        pullRefresh.setOnRefreshListener(this::gestureRefresh);
        pager=new SwipePager(a,new SwipePager.Host(){
            public boolean canStart(int direction,float x,float y){return !closed&&!suspended&&neighbor(direction)!=null;}
            public boolean busy(){return swipeMotion!=null;}
            public void drag(float dx){dragFeed(dx);}
            public void release(float speed,boolean cancelled){releaseFeed(speed,cancelled);}
        });
        pager.addView(pullRefresh,new FrameLayout.LayoutParams(-1,-1));root.addView(pager,new LinearLayout.LayoutParams(-1,0,1));
        more=button("Tải thêm",()->load(retryReset));list.addFooterView(more,null,false);
        subtitleChecks=new SubtitleFeedChecks(a,()->adapter.refreshSubtitleBadges(list));
        list.setOnScrollListener(new AbsListView.OnScrollListener(){
            int state;public void onScrollStateChanged(AbsListView v,int value){state=value;checkVisibleSubtitles();}
            public void onScroll(AbsListView v,int first,int visible,int total){
                checkVisibleSubtitles();
                if(state!=SCROLL_STATE_IDLE&&visible>0&&first+visible>=total-4&&page>0&&hasMore&&!loading&&!retryReset&&!suspended&&preview==null)
                    ui.post(()->{if(!closed&&!suspended&&!loading&&!retryReset&&hasMore&&preview==null&&state!=SCROLL_STATE_IDLE)load(false);});
            }
        });
        titleEvents=AppEvents.observe(change->{if(change==AppEvents.Change.TITLES&&!closed&&!suspended&&validScope())refreshTitles();});

    }
    private void checkVisibleSubtitles(){
        if(closed||suspended||preview!=null||!validScope())return;
        int from=adapter.layout.item(Math.max(0,list.getFirstVisiblePosition()-list.getHeaderViewsCount()));
        int to=adapter.layout.item(Math.max(0,list.getLastVisiblePosition()-list.getHeaderViewsCount()+1));
        if(to<=from||from>=items.size())return;
        subtitleChecks.visible(new ArrayList<>(items.subList(from,Math.min(Math.min(to,from+12),items.size()))));
    }
    private int modeIndex(){for(int i=0;i<SWIPE_MODES.length;i++)if(mode==SWIPE_MODES[i])return i;return 0;}
    private void rail(float dx){float pos=Math.max(0,Math.min(1,modeIndex()-dx/Math.max(1,pager.getWidth())));
        tabs.setScrollPosition((int)pos,pos-(int)pos,true);}
    private BiliFeed.Mode neighbor(int direction){
        if(direction==0)return null;for(int i=0;i<SWIPE_MODES.length;i++)if(mode==SWIPE_MODES[i]){
            int next=i+direction;return next>=0&&next<SWIPE_MODES.length?SWIPE_MODES[next]:null;
        }return null;
    }
    boolean handlesSwipe(int direction,float x,float y){
        int[] loc=new int[2];pager.getLocationOnScreen(loc);
        return neighbor(direction)!=null&&x>=loc[0]&&x<loc[0]+pager.getWidth()&&y>=loc[1]&&y<loc[1]+pager.getHeight();
    }
    private View cachedPreview(BiliFeed.Mode target){
        FeedCache.Snapshot hit=FeedCache.memory(FeedCache.key(cacheScope,target,""));
        if(hit==null){TextView empty=new TextView(a);empty.setGravity(Gravity.CENTER);empty.setText("Chưa có danh sách đã lưu");empty.setBackgroundColor(UiStyle.bg(a));return empty;}
        ListView cached=new ListView(a);cached.setBackgroundColor(UiStyle.bg(a));cached.setDividerHeight(dp(1));
        cached.setPadding(0,0,0,list.getPaddingBottom());cached.setClipToPadding(false);
        VideoRows cachedRows=rows(hit.items,translateTitles.isChecked()&&titleProfile.equals(hit.titleProfile)?hit.titles:Collections.emptyMap(),adapter.layout,true,null,null);
        cached.setAdapter(cachedRows);
        if(!hit.items.isEmpty())cachedRows.restore(cached,hit.first,hit.top);
        return cached;
    }
    private void dragFeed(float dx){
        int direction=PageSwipePolicy.direction(dx);BiliFeed.Mode target=neighbor(direction);
        if(target==null){clearPreview();swipeOffset=0;rail(0);pullRefresh.setTranslationX(0);return;}
        if(previewMode!=target){clearPreview();previewMode=target;preview=cachedPreview(target);preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);pager.addView(preview,new FrameLayout.LayoutParams(-1,-1));}
        swipeOffset=dx;rail(dx);pullRefresh.setTranslationX(dx);preview.setTranslationX(dx+direction*pager.getWidth());
    }
    private void releaseFeed(float speed,boolean cancelled){
        final BiliFeed.Mode target=previewMode;final float from=swipeOffset;
        boolean commit=!cancelled&&target!=null&&SwipePager.commit(pager,from,speed);
        float to=commit?Math.signum(from)*pager.getWidth():0;
        if(target==null||!NativeMotion.enabled()){finishFeedSwipe(commit?target:null);return;}
        swipeMotion=SwipePager.settle(from,to,dx->{rail(dx);pullRefresh.setTranslationX(dx);if(preview!=null)preview.setTranslationX(dx+PageSwipePolicy.direction(from)*pager.getWidth());},()->{swipeMotion=null;finishFeedSwipe(commit?target:null);});swipeMotion.start();
    }
    private void clearPreview(){if(preview!=null)pager.removeView(preview);preview=null;previewMode=null;}
    private void finishFeedSwipe(BiliFeed.Mode target){
        clearPreview();swipeOffset=0;NativeMotion.reset(pullRefresh);rail(0);
        if(target!=null){remember();selectSaved(target);rail(0);}
    }
    private void cancelFeedSwipe(){if(swipeMotion!=null){swipeMotion.cancel();swipeMotion=null;}finishFeedSwipe(null);}
    private android.content.SharedPreferences nav(){return a.getSharedPreferences("feed_nav",0);}
    private BiliFeed.Mode savedMode(){
        if(followingOnly)return BiliFeed.Mode.FOLLOWING;
        try{BiliFeed.Mode m=BiliFeed.Mode.valueOf(nav().getString(cacheScope+"-mode","RECOMMEND"));return m==BiliFeed.Mode.RELATED||m==BiliFeed.Mode.FOLLOWING?BiliFeed.Mode.RECOMMEND:m;}catch(Exception e){return BiliFeed.Mode.RECOMMEND;}
    }
    private String profile(){return TitleRepository.profile(a);}
    private void refreshTitles(){
        cancelTitles();String current=profile();if(!Objects.equals(current,titleProfile))translatedTitles.clear();titleProfile=current;
        syncingPreference=true;translateTitles.setChecked(TitleRepository.enabled(a));syncingPreference=false;titleStatus.setText("");adapter.notifyDataSetChanged();translateVisible();
    }
    boolean validScope(){return cacheEpoch==FeedCache.epoch()&&cacheScope.equals(FeedCache.scope(a));}
    private boolean staleFollowing(long at){return mode==BiliFeed.Mode.FOLLOWING&&at<FeedCache.followingChangedAt(a,cacheScope);}
    private void remember(){
        if(suspended||page<1||cacheKey.isEmpty()||updated<=0||!validScope()||staleFollowing(updated))return;
        View child=list.getChildAt(0);int first=child==null&&lastSaved!=null?lastSaved.first:adapter.firstItem(list),top=child==null?(lastSaved==null?0:lastSaved.top):child.getTop();
        lastSaved=new FeedCache.Snapshot(items,cursor,page,hasMore,first,top,updated,translatedTitles,titleProfile,status.getText().toString());
        FeedCache.save(a,cacheKey,lastSaved,cacheEpoch);
    }
    private void select(BiliFeed.Mode target){
        cancelFeedSwipe();if(target==mode&&!cacheKey.isEmpty())return;int direction=Integer.signum(target.ordinal()-mode.ordinal());boolean changed=target!=mode;
        remember();selectSaved(target);if(changed)NativeMotion.enter(pullRefresh,direction,200);
    }
    private void selectSaved(BiliFeed.Mode target){
        mode=target;
        tabs.setVisibility(followingOnly||target==BiliFeed.Mode.SEARCH?View.GONE:View.VISIBLE);
        query=target==BiliFeed.Mode.SEARCH?nav().getString(cacheScope+"-search",""):"";
        if(target==BiliFeed.Mode.SEARCH)search.setText(query);
        ((View)search.getParent()).setVisibility(target==BiliFeed.Mode.SEARCH?View.VISIBLE:View.GONE);
        if(tabs.getVisibility()==View.VISIBLE)tabs.selectTab(tabs.getTabAt(modeIndex()));
        activate();
    }
    private void search(){
        String word=search.getText().toString().trim();if(word.isEmpty()){status.setText("Nhập từ khóa");return;}
        remember();query=word;((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);search.clearFocus();activate();
    }
    private void activate(){
        subtitleChecks.suspend();cancel();cancelTitles();lastSaved=null;titleProfile=profile();translatedTitles.clear();titleStatus.setText("");items.clear();ids.clear();adapter.notifyDataSetChanged();
        page=0;cursor="";updated=0;hasMore=true;retryReset=false;
        cacheKey=FeedCache.key(cacheScope,mode,query);
        android.content.SharedPreferences.Editor edit=nav().edit();if(!followingOnly)edit.putString(cacheScope+"-mode",mode.name());
        if(mode==BiliFeed.Mode.SEARCH)edit.putString(cacheScope+"-search",query);edit.apply();
        if(mode==BiliFeed.Mode.SEARCH&&query.isEmpty()){hasMore=false;status.setText("Nhập từ khóa để tìm video");more.setVisibility(View.GONE);refresh.setEnabled(false);return;}
        refresh.setEnabled(true);more.setVisibility(View.GONE);
        FeedCache.Snapshot hit=FeedCache.memory(cacheKey);
        if(hit!=null){restore(hit);if(staleFollowing(updated))load(true);return;}
        status.setText("Đang mở danh sách…");
        final int token=++generation;final String key=cacheKey;
        FeedCache.read(a,key,result->ui.post(()->{
            if(closed||suspended||!validScope()||token!=generation||!key.equals(cacheKey))return;
            if(result!=null){restore(result);if(staleFollowing(updated))load(true);}else load(true);
        }));
    }
    private void restore(FeedCache.Snapshot hit){
        items.clear();items.addAll(hit.items);ids.clear();for(BiliFeed.Item item:items)ids.add(item.id);
        page=hit.page;cursor=hit.cursor;hasMore=hit.more;updated=hit.updated;retryReset=false;lastSaved=hit;
        translatedTitles.clear();if(!titleProfile.isEmpty()&&titleProfile.equals(hit.titleProfile))translatedTitles.putAll(hit.titles);
        adapter.notifyDataSetChanged();
        adapter.restore(list,hit.first,hit.top);
        status.setText(!hit.presentation.isEmpty()?hit.presentation:(items.isEmpty()?"Không có video phù hợp":items.size()+" video")+" · Cache"+(hit.stale(System.currentTimeMillis())?" · Làm mới để cập nhật":""));
        more.setText("Tải thêm");more.setVisibility(hasMore?View.VISIBLE:View.GONE);more.setEnabled(hasMore);
        translateVisible();list.post(this::checkVisibleSubtitles);
    }
    private boolean canRefresh(){return !closed&&!suspended&&!loading&&validScope()&&(mode!=BiliFeed.Mode.SEARCH||!query.isEmpty());}
    private void gestureRefresh(){if(canRefresh())load(true,true);else pullRefresh.setRefreshing(false);}
    private void cancel(){cancel(false);}
    private void cancel(boolean preservePull){if(!preservePull)pullRefresh.setRefreshing(false);generation++;if(job!=null){job.close();job=null;}loading=false;progress.setVisibility(View.GONE);}
    private void load(boolean reset){load(reset,false);}
    private void load(boolean reset,boolean gesture){
        if(closed||suspended||!validScope()||(!reset&&(loading||(!hasMore&&!retryReset))))return;
        if(reset){cancel(gesture);cancelTitles();retryReset=false;}
        if(mode==BiliFeed.Mode.SEARCH&&query.isEmpty())return;
        loading=true;progress.setVisibility(gesture?View.GONE:View.VISIBLE);more.setEnabled(false);refresh.setEnabled(true);
        status.setText(items.isEmpty()?"Đang tải…":reset?"Đang làm mới…":"Đang tải thêm…");
        final BiliSource source=new BiliSource(a);job=source;final int token=++generation;final int n=reset?1:page+1;
        final long followRevision=FeedCache.followingChangedAt(a,cacheScope);
        final BiliFeed.Mode m=mode;final String q=m==BiliFeed.Mode.FOLLOWING?(reset?"":cursor):query;
        new Thread(()->{
            try{
                BiliFeed.Page result=source.feed(m,q,n);ui.post(()->{
                    if(closed||suspended||!validScope()||generation!=token)return;
                    if(m==BiliFeed.Mode.FOLLOWING&&followRevision!=FeedCache.followingChangedAt(a,cacheScope)){job=null;loading=false;progress.setVisibility(View.GONE);load(true);return;}
                    job=null;loading=false;progress.setVisibility(View.GONE);pullRefresh.setRefreshing(false);retryReset=false;
                    if(reset){items.clear();ids.clear();translatedTitles.clear();titleStatus.setText("");}
                    page=n;int added=0;
                    for(BiliFeed.Item item:result.items)if(ids.add(item.id)&&items.size()<300){items.add(item);added++;}
                    hasMore=result.more&&items.size()<300&&(m!=BiliFeed.Mode.FOLLOWING||!result.cursor.equals(q));cursor=result.cursor;updated=System.currentTimeMillis();
                    adapter.notifyDataSetChanged();if(reset){list.setSelection(0);FeedCache.save(a,cacheKey,new FeedCache.Snapshot(items,cursor,page,hasMore,0,0,updated),cacheEpoch);}else remember();
                    status.setText(items.isEmpty()?"Không có video phù hợp":(mode==BiliFeed.Mode.FOLLOWING?"Đang theo dõi · ":mode==BiliFeed.Mode.RECOMMEND?(BiliAccountStore.exists(a)?"Theo phiên Bilibili":"Đề xuất khách")+" · ":"")+items.size()+" video"+(added==0&&n>1?" · Chưa có video mới":""));
                    more.setText("Tải thêm");more.setVisibility(hasMore?View.VISIBLE:View.GONE);more.setEnabled(hasMore);translateVisible();list.post(this::checkVisibleSubtitles);
                });
            }catch(Exception e){ui.post(()->{if(closed||suspended||!validScope()||generation!=token)return;job=null;loading=false;progress.setVisibility(View.GONE);pullRefresh.setRefreshing(false);retryReset=reset;String msg=e.getMessage();
                if(msg==null)msg=e.getClass().getSimpleName();msg=msg.replaceAll("https?://\\S+","[URL]");
                status.setText((items.isEmpty()?"Không tải được":"Đang giữ cache · lỗi cập nhật")+" · "+msg.substring(0,Math.min(msg.length(),150)));
                more.setText("Thử lại");more.setVisibility(View.VISIBLE);more.setEnabled(true);translateVisible();});}
            finally{source.close();}
        },"bili-feed").start();
    }
    private void cancelTitles(){titleGeneration++;TitleRepository.Job job=titleJob;titleJob=null;if(job!=null)job.cancel();}
    private void translateVisible(){
        if(closed||suspended||!validScope()||!translateTitles.isChecked()||titleJob!=null)return;
        List<BiliFeed.Item> pending=new ArrayList<>();for(BiliFeed.Item item:items)if(TitleRepository.needsTranslation(item.title)&&!translatedTitles.containsKey(item.id))pending.add(item);
        if(pending.isEmpty()){titleStatus.setText("");return;}
        titleStatus.setText("Đang dịch…");final TitleRepository.Job job=new TitleRepository.Job();titleJob=job;final int token=++titleGeneration;
        new Thread(()->job.run(a.getApplicationContext(),pending,new TitleRepository.Result(){
            public void batch(Map<String,String> values){ui.post(()->{if(closed||suspended||!validScope()||titleGeneration!=token)return;translatedTitles.putAll(values);adapter.notifyDataSetChanged();});}
            public void done(String error){ui.post(()->{if(closed||suspended||!validScope()||titleGeneration!=token)return;titleJob=null;titleStatus.setText(error.isEmpty()?"Đã dịch":error);if(error.isEmpty()&&items.size()>pending.size()) {boolean extra=false;Set<String> attempted=new HashSet<>();for(BiliFeed.Item v:pending)attempted.add(v.id);for(BiliFeed.Item v:items)if(TitleRepository.needsTranslation(v.title)&&!translatedTitles.containsKey(v.id)&&!attempted.contains(v.id)){extra=true;break;}if(extra)translateVisible();}});}
        }),"bili-feed-titles").start();
    }
    void suspend(){
        if(closed||suspended)return;
        cancelFeedSwipe();
        if(loading&&page>0){status.setText(items.size()+" video");more.setEnabled(hasMore);}
        remember();suspended=true;subtitleChecks.suspend();cancel();cancelTitles();
    }
    void resume(){
        if(closed||!suspended||!validScope())return;
        suspended=false;
        boolean enabled=TitleRepository.enabled(a),changed=translateTitles.isChecked()!=enabled;
        syncingPreference=true;translateTitles.setChecked(enabled);syncingPreference=false;
        String profile=profile();boolean profileChanged=!profile.equals(titleProfile);titleProfile=profile;
        if(profileChanged)translatedTitles.clear();
        BiliFeed.Mode target=savedMode();String q=target==BiliFeed.Mode.SEARCH?nav().getString(cacheScope+"-search",""):"";
        if(mode!=target||!query.equals(q)){selectSaved(target);return;}
        if(staleFollowing(updated)){load(true);return;}
        FeedCache.Snapshot hit=FeedCache.memory(cacheKey);
        if(hit!=null&&hit!=lastSaved){
            if(sameRows(hit)&&titleProfile.equals(hit.titleProfile)&&translatedTitles.equals(hit.titles)){
                View child=list.getChildAt(0);int top=child==null?0:child.getTop();
                if(adapter.layout.row(adapter.firstItem(list))!=adapter.layout.row(hit.first)||top!=hit.top)adapter.restore(list,hit.first,hit.top);
                lastSaved=hit;
            }else{restore(hit);return;}
        }
        if(page==0){activate();return;}
        if(changed||profileChanged)adapter.notifyDataSetChanged();
        if(enabled)translateVisible();else titleStatus.setText("");list.post(this::checkVisibleSubtitles);
    }
    private boolean sameRows(FeedCache.Snapshot hit){
        if(page!=hit.page||updated!=hit.updated||hasMore!=hit.more||!cursor.equals(hit.cursor)||items.size()!=hit.items.size())return false;
        for(int i=0;i<items.size();i++){BiliFeed.Item a=items.get(i),b=hit.items.get(i);
            if(!a.id.equals(b.id)||!a.title.equals(b.title)||!a.author.equals(b.author)||!a.cover.equals(b.cover)||a.views!=b.views||!a.duration.equals(b.duration))return false;}
        return true;
    }
    void close(){if(closed)return;suspend();closed=true;AppEvents.forget(titleEvents);}
    private void image(String url,ImageView target){if(!closed)CoverLoader.bind(target,url,cacheEpoch);}
    private void changeLayout(VideoLayout next){
        if(closed||next==adapter.layout)return;
        cancelFeedSwipe();VideoRows.save(a,VideoRows.EXPLORE,next);adapter.change(list,next);
    }
    private VideoRows rows(List<BiliFeed.Item> data,Map<String,String> titles,VideoLayout layout,boolean cachedOnly,java.util.function.IntConsumer click,java.util.function.IntConsumer longClick){
        return new VideoRows(a,layout,144,81,3,15,false,click,longClick){
            int size(){return data.size();}
            Object entry(int i){return data.get(i);}
            long stableId(int i){return data.get(i).id.hashCode();}
            String translation(int i){return translateTitles.isChecked()?titles.get(data.get(i).id):null;}
            void bindToggle(int i,TextView link){titleAction(link,data.get(i),translation(i));}
            String title(int i){return shownTitle(data.get(i),translation(i));}
            String detail(int i){return data.get(i).detail();}
            int subtitleState(int i){return SubtitleStatus.state(cacheScope,data.get(i));}
            void cover(int i,ImageView cover){String url=data.get(i).cover;if(cachedOnly)cover.setImageBitmap(FeedCovers.get(BiliFeed.cover(url)));else image(url,cover);}
        };
    }
}
