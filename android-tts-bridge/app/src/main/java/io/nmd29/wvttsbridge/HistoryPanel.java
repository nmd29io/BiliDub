package io.nmd29.wvttsbridge;

import android.app.*;
import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import java.util.function.Consumer;

/** History UI subscribes only while visible. Title translation is the same repository as Explore. */
final class HistoryPanel implements AutoCloseable {
    final LinearLayout view;
    private final Activity host;
    private final Consumer<VideoOpenRequest> open;
    private final EditText search;
    private final Button account,device;
    private final TabRail tabs;
    private final SwipePager pager;
    private View preview; private float swipeOffset; private android.animation.ValueAnimator swipeMotion;
    private final View footer;
    private boolean localOnly,pulling,refreshingLocal;
    private final PullRefreshLayout pullRefresh;
    private String shownScope="";
    private long lastPull;
    private final TextView notice;
    private final ListView list;
    private final ArrayList<WatchEntry> all=new ArrayList<>(), visible=new ArrayList<>();
    private final Map<String,String> titles=new HashMap<>();
    private final Set<String> attempted=new HashSet<>();
    private final Map<String,List<WatchEntry>> rowsByScope=new HashMap<>();
    private final Map<String,Long> revisionByScope=new HashMap<>();
    private final Map<String,Map<String,String>> titlesByScope=new HashMap<>();
    private final Map<String,Set<String>> attemptedByScope=new HashMap<>();
    private final Map<String,int[]> scrollByScope=new HashMap<>();
    private final BaseAdapter adapter;
    private TitleRepository.Job job;
    private AutoCloseable events;
    private boolean active,closed;
    private int readGeneration;
    private String profile="";private long epoch=-1;
    private final SharedPreferences.OnSharedPreferenceChangeListener historyListener=this::historyChanged;
    private void historyChanged(SharedPreferences prefs,String key){if(active&&!closed)host.runOnUiThread(()->{if(active&&!closed)reload();});}
    HistoryPanel(Activity a,Consumer<VideoOpenRequest> open){
        host=a;this.open=open;view=new LinearLayout(a);view.setOrientation(1);
        int pad=(int)(12*a.getResources().getDisplayMetrics().density);view.setPadding(pad,0,pad,pad);
        LinearLayout bar=new LinearLayout(a);
        search=new EditText(a);search.setSingleLine(true);search.setHint("Tìm video đã xem");
        bar.addView(search,new LinearLayout.LayoutParams(0,-2,1));
        Button menu=new Button(a);menu.setText("⋮");menu.setTextSize(23);menu.setContentDescription("Tùy chọn lịch sử");
        NativeTabs.style(menu,false);menu.setOnClickListener(this::options);
        bar.addView(menu,new LinearLayout.LayoutParams(pad*4,pad*4));view.addView(bar);
        TabRail strip=new TabRail(a);tabs=strip;
        account=new Button(a);device=new Button(a);
        account.setText("Tài khoản");device.setText("Thiết bị");
        for(Button tab:new Button[]{account,device}){
            tab.setAllCaps(false);tab.setOnClickListener(v->select(v==device));
            strip.addView(tab,new LinearLayout.LayoutParams(0,pad*4,1));
        }
        view.addView(strip);
        notice=new TextView(a);notice.setTextSize(13);view.addView(notice);
        list=new ListView(a);list.setNestedScrollingEnabled(true);
        pullRefresh=new PullRefreshLayout(a,list,()->active&&!closed&&!pulling&&!refreshingLocal,this::gestureRefresh);
        pager=new SwipePager(a,new SwipePager.Host(){
            public boolean canStart(int direction,float x,float y){return canSwipe(direction);}
            public boolean busy(){return swipeMotion!=null;}
            public void drag(float dx){dragHistory(dx);}
            public void release(float speed,boolean cancelled){releaseHistory(speed,cancelled);}
        });
        pager.addView(pullRefresh,new FrameLayout.LayoutParams(-1,-1));view.addView(pager,new LinearLayout.LayoutParams(-1,0,1));
        adapter=new BaseAdapter(){
            public int getCount(){return visible.size();}
            public Object getItem(int i){return visible.get(i);}
            public long getItemId(int i){return visible.get(i).url.hashCode();}public boolean hasStableIds(){return true;}
            public View getView(int i,View old,ViewGroup parent){
                LinearLayout row;
                if(old==null){row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,pad/2,0,pad/2);ImageView image=new ImageView(a);image.setScaleType(ImageView.ScaleType.CENTER_CROP);row.addView(image,new LinearLayout.LayoutParams(pad*8,pad*5));View text=a.getLayoutInflater().inflate(android.R.layout.simple_list_item_2,row,false);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));}else row=(LinearLayout)old;
                WatchEntry entry=visible.get(i);ImageView thumbnail=(ImageView)row.getChildAt(0);thumbnail.setVisibility(entry.cover.isEmpty()?View.GONE:View.VISIBLE);CoverLoader.bind(thumbnail,entry.cover,FeedCache.epoch());TextView label=row.findViewById(android.R.id.text1);label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);label.setText(display(entry));
                TextView info=row.findViewById(android.R.id.text2);
                info.setTextSize(12);info.setText(HistoryViewModel.summary(entry));return row;
            }
        };
        footer=new View(a);footer.setLayoutParams(new AbsListView.LayoutParams(-1,1));
        list.addFooterView(footer,null,false);list.setAdapter(adapter);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){render();}public void afterTextChanged(Editable e){}});
        list.setOnItemClickListener((p,v,i,id)->{
            if(i<0||i>=visible.size())return;
            WatchEntry e=visible.get(i);open.accept(VideoOpenRequest.resume(e.url,e.position));
        });
        list.setOnItemLongClickListener((p,v,i,id)->{
            if(i<0||i>=visible.size())return false;
            WatchEntry e=visible.get(i);String scope=shownScope;
            new AlertDialog.Builder(a).setTitle(display(e)).setItems(new String[]{"Phát lại từ đầu","Xóa khỏi lịch sử"},(d,k)->{
                if(k==0)open.accept(VideoOpenRequest.restart(e.url));
                else HistoryRecorder.afterPending(()->HistoryRepository.delete(a.getApplicationContext(),e,scope));
            }).show();return true;
        });
    }
    void inset(int px){if(footer.getLayoutParams().height!=Math.max(1,px)){
        footer.setLayoutParams(new AbsListView.LayoutParams(-1,Math.max(1,px)));}}
    private boolean canSwipe(int direction){return active&&!closed&&BiliAccountStore.exists(host)&&direction==(localOnly?-1:1);}
    boolean handlesSwipe(int direction,float x,float y){
        int[] loc=new int[2];pager.getLocationOnScreen(loc);
        return canSwipe(direction)&&x>=loc[0]&&x<loc[0]+pager.getWidth()&&y>=loc[1]&&y<loc[1]+pager.getHeight();
    }
    private View cachedPreview(){
        String scope=localOnly?HistoryRepository.scope(host.getApplicationContext()):HistoryRepository.LOCAL;
        Map<String,String> saved=titlesByScope.getOrDefault(scope,Collections.emptyMap());
        List<WatchEntry> rows=HistoryViewModel.filter(rowsByScope.getOrDefault(scope,Collections.emptyList()),saved,search.getText().toString());
        ListView cached=new ListView(host);cached.setBackgroundColor(UiStyle.bg(host));
        cached.setAdapter(new BaseAdapter(){
            public int getCount(){return rows.size();}
            public Object getItem(int i){return rows.get(i);}
            public long getItemId(int i){return rows.get(i).url.hashCode();}
            public View getView(int i,View old,ViewGroup parent){
                LinearLayout row;
                if(old==null){
                    row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);int pad=UiStyle.dp(host,12);row.setPadding(0,pad/2,0,pad/2);
                    ImageView image=new ImageView(host);image.setScaleType(ImageView.ScaleType.CENTER_CROP);row.addView(image,new LinearLayout.LayoutParams(pad*8,pad*5));
                    row.addView(host.getLayoutInflater().inflate(android.R.layout.simple_list_item_2,row,false),new LinearLayout.LayoutParams(0,-2,1));
                }else row=(LinearLayout)old;
                WatchEntry e=rows.get(i);ImageView image=(ImageView)row.getChildAt(0);
                image.setVisibility(e.cover.isEmpty()?View.GONE:View.VISIBLE);image.setImageBitmap(FeedCovers.get(BiliFeed.cover(e.cover)));
                ((TextView)row.findViewById(android.R.id.text1)).setText(saved.getOrDefault(e.url,e.title));
                ((TextView)row.findViewById(android.R.id.text2)).setText(HistoryViewModel.summary(e));return row;
            }
        });
        int[] scroll=scrollByScope.get(scope);if(scroll!=null&&!rows.isEmpty())cached.setSelectionFromTop(Math.min(scroll[0],rows.size()-1),scroll[1]);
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
    private void select(boolean local){cancelHistorySwipe();select(local,true);}
    private void select(boolean local,boolean animate){
        if(localOnly==local)return;
        pullRefresh.finish();refreshingLocal=false;localOnly=local;cancel();reload();if(animate)NativeMotion.enter(pullRefresh,local?1:-1,200);
    }
    private void options(View anchor){
        PopupMenu menu=new PopupMenu(host,anchor);
        if(!localOnly&&BiliAccountStore.exists(host))menu.getMenu().add(0,1,0,pulling?"Đang đồng bộ…":"Lấy lịch sử Bilibili").setEnabled(!pulling);
        menu.getMenu().add(0,2,1,"Cài đặt lịch sử");
        menu.getMenu().add(0,3,2,"Xóa lịch sử trên máy").setEnabled(!all.isEmpty());
        menu.setOnMenuItemClickListener(item->{
            if(item.getItemId()==1)pull();
            else if(item.getItemId()==2)HistoryOptions.show(host);
            else {
                String scope=shownScope;
                new AlertDialog.Builder(host).setMessage("Xóa toàn bộ lịch sử của mục này trên máy? Lịch sử trên Bilibili vẫn được giữ.")
                    .setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,k)->HistoryRecorder.afterPending(()->HistoryRepository.clear(host.getApplicationContext(),scope))).show();
            }
            return true;
        });menu.show();
    }
    private String display(WatchEntry entry){return TitleRepository.enabled(host)?titles.getOrDefault(entry.url,entry.title):entry.title;}
    void active(boolean value){
        if(active==value||closed)return;active=value;
        if(value){
            String current=TitleRepository.profile(host);long g=FeedCache.epoch();if(!current.equals(profile)||epoch!=g){titles.clear();attempted.clear();}profile=current;epoch=g;
            HistoryRepository.prefs(host).registerOnSharedPreferenceChangeListener(historyListener);
            events=AppEvents.observe(change->{if(active&&!closed){cancel();String next=TitleRepository.profile(host);long latestEpoch=FeedCache.epoch();if(!next.equals(profile)||latestEpoch!=epoch)titles.clear();attempted.clear();profile=next;epoch=latestEpoch;render();translate();}});
            reload();if(HistoryRepository.syncEnabled(host)&&BiliAccountStore.exists(host)&&!localOnly&&lastPull==0)pull();
        }else{
            cancelHistorySwipe();pullRefresh.finish();refreshingLocal=false;readGeneration++;HistoryRepository.prefs(host).unregisterOnSharedPreferenceChangeListener(historyListener);AppEvents.forget(events);events=null;cancel();
        }
    }
    private void reload(){
        boolean logged=BiliAccountStore.exists(host);if(!logged)localOnly=false;
        String scope=localOnly?HistoryRepository.LOCAL:HistoryRepository.scope(host.getApplicationContext());
        tabs.setVisibility(logged?View.VISIBLE:View.GONE);
        tabs.style(account,!localOnly);tabs.style(device,localOnly);if(preview==null)tabs.position(localOnly?1:0,true);
        final int token=++readGeneration;
        if(!scope.equals(shownScope)){
            cancel();
            if(!shownScope.isEmpty()){
                titlesByScope.put(shownScope,new HashMap<>(titles));
                attemptedByScope.put(shownScope,new HashSet<>(attempted));
                scrollByScope.put(shownScope,new int[]{list.getFirstVisiblePosition(),
                    list.getChildAt(0)==null?0:list.getChildAt(0).getTop()});
            }
            shownScope=scope;all.clear();titles.clear();attempted.clear();
            titles.putAll(titlesByScope.getOrDefault(scope,Collections.emptyMap()));
            attempted.addAll(attemptedByScope.getOrDefault(scope,Collections.emptySet()));
            List<WatchEntry> cached=rowsByScope.get(scope);
            if(cached!=null)all.addAll(cached);
            render();
            int[] scroll=scrollByScope.get(scope);
            if(scroll!=null&&!visible.isEmpty())list.setSelectionFromTop(Math.min(scroll[0],visible.size()-1),scroll[1]);
            translate();
        }
        long revision=HistoryRepository.prefs(host).getLong("revision",0);
        if(!refreshingLocal&&rowsByScope.containsKey(scope)&&Objects.equals(revisionByScope.get(scope),revision))return;
        HistoryRecorder.afterPending(()->{
            List<WatchEntry> next=HistoryRepository.entries(host.getApplicationContext(),scope);
            host.runOnUiThread(()->{
                if(!active||closed||token!=readGeneration||!scope.equals(shownScope))return;
                rowsByScope.put(scope,new ArrayList<>(next));
                revisionByScope.put(scope,revision);
                applyRows(next);
                if(refreshingLocal){refreshingLocal=false;pullRefresh.finish();}
            });
        });
    }
    private void applyRows(List<WatchEntry> next){
        Map<String,String> previous=new HashMap<>();for(WatchEntry e:all)previous.put(e.url,e.title);
        if(!all.isEmpty()&&HistoryViewModel.sameStructure(all,next)){
            int first=list.getFirstVisiblePosition(),offset=0;
            for(int i=0;i<all.size();i++){
                WatchEntry old=all.get(i),updated=next.get(i);
                if(offset>=visible.size()||visible.get(offset)!=old)continue;
                visible.set(offset,updated);
                View row=offset>=first?list.getChildAt(offset-first):null;
                if(row!=null&&(old.position!=updated.position||old.at!=updated.at||old.duration!=updated.duration)){
                    TextView info=row.findViewById(android.R.id.text2);
                    if(info!=null)info.setText(HistoryViewModel.summary(updated));
                }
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
        int first=list.getFirstVisiblePosition();View child=list.getChildAt(0);int top=child==null?0:child.getTop();
        visible.clear();visible.addAll(HistoryViewModel.filter(all,titles,search.getText().toString()));
        notice.setText(all.isEmpty()?"Chưa có video":visible.isEmpty()?"Không tìm thấy video":"");notice.setVisibility(notice.length()==0?View.GONE:View.VISIBLE);
        adapter.notifyDataSetChanged();if(!visible.isEmpty())list.setSelectionFromTop(Math.min(first,visible.size()-1),top);
    }
    private void gestureRefresh(){
        if(!localOnly&&BiliAccountStore.exists(host))pull();
        else {refreshingLocal=true;reload();}
    }
    private void pull(){
        if(pulling||closed||!BiliAccountStore.exists(host))return;pulling=true;lastPull=System.currentTimeMillis();
        HistorySync.pull(host,message->host.runOnUiThread(()->{if(closed)return;pulling=false;pullRefresh.finish();if(active){reload();Toast.makeText(host,message,Toast.LENGTH_SHORT).show();}}));
    }
    private void cancel(){if(job!=null){job.cancel();job=null;}}
    private void translate(){
        if(!active||closed||job!=null||!TitleRepository.enabled(host))return;
        List<WatchEntry> pending=new ArrayList<>();
        for(WatchEntry entry:all)if(TitleRepository.needsTranslation(entry.title)&&!titles.containsKey(entry.url)&&!attempted.contains(entry.url))pending.add(entry);
        if(pending.isEmpty())return;
        TitleRepository.Job t=new TitleRepository.Job();job=t;
        new Thread(()->t.run(host.getApplicationContext(),pending,new TitleRepository.Result(){
            public void batch(Map<String,String> values){host.runOnUiThread(()->{if(active&&!closed&&job==t){titles.putAll(values);render();}});}
            public void done(String error){host.runOnUiThread(()->{if(active&&!closed&&job==t){job=null;for(WatchEntry e:pending)attempted.add(e.url);if(!error.isEmpty())BridgeLog.add("Lịch sử · "+error);translate();}});}
        }),"history-titles").start();
    }
    @Override public void close(){active(false);closed=true;}
}
