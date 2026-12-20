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
    private final ArrayList<BiliFeed.Item> items=new ArrayList<>();
    private final Map<String,String> translations=new HashMap<>();
    private String cacheKey,scope,titleProfile="";private long cacheEpoch;
    private final AutoCloseable events;
    private BiliSource job;
    private TitleRepository.Job titleJob;
    private boolean loaded,loading;
    private volatile boolean closed;
    private int generation;
    private final Adapter adapter=new Adapter();
    RelatedPanel(Activity a,String bvid,View about,Consumer<String> open){
        this.a=a;this.bvid=bvid;this.open=open;scope=FeedCache.scope(a);cacheEpoch=FeedCache.epoch();cacheKey=FeedCache.key(scope,BiliFeed.Mode.RELATED,bvid);
        view=new LinearLayout(a);view.setOrientation(1);
        LinearLayout bar=new LinearLayout(a);bar.setGravity(Gravity.CENTER_VERTICAL);
        status=new TextView(a);status.setTextSize(13);bar.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        retry=new Button(a);retry.setAllCaps(false);retry.setText("Làm mới");retry.setTextSize(13);retry.setOnClickListener(v->{load(true);});bar.addView(retry,new LinearLayout.LayoutParams(-2,dp(44)));
        list=new ListView(a);list.setDividerHeight(dp(1));list.addHeaderView(about,null,false);list.addFooterView(bar,null,false);list.setAdapter(adapter);view.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        events=AppEvents.observe(change->{if(closed)return;if(change==AppEvents.Change.TITLES)refreshTitlePreference();else{invalidateScope();if(view.isShown())show();}});
        list.setOnItemClickListener((p,v,i,id)->{int index=i-list.getHeaderViewsCount();if(!closed&&index>=0&&index<items.size())open.accept(items.get(index).url());});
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
    private void image(String url,ImageView target){if(!closed)CoverLoader.bind(target,url,cacheEpoch);}
    void close(){
        if(closed)return;closed=true;AppEvents.forget(events);generation++;if(job!=null)job.close();if(titleJob!=null)titleJob.cancel();
    }
    private final class Adapter extends BaseAdapter {
        public int getCount(){return items.size();}
        public Object getItem(int i){return items.get(i);}
        public long getItemId(int i){return items.get(i).id.hashCode();} public boolean hasStableIds(){return true;}
        public View getView(int i,View old,ViewGroup parent){
            LinearLayout row;
            if(old==null){row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(8),0,dp(8));
                ImageView thumb=new ImageView(a);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);UiStyle.thumb(thumb);row.addView(thumb,new LinearLayout.LayoutParams(dp(128),dp(72)));
                LinearLayout meta=new LinearLayout(a);meta.setOrientation(1);meta.setPadding(dp(10),0,0,0);row.addView(meta,new LinearLayout.LayoutParams(0,-2,1));
                TextView title=new TextView(a);title.setTextSize(14);title.setMaxLines(3);title.setEllipsize(android.text.TextUtils.TruncateAt.END);meta.addView(title);
                TextView detail=new TextView(a);detail.setTextSize(12);detail.setMaxLines(2);detail.setAlpha(.75f);meta.addView(detail);
            }else row=(LinearLayout)old;
            BiliFeed.Item item=items.get(i);LinearLayout meta=(LinearLayout)row.getChildAt(1);
            ((TextView)meta.getChildAt(0)).setText(TitleRepository.enabled(a)?translations.getOrDefault(item.id,item.title):item.title);
            ((TextView)meta.getChildAt(1)).setText(item.author+(item.duration.isEmpty()?"":" · "+item.duration));
            image(item.cover,(ImageView)row.getChildAt(0));return row;
        }
    }
}
