package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.narration.ApiSecret;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;
import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.narration.Softsub;
import io.nmd29.wvttsbridge.shell.TextActions;
import io.nmd29.wvttsbridge.history_storage.TitleRepository;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.app.Activity;
import android.os.*;
import org.json.JSONArray;
import android.view.*;
import android.widget.*;
import java.util.*;

/** One retained comment list and translation controller for every platform. */
public final class CommunityPanel {
    public final LinearLayout view;
    private final Activity a;
    private final boolean isX;
    private final CatalogPort.Access catalog;
    private final String id;
    private final StreamList list;
    private final TextView status;
    private final Button more,refresh,sort,back;
    private String root="";private ThreadState parent;
    private final class ThreadState {final ArrayList<CatalogPort.Comment> items=new ArrayList<>(rows);final String offset=cursor,previousRoot=root;final int number=page,first=list.first();final boolean more=hasMore;}
    private final ArrayList<CatalogPort.Comment> rows=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();
    private final Adapter adapter=new Adapter();
    private AutoCloseable job;
    private String scope="",cursor="";
    private int generation,page;
    private boolean loaded,loading,closed,hasMore=true,newest,retryReset;
    private final Handler ui=new Handler(Looper.getMainLooper());private boolean active,autoTranslate=true,translating;
    private java.util.function.BooleanSupplier translationAllowed=()->true;
    private final Map<String,String> translated=new HashMap<>();private final Set<String> originals=new HashSet<>(),attempted=new HashSet<>(),manualShown=new HashSet<>(),requested=new LinkedHashSet<>();
    private String translationProfile="",pendingComment="";private volatile int translationGeneration;private volatile Softsub commentSource;
    private final Runnable translationTick=this::translateVisible;
    public CommunityPanel(Activity a,PlayerMediaView media){
        this.a=a;this.isX=media.isX();this.catalog=PlatformCatalog.access(a,isX?CatalogMode.Platform.X:CatalogMode.Platform.BILIBILI);
        id=media.postId();
        view=new LinearLayout(a);view.setOrientation(LinearLayout.VERTICAL);view.setBackgroundColor(UiStyle.bg(a));
        LinearLayout bar=new LinearLayout(a);bar.setGravity(Gravity.CENTER_VERTICAL);
        back=button("‹",this::closeReplies);back.setContentDescription("Quay lại bình luận");bar.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));back.setVisibility(View.GONE);
        status=UiStyle.textView(a);status.setTextSize(12);status.setPadding(dp(8),0,dp(4),0);bar.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        sort=button("Nổi bật",()->{newest=!newest;sortLabel();resetAndLoad();});if(!isX)bar.addView(sort,new LinearLayout.LayoutParams(-2,dp(42)));
        refresh=new io.nmd29.wvttsbridge.player_ui.PlayerIconButton(a,io.nmd29.wvttsbridge.player_ui.PlayerIconButton.REFRESH,"Làm mới bình luận");refresh.setTextColor(UiStyle.accent(a));refresh.setBackgroundColor(android.graphics.Color.TRANSPARENT);refresh.setOnClickListener(v->resetAndLoad());bar.addView(refresh,new LinearLayout.LayoutParams(dp(44),dp(44)));
        {io.nmd29.wvttsbridge.player_ui.PlayerIconButton translate=new io.nmd29.wvttsbridge.player_ui.PlayerIconButton(a,io.nmd29.wvttsbridge.player_ui.PlayerIconButton.TRANSLATE,"Tự dịch bình luận");translate.setTextColor(autoTranslate?UiStyle.accent(a):UiStyle.inactive(a));translate.crossed(!autoTranslate);translate.setBackgroundColor(android.graphics.Color.TRANSPARENT);translate.setOnClickListener(v->{autoTranslate=!autoTranslate;translate.setTextColor(autoTranslate?UiStyle.accent(a):UiStyle.inactive(a));translate.crossed(!autoTranslate);translate.setContentDescription(autoTranslate?"Tắt tự dịch bình luận":"Bật tự dịch bình luận");cancelTranslation();attempted.clear();adapter.notifyDataSetChanged();scheduleTranslation();});bar.addView(translate,new LinearLayout.LayoutParams(dp(44),dp(44)));}view.addView(bar);
        more=button("Tải thêm",()->load(retryReset));
        list=new StreamList(a,adapter,more,null);
        view.addView(list,new LinearLayout.LayoutParams(-1,0,1));more.setVisibility(View.GONE);
        list.addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener(){
            @Override public void onScrolled(androidx.recyclerview.widget.RecyclerView v,int dx,int dy){scheduleTranslation();}
            @Override public void onScrollStateChanged(androidx.recyclerview.widget.RecyclerView v,int state){if(state==0)scheduleTranslation();}
        });
    }
    private int dp(int n){return UiStyle.dp(a,n);}
    private Button button(String name,Runnable action){Button b=UiStyle.action(a);b.setPadding(dp(8),0,dp(8),0);b.setAllCaps(false);b.setText(name);b.setTextSize(13);b.setMinWidth(0);b.setMinimumWidth(0);b.setOnClickListener(v->action.run());return b;}
    private void sortLabel(){sort.setText(newest?"Mới nhất":"Nổi bật");}
    private String accountScope(){return (isX?"x:":"")+catalog.scope();}
    private static void closeJob(AutoCloseable source){if(source!=null)try{source.close();}catch(Exception ignored){}}
    private void cancel(){generation++;closeJob(job);job=null;loading=false;}
    public View contentList(){return list;}
    private void reset(){root="";parent=null;back.setVisibility(View.GONE);sort.setVisibility(isX?View.GONE:View.VISIBLE);cancel();cancelTranslation();translated.clear();originals.clear();attempted.clear();manualShown.clear();requested.clear();loaded=false;rows.clear();seen.clear();page=0;cursor="";hasMore=true;retryReset=false;refresh.setEnabled(true);sort.setEnabled(true);more.setEnabled(true);adapter.notifyDataSetChanged();more.setVisibility(View.GONE);}
    public void show(){
        if(closed)return;active=true;String next=accountScope();
        if(!scope.equals(next)){scope=next;reset();}
        if(!loaded&&!loading)load(true);scheduleTranslation();
    }
    private void resetAndLoad(){if(closed)return;if(!scope.equals(accountScope())){scope=accountScope();reset();}cancel();cancelTranslation();hasMore=true;load(true);}
    private void openReplies(CatalogPort.Comment row){
        if(!root.isEmpty()||!active||row.replies<=0||!row.id.matches("[1-9][0-9]{0,19}"))return;
        cancel();cancelTranslation();parent=new ThreadState();root=row.id;rows.clear();seen.clear();page=0;cursor="";hasMore=true;loaded=false;back.setVisibility(View.VISIBLE);sort.setVisibility(View.GONE);adapter.notifyDataSetChanged();load(true);
    }
    private void closeReplies(){
        if(parent==null)return;cancel();cancelTranslation();ThreadState old=parent;parent=null;root=old.previousRoot;rows.clear();rows.addAll(old.items);seen.clear();for(CatalogPort.Comment r:rows)seen.add(r.id);
        cursor=old.offset;page=old.number;hasMore=old.more;loaded=true;retryReset=false;back.setVisibility(View.GONE);sort.setVisibility(isX?View.GONE:View.VISIBLE);finish();renderCount();more.setText("Tải thêm");more.setVisibility(hasMore?View.VISIBLE:View.GONE);more.setEnabled(hasMore);adapter.notifyDataSetChanged();list.restore(Math.max(0,old.first),0);scheduleTranslation();
    }
    private void load(boolean reset){
        if(closed||loading||!hasMore||!active)return;
        if(!scope.equals(accountScope())){show();return;}
        if(id==null||!id.matches("[1-9][0-9]{0,19}")){status.setText("Chưa có dữ liệu");refresh.setEnabled(false);return;}
        if(isX&&!catalog.signedIn()){status.setText("Đăng nhập X trong Cài đặt hoặc Khám phá để xem bình luận.");loaded=true;return;}
        final int token=++generation,next=reset?1:page+1;final String offset=reset?"":cursor;final boolean latest=newest;final String selectedRoot=root;
        loading=true;refresh.setEnabled(false);sort.setEnabled(false);more.setEnabled(false);UiStyle.status(status,"Đang tải…");
        final CatalogPort source;
        try{source=catalog.open();}
        catch(Exception e){finish();status.setText("X · không đọc được phiên · đăng nhập lại");return;}
        job=source;
        new Thread(()->{
            try{
                CatalogPort.Comments response=selectedRoot.isEmpty()?source.comments(id,next,offset,latest):source.replies(id,selectedRoot,next,offset);
                final List<CatalogPort.Comment> result=response.rows;final boolean morePages=response.more;final String nextCursor=response.cursor;
                a.runOnUiThread(()->{
                    if(!accept(token))return;
                    if(reset){rows.clear();seen.clear();}
                    for(CatalogPort.Comment r:result)if(rows.size()<400&&seen.add(r.id))rows.add(r);
                    page=next;cursor=nextCursor;hasMore=morePages&&rows.size()<400;loaded=true;retryReset=false;finish();
                    renderCount();
                    more.setText("Tải thêm");more.setVisibility(hasMore?View.VISIBLE:View.GONE);more.setEnabled(hasMore);adapter.notifyDataSetChanged();
                    if(reset)list.restore(0,0);scheduleTranslation();
                });
            }catch(Exception ex){a.runOnUiThread(()->{
                if(!accept(token))return;
                finish();retryReset=reset;status.setText("Không tải được · thử lại");more.setText("Thử lại");more.setVisibility(View.VISIBLE);more.setEnabled(true);
                BridgeLog.add("Bình luận · "+ex.getClass().getSimpleName());
            });}finally{closeJob(source);}
        },"bilidub-comments").start();
    }
    private void renderCount(){
        status.setText(rows.isEmpty()?(root.isEmpty()?"Chưa có bình luận":"Chưa có câu trả lời"):rows.size()+(root.isEmpty()?" bình luận":" câu trả lời"));
    }
    private boolean accept(int token){
        if(closed||!active||token!=generation)return false;
        if(!scope.equals(accountScope())){finish();reset();return false;}
        return true;
    }
    private void finish(){UiStyle.busy(status,false,"");loading=false;job=null;refresh.setEnabled(true);sort.setEnabled(true);}
    public void setTranslationAllowed(java.util.function.BooleanSupplier allowed){translationAllowed=allowed;}
    public void active(boolean value){
        if(!scope.equals(accountScope())){scope=accountScope();reset();active=false;}
        if(active==value)return;
        active=value;
        if(value){show();}
        else {cancelTranslation();if(loading){cancel();finish();retryReset=!loaded;more.setText("Thử lại");more.setEnabled(true);more.setVisibility(View.VISIBLE);}}
    }
    private void cancelTranslation(){translationGeneration++;ui.removeCallbacks(translationTick);Softsub s=commentSource;if(s!=null)s.stop();commentSource=null;translating=false;if(!pendingComment.isEmpty())attempted.remove(pendingComment);pendingComment="";}
    private void scheduleTranslation(){if(active&&(autoTranslate||!requested.isEmpty())&&!closed){ui.removeCallbacks(translationTick);ui.postDelayed(translationTick,350);}}
    private void translateVisible(){
        if(closed||!active||(!autoTranslate&&requested.isEmpty())||!view.isShown()||translating||!scope.equals(accountScope()))return;
        if(!translationAllowed.getAsBoolean()){ui.postDelayed(translationTick,750);return;}
        String profile=TitleRepository.profile(a);if(!profile.equals(translationProfile)){translationProfile=profile;translated.clear();attempted.clear();originals.clear();adapter.notifyDataSetChanged();}
        CatalogPort.Comment target=null;
        boolean manual=!requested.isEmpty();
        if(manual){for(CatalogPort.Comment r:rows)if(requested.contains(r.id)){target=r;break;}}
        else for(int i=Math.max(0,list.first());i<=list.last()&&i<rows.size();i++){
            CatalogPort.Comment r=(CatalogPort.Comment)rows.get(i);if(!attempted.contains(r.id)&&!translated.containsKey(r.id)&&TitleRepository.needsTranslation(r.message,isX)&&r.message.length()<=1800){target=r;break;}
        }
        if(target==null)return;
        final CatalogPort.Comment row=target;final int token=translationGeneration;final long epoch=FeedCache.epoch();final String scoped=scope,profileKey=profile;
        attempted.add(row.id);pendingComment=row.id;translating=true;
        new Thread(()->{String result=null;Softsub source=null;
            try{Settings config=manual?Settings.manual(a.getFilesDir()):Settings.online(a.getFilesDir(),false);if(!config.translate||!TitleRepository.supported(config,row.message,isX))return;
                String key=CueContext.hash("community-comment-v1",scoped,profileKey,row.message);result=FeedCache.title(a,key);
                if(result==null){if(token!=translationGeneration)return;String secret=ApiSecret.read(a,config);source=new Softsub(config,secret);commentSource=source;if(token!=translationGeneration)return;
                    result=source.comments(new JSONArray().put(row.message)).getString(0).trim();if(result.isEmpty()||result.length()>4000)result=null;
                    if(result!=null&&FeedCache.usable(epoch))FeedCache.title(a,key,result,epoch);}
            }catch(Exception e){BridgeLog.add("Dịch bình luận · "+e.getClass().getSimpleName());}
            finally{if(source!=null)source.stop();final String value=result;ui.post(()->{if(token!=translationGeneration||closed)return;commentSource=null;translating=false;pendingComment="";requested.remove(row.id);
                if(value!=null&&scope.equals(scoped)&&scope.equals(accountScope())&&FeedCache.usable(epoch)&&profileKey.equals(TitleRepository.profile(a))){translated.put(row.id,value);}adapter.notifyDataSetChanged();scheduleTranslation();});}
        },"bilidub-comment-translation").start();
    }
    public void close(){closed=true;cancel();cancelTranslation();}
    private final class Adapter extends BaseAdapter {
        public int getCount(){return rows.size();}
        public Object getItem(int i){return rows.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
                LinearLayout row;
                if(old==null){row=new LinearLayout(a);row.setOrientation(1);row.setPadding(dp(12),dp(8),dp(12),dp(8));for(int n=0;n<4;n++){TextView t=UiStyle.textView(a);t.setTextSize(n==1?14:12);
                    if(n==0){t.setTypeface(null,android.graphics.Typeface.BOLD);t.setTextColor(UiStyle.accent(a));}
                    if(n==1)t.setLineSpacing(dp(3),1);
                    if(n==2)t.setAlpha(.72f);
                    if(n==3){t.setMinHeight(dp(32));t.setGravity(Gravity.CENTER_VERTICAL);}
                    if(n<2)TextActions.bind(a,t);t.setPadding(0,n==0?0:dp(4),0,0);row.addView(t);}}else row=(LinearLayout)old;
                CatalogPort.Comment r=(CatalogPort.Comment)rows.get(i);
                ((TextView)row.getChildAt(0)).setText(r.user);
                String translatedText=autoTranslate||manualShown.contains(r.id)?translated.get(r.id):null;boolean original=originals.contains(r.id);
                ((TextView)row.getChildAt(1)).setText(translatedText!=null&&!original?translatedText:r.message);
                TextView switchText=(TextView)row.getChildAt(3);switchText.setTextColor(UiStyle.accent(a));boolean eligible=TitleRepository.needsTranslation(r.message,isX)&&r.message.length()<=1800;boolean pending=requested.contains(r.id);UiStyle.busy(switchText,pending,"Đang dịch bình luận");switchText.setText(pending?"":translatedText==null?"Dịch":original?"Bản dịch":"Bản gốc");switchText.setVisibility(eligible||translatedText!=null?View.VISIBLE:View.GONE);switchText.setOnClickListener(v->{if(translatedText==null){manualShown.add(r.id);if(!translated.containsKey(r.id)){requested.add(r.id);attempted.remove(r.id);}originals.remove(r.id);scheduleTranslation();}else if(!originals.add(r.id))originals.remove(r.id);notifyDataSetChanged();});
                String date=r.time>0?new java.text.SimpleDateFormat("d/M/yyyy",Locale.ROOT).format(new Date(r.time*1000))+" · ":"";
                TextView stats=(TextView)row.getChildAt(2);boolean canReply=root.isEmpty()&&r.replies>0;stats.setVisibility(r.likes<0&&!canReply?View.GONE:View.VISIBLE);stats.setText(date+(r.likes>=0?r.likes+" thích":"")+(canReply?" · Xem "+r.replies+" trả lời ›":""));stats.setTextColor(canReply?UiStyle.accent(a):UiStyle.secondary(a));stats.setOnClickListener(canReply?v->openReplies(r):null);stats.setClickable(canReply);
                return row;
        }
    }
}
