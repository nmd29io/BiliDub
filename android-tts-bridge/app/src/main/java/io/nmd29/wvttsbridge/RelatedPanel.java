package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import okhttp3.*;

/** A lazy, cancellable related-video list for the native player. */
final class RelatedPanel {
    final LinearLayout view;
    private final Activity a;
    private final String bvid;
    private final Consumer<String> open;
    private final TextView status;
    private final Button retry;
    private final ListView list;
    ListView contentList(){return list;}
    private final ArrayList<BiliFeed.Item> items=new ArrayList<>();
    private final Map<String,String> translations=new HashMap<>();
    private String cacheKey,scope,titleProfile="";private long cacheEpoch;
    private final AutoCloseable events;
    private BiliSource job;
    private TitleRepository.Job titleJob;
    private boolean loaded,loading,previewOnly;
    private volatile boolean closed;
    private int generation;
    private final VideoRows adapter;
    RelatedPanel(Activity a,String bvid,View about,LinearLayout heading,Consumer<String> open){
        this.a=a;this.bvid=bvid;this.open=open;scope=FeedCache.scope(a);cacheEpoch=FeedCache.epoch();cacheKey=FeedCache.key(scope,BiliFeed.Mode.RELATED,bvid);
        view=new LinearLayout(a);view.setOrientation(1);
        LinearLayout bar=new LinearLayout(a);bar.setGravity(Gravity.CENTER_VERTICAL);
        status=new TextView(a);status.setTextSize(13);bar.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        retry=new Button(a);retry.setAllCaps(false);retry.setText("Làm mới");retry.setTextSize(13);retry.setOnClickListener(v->{load(true);});bar.addView(retry,new LinearLayout.LayoutParams(-2,dp(44)));
        java.util.function.IntConsumer openItem=i->{if(!closed&&i>=0&&i<items.size())open.accept(items.get(i).url());};
        adapter=new VideoRows(a,VideoRows.preference(a,VideoRows.RELATED),128,72,3,14,false,openItem,null){
            int size(){return items.size();}
            Object entry(int i){return items.get(i);}
            long stableId(int i){return items.get(i).id.hashCode();}
            String translation(int i){return TitleRepository.enabled(a)?translations.get(items.get(i).id):null;}
            void bindToggle(int i,TextView link){titleAction(link,items.get(i),translation(i));}
            String title(int i){return shownTitle(items.get(i),translation(i));}
            String detail(int i){return items.get(i).detail();}
            void cover(int i,ImageView target){image(items.get(i).cover,target);}
        };
        list=new ListView(a);list.setDividerHeight(dp(1));list.addHeaderView(about,null,false);list.addFooterView(bar,null,false);list.setAdapter(adapter);view.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        events=AppEvents.observe(change->{if(closed)return;if(change==AppEvents.Change.TITLES)refreshTitlePreference();else{invalidateScope();if(view.isShown()&&!previewOnly)show();}});
        list.setOnItemClickListener((p,v,i,id)->adapter.activate(i-list.getHeaderViewsCount(),false));
        heading.addView(VideoRows.chooser(a,"Video liên quan",()->adapter.layout,next->{if(!closed&&next!=adapter.layout){VideoRows.save(a,VideoRows.RELATED,next);adapter.change(list,next);}}),new LinearLayout.LayoutParams(dp(44),dp(44)));
    }
    int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private boolean validScope(){return cacheEpoch==FeedCache.epoch()&&scope.equals(FeedCache.scope(a));}
    private void invalidateScope(){
        if(validScope())return;
        generation++;if(job!=null){job.close();job=null;}if(titleJob!=null){titleJob.cancel();titleJob=null;}
        loaded=loading=false;items.clear();translations.clear();
        scope=FeedCache.scope(a);cacheEpoch=FeedCache.epoch();cacheKey=FeedCache.key(scope,BiliFeed.Mode.RELATED,bvid);adapter.notifyDataSetChanged();
    }
    void show(){
        if(closed)return;invalidateScope();if(loaded||loading)return;
        if(bvid==null||!bvid.matches("BV[0-9A-Za-z]{10}")){load(false);return;}
        FeedCache.Snapshot hit=FeedCache.memory(cacheKey);
        if(hit!=null){restore(hit);return;}
        loading=true;retry.setEnabled(false);int token=++generation;status.setText("Đang tải video liên quan…");
        FeedCache.read(a,cacheKey,result->a.runOnUiThread(()->{
            if(closed||!validScope()||token!=generation)return;loading=false;if(result!=null)restore(result);else load(false);
        }));
    }
    private void restore(FeedCache.Snapshot hit){
        items.clear();for(BiliFeed.Item item:hit.items)if(!item.id.equals(bvid)&&items.size()<50)items.add(item);
        loaded=true;loading=false;retry.setEnabled(true);adapter.notifyDataSetChanged();status.setText(items.size()+" video liên quan · Cache");translate(generation);
    }
    private void load(boolean reset){
        if(closed)return;invalidateScope();if(loading)return;
        if(bvid==null||!bvid.matches("BV[0-9A-Za-z]{10}")){status.setText("Chưa có video liên quan");retry.setEnabled(false);return;}
        if(reset){if(titleJob!=null){titleJob.cancel();titleJob=null;}}
        loading=true;retry.setEnabled(false);status.setText("Đang tải video liên quan…");final int token=++generation;
        BiliSource source=new BiliSource(a);job=source;
        new Thread(()->{
            try{
                BiliFeed.Page page=source.feed(BiliFeed.Mode.RELATED,bvid,1);
                a.runOnUiThread(()->{
                    if(closed||!validScope()||token!=generation)return;loading=false;loaded=true;job=null;retry.setEnabled(true);
                    items.clear();translations.clear();for(BiliFeed.Item item:page.items)if(!item.id.equals(bvid)&&items.size()<50)items.add(item);
                    adapter.notifyDataSetChanged();status.setText(items.isEmpty()?"Không có video liên quan":items.size()+" video liên quan");
                    FeedCache.save(a,cacheKey,new FeedCache.Snapshot(items,"",1,false,0,0,System.currentTimeMillis()),cacheEpoch);
                    translate(token);
                });
            }catch(Exception e){a.runOnUiThread(()->{if(closed||!validScope()||token!=generation)return;loading=false;loaded=!items.isEmpty();job=null;retry.setEnabled(true);status.setText(loaded?"Giữ cache · lỗi làm mới":"Không tải được · chạm Làm mới");BridgeLog.add("Video liên quan · "+e.getClass().getSimpleName());});}
            finally{source.close();}
        },"bilidub-related").start();
    }
    void refreshTitlePreference(){
        if(closed)return;if(titleJob!=null){titleJob.cancel();titleJob=null;}String next=TitleRepository.profile(a);if(!next.equals(titleProfile))translations.clear();titleProfile=next;adapter.notifyDataSetChanged();if(loaded)translate(generation);
    }
    private void translate(int token){
        if(titleJob!=null||!TitleRepository.enabled(a)||items.isEmpty())return;
        TitleRepository.Job t=new TitleRepository.Job();titleJob=t;
        titleProfile=TitleRepository.profile(a);List<BiliFeed.Item> copy=new ArrayList<>();for(BiliFeed.Item item:items)if(!translations.containsKey(item.id))copy.add(item);if(copy.isEmpty()){titleJob=null;return;}
        new Thread(()->t.run(a.getApplicationContext(),copy,new TitleRepository.Result(){
            public void batch(Map<String,String> values){a.runOnUiThread(()->{if(!closed&&validScope()&&generation==token&&titleJob==t&&TitleRepository.enabled(a)){translations.putAll(values);adapter.notifyDataSetChanged();}});}
            public void done(String error){a.runOnUiThread(()->{if(!closed&&validScope()&&generation==token&&titleJob==t)titleJob=null;});}
        }),"related-titles").start();
    }
    void previewOnly(boolean value){
        if(previewOnly==value)return;previewOnly=value;
        if(!value){
            int first=list.getFirstVisiblePosition();View child=list.getChildAt(0);int top=child==null?0:child.getTop();
            adapter.notifyDataSetChanged();if(child!=null)list.setSelectionFromTop(first,top);
            show();
        }
    }
    private void image(String url,ImageView target){
        if(closed)return;
        if(previewOnly){target.setTag(null);target.setImageBitmap(FeedCache.usable(cacheEpoch)?FeedCovers.get(BiliFeed.cover(url)):null);}
        else CoverLoader.bind(target,url,cacheEpoch);
    }
    void close(){
        if(closed)return;closed=true;AppEvents.forget(events);generation++;if(job!=null)job.close();if(titleJob!=null)titleJob.cancel();
    }
}
