package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Retained, lazy list for video comments or channel uploads. Network work never uses the MPV worker. */
final class CommunityPanel {
    final LinearLayout view;
    private final Activity a;
    private final boolean comments;
    private final String id;
    private final Consumer<String> open;
    private final ListView list;
    private final TextView status;
    private final Button more,refresh,sort;
    private final ArrayList<Object> rows=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();
    private final Adapter adapter=new Adapter();
    private BiliSource job;
    private String scope="",cursor="";
    private int generation,page;
    private boolean loaded,loading,closed,hasMore=true,newest,retryReset;
    CommunityPanel(Activity a,boolean comments,String id,Consumer<String> open){
        this.a=a;this.comments=comments;this.id=id;this.open=open;
        view=new LinearLayout(a);view.setOrientation(LinearLayout.VERTICAL);view.setBackgroundColor(UiStyle.bg(a));
        LinearLayout bar=new LinearLayout(a);bar.setGravity(Gravity.CENTER_VERTICAL);
        status=new TextView(a);status.setTextSize(12);status.setPadding(dp(8),0,dp(4),0);bar.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        sort=button("Nổi bật",()->{newest=!newest;sortLabel();resetAndLoad();});if(comments)bar.addView(sort,new LinearLayout.LayoutParams(-2,dp(42)));
        refresh=button("Làm mới",this::resetAndLoad);bar.addView(refresh,new LinearLayout.LayoutParams(-2,dp(42)));
        view.addView(bar);
        list=new ListView(a);list.setDividerHeight(dp(1));more=button("Tải thêm",()->load(retryReset));
        list.addFooterView(more,null,false);list.setAdapter(adapter);
        view.addView(list,new LinearLayout.LayoutParams(-1,0,1));more.setVisibility(View.GONE);
        if(!comments)list.setOnItemClickListener((parent,v,pos,item)->{
            if(!closed&&pos>=0&&pos<rows.size())open.accept(((BiliFeed.Item)rows.get(pos)).url());
        });
    }
    private int dp(int n){return UiStyle.dp(a,n);}
    private Button button(String name,Runnable action){Button b=new Button(a);b.setAllCaps(false);b.setText(name);b.setTextSize(13);b.setMinWidth(0);b.setMinimumWidth(0);b.setOnClickListener(v->action.run());return b;}
    private void sortLabel(){sort.setText(newest?"Mới nhất":"Nổi bật");}
    private void cancel(){generation++;if(job!=null){job.close();job=null;}loading=false;}
    private void reset(){cancel();loaded=false;rows.clear();seen.clear();page=0;cursor="";hasMore=true;retryReset=false;adapter.notifyDataSetChanged();more.setVisibility(View.GONE);}
    void show(){
        if(closed)return;String next=BiliAccountStore.feedScope(a);
        if(!scope.equals(next)){scope=next;reset();}
        if(!loaded&&!loading)load(true);
    }
    private void resetAndLoad(){if(closed)return;scope=BiliAccountStore.feedScope(a);reset();load(true);}
    private void load(boolean reset){
        if(closed||loading||!hasMore)return;
        if(!scope.equals(BiliAccountStore.feedScope(a))){show();return;}
        if(id==null||!id.matches("[1-9][0-9]{0,19}")){status.setText("Chưa có dữ liệu");refresh.setEnabled(false);return;}
        final int token=++generation,next=reset?1:page+1;final String offset=reset?"":cursor;final boolean latest=newest;
        loading=true;refresh.setEnabled(false);sort.setEnabled(false);more.setEnabled(false);status.setText("Đang tải…");BiliSource source=new BiliSource(a);job=source;
        new Thread(()->{
            try{
                final List<?> result;final boolean morePages;final String nextCursor;
                if(comments){BiliCommunity.Comments p=source.comments(id,next,offset,latest);result=p.rows;morePages=p.more;nextCursor=p.cursor;}
                else{BiliFeed.Page p=source.channelVideos(id,next);result=p.items;morePages=p.more;nextCursor="";}
                a.runOnUiThread(()->{
                    if(!accept(token))return;
                    if(reset){rows.clear();seen.clear();}
                    for(Object r:result){String key=comments?((BiliCommunity.Comment)r).id:((BiliFeed.Item)r).id;if(rows.size()<400&&seen.add(key))rows.add(r);}
                    page=next;cursor=nextCursor;hasMore=morePages&&rows.size()<400;loaded=true;retryReset=false;finish();
                    status.setText(rows.isEmpty()?(comments?"Chưa có bình luận":"Chưa có video"):rows.size()+(comments?" bình luận":" video"));
                    more.setText("Tải thêm");more.setVisibility(hasMore?View.VISIBLE:View.GONE);more.setEnabled(hasMore);adapter.notifyDataSetChanged();
                    if(reset)list.setSelection(0);
                });
            }catch(Exception ex){a.runOnUiThread(()->{
                if(!accept(token))return;
                finish();retryReset=reset;status.setText("Không tải được · thử lại");more.setText("Thử lại");more.setVisibility(View.VISIBLE);more.setEnabled(true);
                BridgeLog.add((comments?"Bình luận":"Kênh")+" · "+ex.getClass().getSimpleName());
            });}finally{source.close();}
        },comments?"bilidub-comments":"bilidub-channel").start();
    }
    private boolean accept(int token){
        if(closed||token!=generation)return false;
        if(!scope.equals(BiliAccountStore.feedScope(a))){finish();reset();return false;}
        return true;
    }
    private void finish(){loading=false;job=null;refresh.setEnabled(true);sort.setEnabled(true);}
    void close(){closed=true;cancel();}
    private final class Adapter extends BaseAdapter {
        public int getCount(){return rows.size();}
        public Object getItem(int i){return rows.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            if(comments){
                LinearLayout row;
                if(old==null){row=new LinearLayout(a);row.setOrientation(1);row.setPadding(dp(10),dp(10),dp(10),dp(10));for(int n=0;n<3;n++){TextView t=new TextView(a);t.setTextSize(n==1?14:12);if(n!=1)t.setAlpha(.72f);t.setPadding(0,n==0?0:dp(4),0,0);row.addView(t);}}else row=(LinearLayout)old;
                BiliCommunity.Comment r=(BiliCommunity.Comment)rows.get(i);
                ((TextView)row.getChildAt(0)).setText(r.user);
                ((TextView)row.getChildAt(1)).setText(r.message);
                String date=r.time>0?new java.text.SimpleDateFormat("d/M/yyyy",Locale.ROOT).format(new Date(r.time*1000))+" · ":"";
                ((TextView)row.getChildAt(2)).setText(date+r.likes+" thích"+(r.replies>0?" · "+r.replies+" trả lời":""));
                return row;
            }
            LinearLayout row;
            if(old==null){row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(8),dp(8),dp(8),dp(8));ImageView image=new ImageView(a);image.setScaleType(ImageView.ScaleType.CENTER_CROP);UiStyle.thumb(image);row.addView(image,new LinearLayout.LayoutParams(dp(112),dp(63)));TextView text=new TextView(a);text.setTextSize(14);text.setPadding(dp(10),0,0,0);text.setMaxLines(4);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));}else row=(LinearLayout)old;
            BiliFeed.Item r=(BiliFeed.Item)rows.get(i);((TextView)row.getChildAt(1)).setText(r.title+(r.duration.isEmpty()?"":"\n"+r.duration));CoverLoader.bind((ImageView)row.getChildAt(0),r.cover,FeedCache.epoch());return row;
        }
    }
}
