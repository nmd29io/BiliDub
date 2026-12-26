package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** One paginated video list for X Explore and related author videos.
 * The wrapper owns search/account controls; this panel owns rows, requests and lifecycle.
 */
final class XVideoPanel {
    final LinearLayout view;
    private final Activity host;
    private final boolean related;
    private final XTimeline.Mode initialMode;
    private final PullRefreshLayout pull;
    private final String excludedStatus;
    private final int limit;
    private final ListView list;
    private final TextView status;
    private final Button more,refresh;
    private final PlayerIconButton layout;
    private final XVideoRows adapter;
    private final List<XTimeline.Row> rows=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();
    private XTimeline.Mode mode;
    private String query,cursor="",scope="";
    private boolean active,loaded,closed;
    private XSource job;

    XVideoPanel(Activity host,XTimeline.Mode initial,Consumer<XTimeline.Row> select){
        this(host,null,null,null,initial,select);
    }
    XVideoPanel(Activity host,NativeMedia media,View header,LinearLayout heading,Consumer<String> open){
        this(host,header,heading,media,XTimeline.Mode.PROFILE,row->open.accept(row.url));
    }
    private XVideoPanel(Activity host,View header,LinearLayout heading,NativeMedia media,XTimeline.Mode initial,Consumer<XTimeline.Row> select){
        this.host=host;related=media!=null;limit=related?300:500;
        String[] id=related?XSource.identity(media.videoId.url()):null;
        excludedStatus=id==null?"":id[0];
        mode=initialMode=initial;query=related?media.xHandle:"";
        view=new LinearLayout(host);view.setOrientation(1);view.setBackgroundColor(UiStyle.bg(host));
        if(heading==null){heading=new LinearLayout(host);heading.setGravity(Gravity.CENTER_VERTICAL);view.addView(heading);}
        list=new ListView(host);list.setDividerHeight(dp(1));list.setNestedScrollingEnabled(true);
        if(header!=null)list.addHeaderView(header,null,false);
        LinearLayout footer=new LinearLayout(host);footer.setOrientation(1);
        status=new TextView(host);status.setTextSize(related?12:13);status.setPadding(dp(5),dp(6),dp(5),dp(6));
        if(related)footer.addView(status);else heading.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout buttons=new LinearLayout(host);
        refresh=button("Làm mới",()->load(true));more=button("Tải thêm",()->load(false));more.setVisibility(View.GONE);
        buttons.addView(refresh);buttons.addView(more);footer.addView(buttons);list.addFooterView(footer,null,false);
        adapter=new XVideoRows(host,list,rows,related?VideoRows.RELATED:VideoRows.EXPLORE,i->{if(active&&scope.equals(XSessionStore.scope(host))&&i>=0&&i<rows.size())select.accept(rows.get(i));});
        layout=adapter.chooser(related?"Video liên quan":"Khám phá");heading.addView(layout,new LinearLayout.LayoutParams(dp(44),dp(44)));
        pull=related?null:new PullRefreshLayout(host,list,()->active&&!closed&&job==null,()->load(true));
        view.addView(pull==null?list:pull,new LinearLayout.LayoutParams(-1,0,1));
    }
    XTimeline.Mode mode(){return mode;}
    void message(String text){status.setText(text);}
    void inset(int px){list.setClipToPadding(false);list.setPadding(0,0,0,px);}
    void select(XTimeline.Mode value,String text){
        if(closed||related)return;
        prepareScope();mode=value;query=text;updateLayout();
        if(active)load(true);else clear();
    }
    private void updateLayout(){
        boolean accounts=mode==XTimeline.Mode.PEOPLE_SEARCH;
        layout.setVisibility(accounts?View.GONE:View.VISIBLE);adapter.accounts(accounts);
    }
    boolean prepareScope(){
        String next=XSessionStore.scope(host);
        if(next.equals(scope))return false;
        scope=next;clear();message("");
        if(!related){mode=initialMode;query="";updateLayout();}
        return true;
    }
    void active(boolean value){
        if(closed)return;
        prepareScope();
        if(active==value&&(!value||loaded||job!=null))return;
        active=value;adapter.active(value);
        if(value){if(!loaded)load(true);}
        else {if(job!=null){cancel();message(rows.isEmpty()?"Đã dừng tải · chạm Làm mới":"Đã dừng tải thêm");}finish();}
    }
    private void clear(){cancel();rows.clear();seen.clear();cursor="";loaded=false;adapter.reset();buttons();}
    private void cancel(){XSource previous=job;job=null;if(previous!=null)previous.close();}
    private void finish(){buttons();if(pull!=null)pull.finish();}
    private void buttons(){refresh.setEnabled(true);more.setEnabled(true);more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);}
    private boolean current(XSource source,String session){return !closed&&active&&job==source&&scope.equals(session)&&session.equals(XSessionStore.scope(host));}
    private void load(boolean reset){
        if(closed||!active||!reset&&(job!=null||cursor.isEmpty()))return;
        if(prepareScope()){reset=true;adapter.active(true);}
        if(reset)clear();
        if((mode==XTimeline.Mode.VIDEO_SEARCH||mode==XTimeline.Mode.PEOPLE_SEARCH)&&query.isEmpty()){
            loaded=true;message("Nhập từ khóa hoặc @tài khoản để tìm kiếm.");finish();return;
        }
        if(mode!=XTimeline.Mode.PROFILE&&!XSessionStore.present(host)){
            loaded=true;message("Guest · mở link công khai hoặc nhập @tài khoản. Đăng nhập để xem feed và tìm kiếm.");finish();return;
        }
        if(mode==XTimeline.Mode.PROFILE&&query.isEmpty()){loaded=true;message("Chưa xác định được tác giả.");finish();return;}
        final String next=cursor,sessionScope=scope,q=query;final XTimeline.Mode requestMode=mode;
        final XSource source;
        try{source=new XSource(XSessionStore.read(host));}
        catch(Exception e){message("X · không đọc được phiên · đăng nhập lại");loaded=true;finish();return;}
        job=source;refresh.setEnabled(false);more.setVisibility(View.GONE);message("Đang tải…");
        new Thread(()->{
            try(XSource ignored=source){
                XTimeline.Page page=source.browse(requestMode,q,next);
                host.runOnUiThread(()->{
                    if(!current(source,sessionScope))return;
                    job=null;loaded=true;
                    for(XTimeline.Row row:page.rows){
                        if(rows.size()>=limit)break;
                        if(related){String[] id=XSource.identity(row.url);if(id!=null&&excludedStatus.equals(id[0]))continue;}
                        if(seen.add(row.key()))rows.add(row);
                    }
                    cursor=rows.size()>=limit||next.equals(page.cursor)?"":page.cursor;
                    message(rows.size()+(related?" video khác của @"+q:requestMode==XTimeline.Mode.PEOPLE_SEARCH?" tài khoản":" video")+
                        (page.rows.isEmpty()?" · trang này không có kết quả phù hợp":""));
                    adapter.rowsChanged();finish();
                });
            }catch(Exception e){host.runOnUiThread(()->{
                if(!current(source,sessionScope))return;
                job=null;loaded=true;String detail=e.getMessage();
                message(detail!=null&&detail.startsWith("X · ")?detail:"X · không tải được · "+e.getClass().getSimpleName());finish();
            });}
        },"x-video-list").start();
    }
    /** The list keeps ownership of scrolling; one size change per vertical gesture. */
    void portraitCollapse(Consumer<Boolean> resize){portraitCollapse(list,resize);}
    static void portraitCollapse(ListView list,Consumer<Boolean> resize){
        final float[] point=new float[2];final boolean[] state=new boolean[2];
        list.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:point[0]=e.getRawX();point[1]=e.getRawY();state[0]=!list.canScrollVertically(-1);state[1]=false;break;
                case MotionEvent.ACTION_POINTER_DOWN:state[1]=true;break;
                case MotionEvent.ACTION_MOVE:
                    float dx=e.getRawX()-point[0],dy=e.getRawY()-point[1];
                    int direction=GesturePolicy.portraitContentResize(dx,dy,Math.round(36*list.getResources().getDisplayMetrics().density),state[0]);
                    if(!state[1]&&direction!=0){state[1]=true;resize.accept(direction>0);}
                    break;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:state[1]=true;break;
            }
            return false;
        });
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable run){Button b=new Button(host);b.setText(label);b.setAllCaps(false);b.setTextSize(13);b.setOnClickListener(v->run.run());return b;}
    void close(){if(closed)return;closed=true;cancel();rows.clear();seen.clear();adapter.reset();adapter.close();finish();}
}
