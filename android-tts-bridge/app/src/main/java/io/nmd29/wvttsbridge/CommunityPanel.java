package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.os.*;
import org.json.JSONArray;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Retained, lazy list for video comments or channel uploads. Network work never uses the MPV worker. */
final class CommunityPanel {
    final LinearLayout view;
    private final Activity a;
    private final boolean comments,isX;
    private final String id;
    private final Consumer<String> open;
    private final StreamList list;
    private final TextView status;
    private final Button more,refresh,sort;
    private final ArrayList<Object> rows=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();
    private final Adapter adapter=new Adapter();
    private AutoCloseable job;
    private TitleRepository.Job titles;
    private long followers=-1;
    private String scope="",cursor="";
    private int generation,page;
    private boolean loaded,loading,closed,hasMore=true,newest,retryReset;
    private final Handler ui=new Handler(Looper.getMainLooper());private boolean active,autoTranslate=true,translating;
    private java.util.function.BooleanSupplier translationAllowed=()->true;
    private final Map<String,String> translated=new HashMap<>();private final Set<String> originals=new HashSet<>(),attempted=new HashSet<>();
    private String translationProfile="",pendingComment="";private volatile int translationGeneration;private volatile Softsub commentSource;
    private final Runnable translationTick=this::translateVisible;
    CommunityPanel(Activity a,boolean comments,String id,Consumer<String> open){this(a,comments,id,open,false);}
    CommunityPanel(Activity a,NativeMedia media){this(a,true,xStatus(media),null,true);}
    private static String xStatus(NativeMedia media){String[] id=XSource.identity(media.videoId.url());return id==null?"":id[0];}
    private CommunityPanel(Activity a,boolean comments,String id,Consumer<String> open,boolean isX){
        this.a=a;this.comments=comments;this.id=id;this.open=open;this.isX=isX;
        view=new LinearLayout(a);view.setOrientation(LinearLayout.VERTICAL);view.setBackgroundColor(UiStyle.bg(a));
        LinearLayout bar=new LinearLayout(a);bar.setGravity(Gravity.CENTER_VERTICAL);
        status=new TextView(a);status.setTextSize(12);status.setPadding(dp(8),0,dp(4),0);bar.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        sort=button("Nổi bật",()->{newest=!newest;sortLabel();resetAndLoad();});if(comments&&!isX)bar.addView(sort,new LinearLayout.LayoutParams(-2,dp(42)));
        refresh=button("Làm mới",this::resetAndLoad);bar.addView(refresh,new LinearLayout.LayoutParams(-2,dp(42)));
        view.addView(bar);
        if(comments){android.widget.CompoundButton translate=new com.google.android.material.materialswitch.MaterialSwitch(UiStyle.material(a));translate.setText("Tự dịch");translate.setChecked(true);translate.setOnCheckedChangeListener((b,v)->{autoTranslate=v;cancelTranslation();attempted.clear();adapter.notifyDataSetChanged();scheduleTranslation();});view.addView(translate,new LinearLayout.LayoutParams(-1,dp(36)));}
        more=button("Tải thêm",()->load(retryReset));
        list=new StreamList(a,adapter,more,comments?null:pos->{
            if(!closed&&pos>=0&&pos<rows.size())open.accept(((BiliFeed.Item)rows.get(pos)).url());
        });
        view.addView(list,new LinearLayout.LayoutParams(-1,0,1));more.setVisibility(View.GONE);
        list.addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener(){
            @Override public void onScrolled(androidx.recyclerview.widget.RecyclerView v,int dx,int dy){scheduleTranslation();}
            @Override public void onScrollStateChanged(androidx.recyclerview.widget.RecyclerView v,int state){if(state==0)scheduleTranslation();}
        });
    }
    private int dp(int n){return UiStyle.dp(a,n);}
    private Button button(String name,Runnable action){Button b=UiStyle.action(a);b.setPadding(dp(8),0,dp(8),0);b.setAllCaps(false);b.setText(name);b.setTextSize(13);b.setMinWidth(0);b.setMinimumWidth(0);b.setOnClickListener(v->action.run());return b;}
    private void sortLabel(){sort.setText(newest?"Mới nhất":"Nổi bật");}
    private String accountScope(){return isX?"x:"+XSessionStore.scope(a):BiliAccountStore.feedScope(a);}
    private static void closeJob(AutoCloseable source){if(source!=null)try{source.close();}catch(Exception ignored){}}
    private void cancel(){generation++;closeJob(job);job=null;loading=false;}
    View contentList(){return list;}
    private void reset(){followers=-1;cancel();cancelTranslation();translated.clear();originals.clear();attempted.clear();loaded=false;rows.clear();seen.clear();page=0;cursor="";hasMore=true;retryReset=false;refresh.setEnabled(true);sort.setEnabled(true);more.setEnabled(true);adapter.notifyDataSetChanged();more.setVisibility(View.GONE);}
    void show(){
        if(closed)return;active=true;String next=accountScope();
        if(!scope.equals(next)){scope=next;reset();}
        if(!loaded&&!loading)load(true);scheduleTranslation();
    }
    private void resetAndLoad(){if(closed)return;scope=accountScope();reset();load(true);}
    private void load(boolean reset){
        if(closed||loading||!hasMore||isX&&!active)return;
        if(!scope.equals(accountScope())){show();return;}
        if(id==null||!id.matches("[1-9][0-9]{0,19}")){status.setText("Chưa có dữ liệu");refresh.setEnabled(false);return;}
        if(isX&&!XSessionStore.present(a)){status.setText("Đăng nhập X trong Cài đặt hoặc Khám phá để xem bình luận.");loaded=true;return;}
        final int token=++generation,next=reset?1:page+1;final String offset=reset?"":cursor;final boolean latest=newest;
        loading=true;refresh.setEnabled(false);sort.setEnabled(false);more.setEnabled(false);status.setText("Đang tải…");
        final AutoCloseable source;
        try{source=isX?new XSource(XSessionStore.read(a)):new BiliSource(a);}
        catch(Exception e){finish();status.setText("X · không đọc được phiên · đăng nhập lại");return;}
        job=source;
        new Thread(()->{
            try{
                final List<?> result;final boolean morePages;final String nextCursor;
                if(isX){
                    XTimeline.Page p=((XSource)source).comments(id,offset);
                    List<BiliCommunity.Comment> converted=new ArrayList<>();
                    for(XTimeline.Row row:p.rows)converted.add(new BiliCommunity.Comment(row.key(),row.title(),row.detail(),0,-1,-1));
                    result=converted;nextCursor=p.cursor;morePages=!nextCursor.isEmpty()&&!nextCursor.equals(offset);
                }else if(comments){BiliCommunity.Comments p=((BiliSource)source).comments(id,next,offset,latest);result=p.rows;morePages=p.more;nextCursor=p.cursor;}
                else{BiliFeed.Page p=((BiliSource)source).channelVideos(id,next);result=p.items;morePages=p.more;nextCursor="";}
                a.runOnUiThread(()->{
                    if(!accept(token))return;
                    if(reset){rows.clear();seen.clear();}
                    for(Object r:result){String key=comments?((BiliCommunity.Comment)r).id:((BiliFeed.Item)r).id;if(rows.size()<400&&seen.add(key))rows.add(r);}
                    page=next;cursor=nextCursor;hasMore=morePages&&rows.size()<400;loaded=true;retryReset=false;finish();
                    renderCount();
                    more.setText("Tải thêm");more.setVisibility(hasMore?View.VISIBLE:View.GONE);more.setEnabled(hasMore);adapter.notifyDataSetChanged();
                    if(reset)list.restore(0,0);scheduleTranslation();
                });
                if(!comments&&reset)try{
                    long count=((BiliSource)source).followers(id);
                    ui.post(()->{if(!closed&&token==generation&&scope.equals(accountScope())){followers=count;renderCount();}});
                }catch(Exception ignored){}
            }catch(Exception ex){a.runOnUiThread(()->{
                if(!accept(token))return;
                finish();retryReset=reset;status.setText("Không tải được · thử lại");more.setText("Thử lại");more.setVisibility(View.VISIBLE);more.setEnabled(true);
                BridgeLog.add((comments?"Bình luận":"Kênh")+" · "+ex.getClass().getSimpleName());
            });}finally{closeJob(source);}
        },comments?"bilidub-comments":"bilidub-channel").start();
    }
    private void renderCount(){
        String label=rows.isEmpty()?(comments?"Chưa có bình luận":"Chưa có video"):rows.size()+(comments?" bình luận":" video");
        status.setText(label+(followers<0?"":String.format(Locale.getDefault()," · %,d người theo dõi",followers)));
    }
    private boolean accept(int token){
        if(closed||token!=generation)return false;
        if(!scope.equals(accountScope())){finish();reset();return false;}
        return true;
    }
    private void finish(){loading=false;job=null;refresh.setEnabled(true);sort.setEnabled(true);}
    void setTranslationAllowed(java.util.function.BooleanSupplier allowed){translationAllowed=allowed;}
    void active(boolean value){
        if(isX&&!scope.equals(accountScope())){scope=accountScope();reset();active=false;}
        if(active==value)return;
        active=value;
        if(value){if(isX)show();else scheduleTranslation();}
        else {cancelTranslation();if(isX&&loading){cancel();finish();retryReset=!loaded;more.setText("Thử lại");more.setEnabled(true);more.setVisibility(View.VISIBLE);}}
    }
    private void cancelTranslation(){if(titles!=null){titles.cancel();titles=null;attempted.clear();}translationGeneration++;ui.removeCallbacks(translationTick);Softsub s=commentSource;if(s!=null)s.stop();commentSource=null;translating=false;if(!pendingComment.isEmpty())attempted.remove(pendingComment);pendingComment="";}
    private void scheduleTranslation(){if(active&&autoTranslate&&!closed){ui.removeCallbacks(translationTick);ui.postDelayed(translationTick,350);}}
    private void translateVisible(){
        if(closed||!active||!autoTranslate||!view.isShown()||translating||isX&&!scope.equals(accountScope()))return;
        if(!translationAllowed.getAsBoolean()){ui.postDelayed(translationTick,750);return;}
        String profile=TitleRepository.profile(a);if(!profile.equals(translationProfile)){translationProfile=profile;translated.clear();attempted.clear();originals.clear();adapter.notifyDataSetChanged();}
        if(!comments){translateUploads();return;}
        BiliCommunity.Comment target=null;
        for(int i=Math.max(0,list.first());i<=list.last()&&i<rows.size();i++){
            BiliCommunity.Comment r=(BiliCommunity.Comment)rows.get(i);if(!attempted.contains(r.id)&&!translated.containsKey(r.id)&&TitleRepository.needsTranslation(r.message,isX)&&r.message.length()<=1800){target=r;break;}
        }
        if(target==null)return;
        final BiliCommunity.Comment row=target;final int token=translationGeneration;final long epoch=FeedCache.epoch();final String scoped=scope,profileKey=profile;
        attempted.add(row.id);pendingComment=row.id;translating=true;
        new Thread(()->{String result=null;Softsub source=null;
            try{Settings config=Settings.load(a.getFilesDir());if(!config.translate||!TitleRepository.supported(config,row.message,isX))return;
                String key=CueContext.hash("community-comment-v1",scoped,profileKey,row.message);result=FeedCache.title(a,key);
                if(result==null){if(token!=translationGeneration)return;String secret=ApiSecret.read(a,config);source=new Softsub(config,secret);commentSource=source;if(token!=translationGeneration)return;
                    result=source.comments(new JSONArray().put(row.message)).getString(0).trim();if(result.isEmpty()||result.length()>4000)result=null;
                    if(result!=null&&FeedCache.usable(epoch))FeedCache.title(a,key,result,epoch);}
            }catch(Exception e){BridgeLog.add("Dịch bình luận · "+e.getClass().getSimpleName());}
            finally{if(source!=null)source.stop();final String value=result;ui.post(()->{if(token!=translationGeneration||closed)return;commentSource=null;translating=false;pendingComment="";
                if(value!=null&&scope.equals(scoped)&&(!isX||scope.equals(accountScope()))&&FeedCache.usable(epoch)&&profileKey.equals(TitleRepository.profile(a))){translated.put(row.id,value);adapter.notifyDataSetChanged();}scheduleTranslation();});}
        },"bilidub-comment-translation").start();
    }
    private void translateUploads(){
        if(!TitleRepository.enabled(a)||titles!=null)return;
        List<BiliFeed.Item> batch=new ArrayList<>();
        for(int i=Math.max(0,list.first());i<=list.last()&&i<rows.size();i++){
            BiliFeed.Item item=(BiliFeed.Item)rows.get(i);
            if(!translated.containsKey(item.id)&&TitleRepository.needsTranslation(item)&&attempted.add(item.id))batch.add(item);
        }
        if(batch.isEmpty())return;
        TitleRepository.Job current=new TitleRepository.Job();titles=current;
        long epoch=FeedCache.epoch();String profile=translationProfile;
        new Thread(()->current.run(a.getApplicationContext(),batch,new TitleRepository.Result(){
            public void batch(Map<String,String> values){ui.post(()->{
                if(current==titles&&active&&!closed&&FeedCache.usable(epoch)&&scope.equals(accountScope())&&TitleRepository.enabled(a)&&profile.equals(TitleRepository.profile(a))){
                    translated.putAll(values);adapter.notifyDataSetChanged();
                }
            });}
            public void done(String error){ui.post(()->{if(current==titles){titles=null;scheduleTranslation();}});}
        }),"channel-titles").start();
    }
    void close(){closed=true;cancel();cancelTranslation();}
    private final class Adapter extends BaseAdapter {
        public int getCount(){return rows.size();}
        public Object getItem(int i){return rows.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            if(comments){
                LinearLayout row;
                if(old==null){row=new LinearLayout(a);row.setOrientation(1);row.setPadding(dp(16),dp(14),dp(16),dp(14));for(int n=0;n<4;n++){TextView t=new TextView(a);t.setTextSize(n==1?16:13);
                    if(n==0){t.setTypeface(null,android.graphics.Typeface.BOLD);t.setTextColor(UiStyle.accent(a));}
                    if(n==1)t.setLineSpacing(dp(3),1);
                    if(n==2)t.setAlpha(.72f);
                    if(n==3){t.setMinHeight(dp(44));t.setGravity(Gravity.CENTER_VERTICAL);}
                    if(n<2)TextActions.bind(a,t);t.setPadding(0,n==0?0:dp(4),0,0);row.addView(t);}}else row=(LinearLayout)old;
                BiliCommunity.Comment r=(BiliCommunity.Comment)rows.get(i);
                ((TextView)row.getChildAt(0)).setText(r.user);
                String translatedText=autoTranslate?translated.get(r.id):null;boolean original=originals.contains(r.id);
                ((TextView)row.getChildAt(1)).setText(translatedText!=null&&!original?translatedText:r.message);
                TextView switchText=(TextView)row.getChildAt(3);switchText.setTextColor(UiStyle.accent(a));switchText.setText(original?"Xem bản dịch":"Xem bản gốc");switchText.setVisibility(translatedText==null?View.GONE:View.VISIBLE);switchText.setOnClickListener(v->{if(!originals.add(r.id))originals.remove(r.id);notifyDataSetChanged();});
                String date=r.time>0?new java.text.SimpleDateFormat("d/M/yyyy",Locale.ROOT).format(new Date(r.time*1000))+" · ":"";
                TextView stats=(TextView)row.getChildAt(2);stats.setVisibility(r.likes<0?View.GONE:View.VISIBLE);stats.setText(date+r.likes+" thích"+(r.replies>0?" · "+r.replies+" trả lời":""));
                return row;
            }
            LinearLayout row;
            if(old==null){row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(8),dp(8),dp(8),dp(8));ImageView image=new ImageView(a);image.setScaleType(ImageView.ScaleType.CENTER_CROP);UiStyle.thumb(image);row.addView(image,new LinearLayout.LayoutParams(dp(112),dp(63)));TextView text=new TextView(a);text.setTextSize(14);text.setPadding(dp(10),0,0,0);text.setMaxLines(4);TextActions.bind(a,text);text.setOnClickListener(v->{
                    View item=list.findContainingItemView(v);if(item!=null)item.performClick();
                });LinearLayout meta=new LinearLayout(a);meta.setOrientation(1);meta.addView(text);
                TextView link=new TextView(a);link.setFocusable(false);link.setTextSize(12);link.setTextColor(UiStyle.accent(a));link.setPadding(dp(10),dp(6),0,dp(6));meta.addView(link);
                row.addView(meta,new LinearLayout.LayoutParams(0,-2,1));}else row=(LinearLayout)old;
            BiliFeed.Item r=(BiliFeed.Item)rows.get(i);LinearLayout meta=(LinearLayout)row.getChildAt(1);
            String translation=TitleRepository.enabled(a)?translated.get(r.id):null;boolean original=originals.contains(r.id);
            ((TextView)meta.getChildAt(0)).setText((translation!=null&&!original?translation:r.title)+"\n"+r.detail());
            TextView link=(TextView)meta.getChildAt(1);link.setVisibility(translation==null?View.GONE:View.VISIBLE);
            link.setText(original?"Xem bản dịch":"Xem bản gốc");link.setOnClickListener(v->{if(!originals.add(r.id))originals.remove(r.id);notifyDataSetChanged();});
            CoverLoader.bind((ImageView)row.getChildAt(0),r.cover,FeedCache.epoch());return row;
        }
    }
}

