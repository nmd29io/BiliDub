package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Lazy, read-only X comments or other videos from the same public author. */
final class XVideoPanel {
    final LinearLayout view;
    private final Activity host;
    private final NativeMedia media;
    private final boolean comments;
    private final ListView list;
    private final TextView status;
    private final Button more,refresh;
    private final BaseAdapter adapter;
    private final ArrayList<XTimeline.Row> rows=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();
    private String scope="",cursor="";
    private int generation;
    private boolean active,loaded,closed;
    private XSource job;
    XVideoPanel(Activity host,NativeMedia media,boolean comments,View header,Consumer<String> open){
        this.host=host;this.media=media;this.comments=comments;
        view=new LinearLayout(host);view.setOrientation(1);view.setBackgroundColor(UiStyle.bg(host));
        list=new ListView(host);list.setDividerHeight(dp(1));list.setNestedScrollingEnabled(true);
        if(header!=null)list.addHeaderView(header,null,false);
        LinearLayout footer=new LinearLayout(host);footer.setOrientation(1);
        status=new TextView(host);status.setTextSize(12);status.setPadding(dp(8),dp(6),dp(8),dp(6));footer.addView(status);
        LinearLayout buttons=new LinearLayout(host);
        refresh=button("Làm mới",()->load(true));more=button("Tải thêm",()->load(false));more.setVisibility(View.GONE);
        buttons.addView(refresh);buttons.addView(more);footer.addView(buttons);list.addFooterView(footer,null,false);
        if(comments){
            adapter=new BaseAdapter(){
                public int getCount(){return rows.size();}
                public Object getItem(int i){return rows.get(i);}
                public long getItemId(int i){return i;}
                public View getView(int i,View old,ViewGroup parent){
                    TextView text=old instanceof TextView?(TextView)old:new TextView(host);
                    text.setTextSize(14);text.setPadding(dp(12),dp(10),dp(12),dp(10));text.setText(rows.get(i).label);return text;
                }
            };
        }else{
            java.util.function.IntConsumer select=i->{if(i>=0&&i<rows.size())open.accept(rows.get(i).url);};
            VideoRows videos=new VideoRows(host,VideoLayout.LIST,124,72,3,14,false,select,null){
                int size(){return rows.size();}
                Object entry(int i){return rows.get(i);}
                long stableId(int i){return rows.get(i).url.hashCode();}
                String title(int i){return rows.get(i).label.split("\\n",2)[0];}
                String detail(int i){String[] p=rows.get(i).label.split("\\n",2);return p.length==2?p[1]:"";}
                void cover(int i,ImageView target){if(active)CoverLoader.bind(target,rows.get(i).cover,FeedCache.epoch());else{target.setTag(null);target.setImageBitmap(FeedCovers.get(rows.get(i).cover));}}
            };
            adapter=videos;list.setOnItemClickListener((p,v,i,id)->videos.activate(i-list.getHeaderViewsCount(),false));
        }
        list.setAdapter(adapter);view.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    }
    /** The list keeps ownership of scrolling; one size change per vertical gesture. */
    void portraitCollapse(Consumer<Boolean> resize){
        final float[] point=new float[2];final boolean[] state=new boolean[2];
        list.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:point[0]=e.getRawX();point[1]=e.getRawY();state[0]=!list.canScrollVertically(-1);state[1]=false;break;
                case MotionEvent.ACTION_POINTER_DOWN:state[1]=true;break;
                case MotionEvent.ACTION_MOVE:
                    float dx=e.getRawX()-point[0],dy=e.getRawY()-point[1];
                    int direction=GesturePolicy.portraitContentResize(dx,dy,dp(36),state[0]);
                    if(!state[1]&&direction!=0){state[1]=true;resize.accept(direction>0);}
                    break;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:state[1]=true;break;
            }
            return false;
        });
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable run){Button b=new Button(host);b.setText(label);b.setAllCaps(false);b.setTextSize(13);b.setOnClickListener(v->run.run());return b;}
    void active(boolean value){
        if(closed)return;
        String next=XSessionStore.scope(host);
        if(!next.equals(scope)){scope=next;cancel();rows.clear();seen.clear();cursor="";loaded=false;adapter.notifyDataSetChanged();}
        if(active==value&&(!value||loaded||job!=null))return;
        active=value;if(!active){if(job!=null){cancel();status.setText("Đã dừng tải · chạm Làm mới");finish();}return;}if(!loaded)load(true);
    }
    private void cancel(){generation++;XSource old=job;job=null;if(old!=null)old.close();refresh.setEnabled(true);more.setEnabled(true);}
    private void load(boolean reset){
        if(!active||closed||job!=null||(!reset&&cursor.isEmpty()))return;
        if(comments&&!XSessionStore.present(host)){status.setText("Đăng nhập X trong Cài đặt hoặc Khám phá để xem bình luận.");loaded=true;return;}
        if(!comments&&media.xHandle.isEmpty()){status.setText("Chưa xác định được tác giả.");loaded=true;return;}
        if(reset){rows.clear();seen.clear();cursor="";adapter.notifyDataSetChanged();}
        final String next=cursor,requestScope=scope;
        final int token=++generation;final XSession session;
        try{session=XSessionStore.read(host);}catch(Exception e){status.setText("X · đăng nhập lại");return;}
        final String[] identity=XSource.identity(media.videoId.url());if(identity==null)return;
        XSource source=new XSource(session);job=source;refresh.setEnabled(false);more.setEnabled(false);status.setText("Đang tải…");
        new Thread(()->{
            try(XSource ignored=source){
                XTimeline.Page page=comments?source.comments(identity[0],next):source.browse(XTimeline.Mode.PROFILE,media.xHandle,next);
                host.runOnUiThread(()->{
                    if(!valid(token,requestScope))return;job=null;loaded=true;
                    for(XTimeline.Row r:page.rows){String[] id=XSource.identity(r.url);if(!comments&&id!=null&&id[0].equals(identity[0]))continue;if(rows.size()<300&&seen.add(r.url))rows.add(r);}
                    cursor=rows.size()>=300||next.equals(page.cursor)?"":page.cursor;
                    status.setText(rows.size()+(comments?" bình luận":" video khác của @"+media.xHandle));adapter.notifyDataSetChanged();finish();
                });
            }catch(Exception e){host.runOnUiThread(()->{if(!valid(token,requestScope))return;job=null;loaded=true;String msg=e.getMessage();status.setText(msg!=null&&msg.startsWith("X · ")?msg:"X · không tải được · "+e.getClass().getSimpleName());finish();});}
        },comments?"x-comments":"x-related").start();
    }
    private boolean valid(int token,String s){return active&&!closed&&token==generation&&s.equals(XSessionStore.scope(host));}
    private void finish(){refresh.setEnabled(true);more.setEnabled(true);more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);}
    void close(){closed=true;cancel();rows.clear();seen.clear();}
}
