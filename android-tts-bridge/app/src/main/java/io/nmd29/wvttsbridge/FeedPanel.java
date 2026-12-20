package io.nmd29.wvttsbridge;

import android.app.*;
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
    private final LinearLayout tabs;
    private final TextView status,titleStatus;
    private final Switch translateTitles;
    private final Map<String,String> translatedTitles=new HashMap<>();
    private TitleRepository.Job titleJob;
    private final AutoCloseable titleEvents;
    private int titleGeneration;
    private final EditText search;
    private final Button more, refresh, submit;
    private final ListView list;
    private final PullRefreshLayout pullRefresh;
    private BiliFeed.Mode previousMode=BiliFeed.Mode.RECOMMEND;
    private java.util.function.Consumer<Boolean> headerVisibility=visible->{};
    void headerChanges(java.util.function.Consumer<Boolean> cb){headerVisibility=cb;}
    void openSearch(){if(mode!=BiliFeed.Mode.SEARCH){previousMode=mode;nav().edit().putString(cacheScope+"-previous",mode.name()).apply();select(BiliFeed.Mode.SEARCH);}search.requestFocus();search.post(()->((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(search,InputMethodManager.SHOW_IMPLICIT));}
    boolean back(){if(mode!=BiliFeed.Mode.SEARCH)return false;((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);search.clearFocus();select(previousMode);return true;}
    void inset(int px){if(list.getPaddingBottom()!=px){list.setClipToPadding(false);list.setPadding(0,0,0,px);}}
    private final ArrayList<BiliFeed.Item> items=new ArrayList<>();
    private final HashSet<String> ids=new HashSet<>();
    private final Adapter adapter=new Adapter();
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
    static FeedPanel embed(Activity a,Consumer<String> open){
        FeedPanel f=new FeedPanel(a,open);
        f.select(f.savedMode());return f;
    }
    private int dp(int v){return Math.round(a.getResources().getDisplayMetrics().density*v);}
    private Button button(String title,Runnable click){Button b=new Button(a);b.setAllCaps(false);b.setText(title);b.setTextSize(14);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(5),0,dp(5),0);b.setOnClickListener(v->click.run());return b;}
    private FeedPanel(Activity a,Consumer<String> open){
        this.a=a;this.cacheScope=FeedCache.scope(a);try{BiliFeed.Mode m=BiliFeed.Mode.valueOf(nav().getString(cacheScope+"-previous","RECOMMEND"));if(m!=BiliFeed.Mode.SEARCH&&m!=BiliFeed.Mode.RELATED)previousMode=m;}catch(IllegalArgumentException ignored){}this.cacheEpoch=FeedCache.epoch();this.titleProfile=profile();
        view=new LinearLayout(a);LinearLayout root=view;root.setOrientation(1);root.setPadding(dp(12),0,dp(12),dp(4));root.setBackgroundColor(UiStyle.bg(a));
        refresh=button("Làm mới",()->{if(mode==BiliFeed.Mode.SEARCH&&query.isEmpty())return;load(true);});
        HorizontalScrollView tabScroll=new HorizontalScrollView(a);tabScroll.setHorizontalScrollBarEnabled(false);tabScroll.setFillViewport(true);tabs=new LinearLayout(a);tabScroll.addView(tabs,new FrameLayout.LayoutParams(-2,-2));root.addView(tabScroll);
        addTab("Đề xuất",BiliFeed.Mode.RECOMMEND);addTab("Theo dõi",BiliFeed.Mode.FOLLOWING);addTab("Thịnh hành",BiliFeed.Mode.POPULAR);
        LinearLayout searchRow=new LinearLayout(a);searchRow.setGravity(Gravity.CENTER_VERTICAL);
        search=new EditText(a);search.setSingleLine(true);search.setTextSize(15);search.setHint("Tìm video Bilibili");search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        Button backSearch=button("‹",()->back());backSearch.setContentDescription("Quay lại khám phá");searchRow.addView(backSearch,new LinearLayout.LayoutParams(dp(44),dp(44)));searchRow.addView(search,new LinearLayout.LayoutParams(0,-2,1));submit=button("Tìm",this::search);searchRow.addView(submit);root.addView(searchRow);
        search.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEARCH){search();return true;}return false;});
        LinearLayout titleBar=new LinearLayout(a);titleBar.setGravity(Gravity.CENTER_VERTICAL);
        translateTitles=new Switch(a);translateTitles.setText("Dịch tiêu đề");translateTitles.setTextSize(14);translateTitles.setChecked(TitleRepository.enabled(a));titleBar.addView(translateTitles,new LinearLayout.LayoutParams(-2,dp(44)));
        titleStatus=new TextView(a);titleStatus.setTextSize(12);titleStatus.setPadding(dp(10),0,0,0);titleBar.addView(titleStatus,new LinearLayout.LayoutParams(0,-2,1));root.addView(titleBar);
        translateTitles.setOnCheckedChangeListener((v,checked)->{if(syncingPreference)return;TitleRepository.setEnabled(a,checked);});
        status=new TextView(a);status.setTextSize(13);status.setPadding(dp(5),dp(6),dp(5),dp(6));root.addView(status);
        list=new ListView(a){float x,y,lastHeaderY;boolean tracking;@Override public boolean dispatchTouchEvent(MotionEvent e){int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN){x=e.getRawX();y=lastHeaderY=e.getRawY();tracking=e.getX()>dp(24)&&e.getX()<getWidth()-dp(24);if(!canScrollVertically(-1))headerVisibility.accept(true);}else if(action==MotionEvent.ACTION_MOVE&&tracking){float dx=e.getRawX()-x,dy=e.getRawY()-lastHeaderY;if(Math.abs(dy)>dp(16)&&Math.abs(e.getRawY()-y)>Math.abs(dx)*1.4f){headerVisibility.accept(dy>0||!canScrollVertically(-1));lastHeaderY=e.getRawY();}}else if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_CANCEL)tracking=false;else if(action==MotionEvent.ACTION_UP&&tracking){tracking=false;float dx=e.getRawX()-x,dy=e.getRawY()-y;boolean horizontal=mode!=BiliFeed.Mode.SEARCH&&Math.abs(dx)>dp(70)&&Math.abs(dx)>Math.abs(dy)*1.6f;if(horizontal){MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();swipeTab(dx);return true;}}return super.dispatchTouchEvent(e);}};list.setDividerHeight(dp(1));list.setAdapter(adapter);list.setOnItemClickListener((parent,view,pos,id)->{if(pos>=0&&pos<items.size()){String url=items.get(pos).url();remember();ui.post(()->{if(a.isFinishing()||a.isDestroyed())return;try{open.accept(url);}catch(RuntimeException|LinkageError err){BridgeLog.add("Mở từ Khám phá · "+err.getClass().getSimpleName());Toast.makeText(a,"Không mở được video · "+err.getClass().getSimpleName(),Toast.LENGTH_LONG).show();}});}});
        list.setOnItemLongClickListener((p,v,i,id)->{if(i<0||i>=items.size())return false;String url=items.get(i).url();new AlertDialog.Builder(a).setItems(new String[]{"Sao chép link","Chia sẻ"},(d,n)->{if(n==0){((ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Bilibili",url));Toast.makeText(a,"Đã sao chép link",Toast.LENGTH_SHORT).show();}else a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,url),"Chia sẻ video"));}).show();return true;});
        pullRefresh=new PullRefreshLayout(a,list,()->!closed&&!suspended&&!loading&&validScope()&&(mode!=BiliFeed.Mode.SEARCH||!query.isEmpty()),this::gestureRefresh);
        root.addView(pullRefresh,new LinearLayout.LayoutParams(-1,0,1));
        more=button("Tải thêm",()->load(retryReset));list.addFooterView(more,null,false);
        titleEvents=AppEvents.observe(change->{if(change==AppEvents.Change.TITLES&&!closed&&!suspended&&validScope())refreshTitles();});

    }
    private void swipeTab(float dx){BiliFeed.Mode[] modes={BiliFeed.Mode.RECOMMEND,BiliFeed.Mode.FOLLOWING,BiliFeed.Mode.POPULAR};for(int i=0;i<modes.length;i++)if(mode==modes[i]){int next=i+(dx<0?1:-1);if(next>=0&&next<modes.length)select(modes[next]);return;}}
    private void addTab(String label,BiliFeed.Mode target){Button b=button(label,()->select(target));b.setTag(target);tabs.addView(b,new LinearLayout.LayoutParams(-2,dp(48),1));}
    private android.content.SharedPreferences nav(){return a.getSharedPreferences("feed_nav",0);}
    private BiliFeed.Mode savedMode(){
        try{BiliFeed.Mode m=BiliFeed.Mode.valueOf(nav().getString(cacheScope+"-mode","RECOMMEND"));return m==BiliFeed.Mode.RELATED?BiliFeed.Mode.RECOMMEND:m;}catch(Exception e){return BiliFeed.Mode.RECOMMEND;}
    }
    private String profile(){return TitleRepository.profile(a);}
    private void refreshTitles(){
        cancelTitles();String current=profile();if(!Objects.equals(current,titleProfile))translatedTitles.clear();titleProfile=current;
        syncingPreference=true;translateTitles.setChecked(TitleRepository.enabled(a));syncingPreference=false;titleStatus.setText("");adapter.notifyDataSetChanged();translateVisible();
    }
    boolean validScope(){return cacheEpoch==FeedCache.epoch()&&cacheScope.equals(FeedCache.scope(a));}
    private void remember(){
        if(suspended||page<1||cacheKey.isEmpty()||updated<=0||!validScope())return;
        View child=list.getChildAt(0);int first=child==null&&lastSaved!=null?lastSaved.first:list.getFirstVisiblePosition(),top=child==null?(lastSaved==null?0:lastSaved.top):child.getTop();
        lastSaved=new FeedCache.Snapshot(items,cursor,page,hasMore,first,top,updated,translatedTitles,titleProfile,status.getText().toString());
        FeedCache.save(a,cacheKey,lastSaved,cacheEpoch);
    }
    private void select(BiliFeed.Mode target){
        int direction=Integer.signum(target.ordinal()-mode.ordinal());boolean changed=target!=mode;
        remember();selectSaved(target);if(changed)NativeMotion.enter(pullRefresh,direction,200);
    }
    private void selectSaved(BiliFeed.Mode target){
        mode=target;headerVisibility.accept(true);
        ((View)tabs.getParent()).setVisibility(target==BiliFeed.Mode.SEARCH?View.GONE:View.VISIBLE);
        query=target==BiliFeed.Mode.SEARCH?nav().getString(cacheScope+"-search",""):"";
        if(target==BiliFeed.Mode.SEARCH)search.setText(query);
        ((View)search.getParent()).setVisibility(target==BiliFeed.Mode.SEARCH?View.VISIBLE:View.GONE);
        for(int i=0;i<tabs.getChildCount();i++){Button b=(Button)tabs.getChildAt(i);boolean selected=b.getTag()==mode;NativeTabs.style(b,selected);}
        activate();
    }
    private void search(){
        String word=search.getText().toString().trim();if(word.isEmpty()){status.setText("Nhập từ khóa");return;}
        remember();query=word;((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);search.clearFocus();activate();
    }
    private void activate(){
        cancel();cancelTitles();lastSaved=null;titleProfile=profile();translatedTitles.clear();titleStatus.setText("");items.clear();ids.clear();adapter.notifyDataSetChanged();
        page=0;cursor="";updated=0;hasMore=true;retryReset=false;
        cacheKey=FeedCache.key(cacheScope,mode,query);
        android.content.SharedPreferences.Editor edit=nav().edit().putString(cacheScope+"-mode",mode.name());
        if(mode==BiliFeed.Mode.SEARCH)edit.putString(cacheScope+"-search",query);edit.apply();
        if(mode==BiliFeed.Mode.SEARCH&&query.isEmpty()){hasMore=false;status.setText("Nhập từ khóa để tìm video");more.setVisibility(View.GONE);refresh.setEnabled(false);return;}
        refresh.setEnabled(true);more.setVisibility(View.GONE);
        FeedCache.Snapshot hit=FeedCache.memory(cacheKey);
        if(hit!=null){restore(hit);return;}
        status.setText("Đang mở danh sách…");
        final int token=++generation;final String key=cacheKey;
        FeedCache.read(a,key,result->ui.post(()->{
            if(closed||suspended||!validScope()||token!=generation||!key.equals(cacheKey))return;
            if(result!=null)restore(result);else load(true);
        }));
    }
    private void restore(FeedCache.Snapshot hit){
        items.clear();items.addAll(hit.items);ids.clear();for(BiliFeed.Item item:items)ids.add(item.id);
        page=hit.page;cursor=hit.cursor;hasMore=hit.more;updated=hit.updated;retryReset=false;lastSaved=hit;
        translatedTitles.clear();if(!titleProfile.isEmpty()&&titleProfile.equals(hit.titleProfile))translatedTitles.putAll(hit.titles);
        adapter.notifyDataSetChanged();
        list.setSelectionFromTop(Math.min(hit.first,Math.max(0,items.size()-1)),hit.top);
        status.setText(!hit.presentation.isEmpty()?hit.presentation:(items.isEmpty()?"Không có video phù hợp":items.size()+" video")+" · Cache"+(hit.stale(System.currentTimeMillis())?" · Làm mới để cập nhật":""));
        more.setText("Tải thêm");more.setVisibility(hasMore?View.VISIBLE:View.GONE);more.setEnabled(hasMore);
        translateVisible();
    }
    private void gestureRefresh(){headerVisibility.accept(true);load(true,true);}
    private void cancel(){cancel(false);}
    private void cancel(boolean preservePull){if(!preservePull)pullRefresh.finish();generation++;if(job!=null){job.close();job=null;}loading=false;}
    private void load(boolean reset){load(reset,false);}
    private void load(boolean reset,boolean gesture){
        if(closed||suspended||!validScope()||(!reset&&(loading||(!hasMore&&!retryReset))))return;
        if(reset){cancel(gesture);cancelTitles();retryReset=false;}
        if(mode==BiliFeed.Mode.SEARCH&&query.isEmpty())return;
        loading=true;more.setEnabled(false);refresh.setEnabled(true);
        status.setText(items.isEmpty()?"Đang tải…":reset?"Đang làm mới…":"Đang tải thêm…");
        final BiliSource source=new BiliSource(a);job=source;final int token=++generation;final int n=reset?1:page+1;
        final BiliFeed.Mode m=mode;final String q=m==BiliFeed.Mode.FOLLOWING?(reset?"":cursor):query;
        new Thread(()->{
            try{
                BiliFeed.Page result=source.feed(m,q,n);ui.post(()->{
                    if(closed||suspended||!validScope()||generation!=token)return;
                    job=null;loading=false;pullRefresh.finish();retryReset=false;
                    if(reset){items.clear();ids.clear();translatedTitles.clear();titleStatus.setText("");}
                    page=n;int added=0;
                    for(BiliFeed.Item item:result.items)if(ids.add(item.id)&&items.size()<300){items.add(item);added++;}
                    hasMore=result.more&&items.size()<300&&(m!=BiliFeed.Mode.FOLLOWING||!result.cursor.equals(q));cursor=result.cursor;updated=System.currentTimeMillis();
                    adapter.notifyDataSetChanged();if(reset){list.setSelection(0);FeedCache.save(a,cacheKey,new FeedCache.Snapshot(items,cursor,page,hasMore,0,0,updated),cacheEpoch);}else remember();
                    status.setText(items.isEmpty()?"Không có video phù hợp":(mode==BiliFeed.Mode.FOLLOWING?"Đang theo dõi · ":mode==BiliFeed.Mode.RECOMMEND?(BiliAccountStore.exists(a)?"Theo phiên Bilibili":"Đề xuất khách")+" · ":"")+items.size()+" video"+(added==0&&n>1?" · Chưa có video mới":""));
                    more.setText("Tải thêm");more.setVisibility(hasMore?View.VISIBLE:View.GONE);more.setEnabled(hasMore);translateVisible();
                });
            }catch(Exception e){ui.post(()->{if(closed||suspended||!validScope()||generation!=token)return;job=null;loading=false;pullRefresh.finish();retryReset=reset;String msg=e.getMessage();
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
        if(loading&&page>0){status.setText(items.size()+" video");more.setEnabled(hasMore);}
        remember();suspended=true;cancel();cancelTitles();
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
        FeedCache.Snapshot hit=FeedCache.memory(cacheKey);
        if(hit!=null&&hit!=lastSaved){
            if(sameRows(hit)&&titleProfile.equals(hit.titleProfile)&&translatedTitles.equals(hit.titles)){
                View child=list.getChildAt(0);int top=child==null?0:child.getTop();
                if(list.getFirstVisiblePosition()!=hit.first||top!=hit.top)list.setSelectionFromTop(hit.first,hit.top);
                lastSaved=hit;
            }else{restore(hit);return;}
        }
        if(page==0){activate();return;}
        if(changed||profileChanged)adapter.notifyDataSetChanged();
        if(enabled)translateVisible();else titleStatus.setText("");
    }
    private boolean sameRows(FeedCache.Snapshot hit){
        if(page!=hit.page||updated!=hit.updated||hasMore!=hit.more||!cursor.equals(hit.cursor)||items.size()!=hit.items.size())return false;
        for(int i=0;i<items.size();i++){BiliFeed.Item a=items.get(i),b=hit.items.get(i);
            if(!a.id.equals(b.id)||!a.title.equals(b.title)||!a.author.equals(b.author)||!a.cover.equals(b.cover)||!a.duration.equals(b.duration))return false;}
        return true;
    }
    void close(){if(closed)return;suspend();closed=true;AppEvents.forget(titleEvents);}
    private void image(String url,ImageView target){if(!closed)CoverLoader.bind(target,url,cacheEpoch);}
    private final class Adapter extends BaseAdapter {
        public int getCount(){return items.size();}public Object getItem(int i){return items.get(i);}public long getItemId(int i){return items.get(i).id.hashCode();} public boolean hasStableIds(){return true;}
        public View getView(int i,View old,ViewGroup parent){
            LinearLayout r;
            if(old==null){
                r=new LinearLayout(a);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(0,dp(8),0,dp(8));
                ImageView cover=new ImageView(a);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);UiStyle.thumb(cover);r.addView(cover,new LinearLayout.LayoutParams(dp(144),dp(81)));
                LinearLayout text=new LinearLayout(a);text.setOrientation(1);text.setPadding(dp(10),0,0,0);r.addView(text,new LinearLayout.LayoutParams(0,-2,1));
                TextView title=new TextView(a);title.setTextSize(15);title.setMaxLines(3);title.setEllipsize(TextUtils.TruncateAt.END);text.addView(title);
                TextView who=new TextView(a);who.setTextSize(12);who.setMaxLines(2);who.setAlpha(.75f);text.addView(who);
            }else r=(LinearLayout)old;
            BiliFeed.Item item=items.get(i);LinearLayout text=(LinearLayout)r.getChildAt(1);
            String value=translateTitles.isChecked()?translatedTitles.get(item.id):null;((TextView)text.getChildAt(0)).setText(value==null?item.title:value);((TextView)text.getChildAt(1)).setText(item.author+(item.duration.isEmpty()?"":" · "+item.duration));
            image(item.cover,(ImageView)r.getChildAt(0));return r;
        }
    }
}
