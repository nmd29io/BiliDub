package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Native video-only X explorer; session changes invalidate rows and in-flight requests. */
final class XProfilePanel {
    final LinearLayout view;
    private final Activity host;
    private final EditText handle;
    private final TextView status;
    private final Button more,account,forYou,following;
    private final ListView list;
    private final BaseAdapter adapter;
    private final ArrayList<XTimeline.Row> rows=new ArrayList<>();
    private final HashSet<String> seen=new HashSet<>();
    private XSource job;
    private int generation;
    private String current="",cursor="",scope="";
    private XTimeline.Mode mode=XTimeline.Mode.FOR_YOU;
    private boolean active,loaded;
    XProfilePanel(Activity a,Consumer<String> open){
        host=a;view=new LinearLayout(a);view.setOrientation(1);view.setPadding(dp(12),0,dp(12),dp(4));view.setBackgroundColor(UiStyle.bg(a));
        LinearLayout tabs=new LinearLayout(a);tabs.setGravity(Gravity.CENTER_VERTICAL);
        forYou=button("Dành cho bạn",()->switchMode(XTimeline.Mode.FOR_YOU));following=button("Đang theo dõi",()->switchMode(XTimeline.Mode.FOLLOWING));
        tabs.addView(forYou,new LinearLayout.LayoutParams(0,-2,1));tabs.addView(following,new LinearLayout.LayoutParams(0,-2,1));account=button("Đăng nhập",this::account);tabs.addView(account);view.addView(tabs);
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
        handle=new EditText(a);handle.setSingleLine(true);handle.setTextSize(15);handle.setHint("Từ khóa hoặc @tài khoản");handle.setImeOptions(EditorInfo.IME_ACTION_SEARCH);row.addView(handle,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(button("Tìm",this::search));view.addView(row);
        handle.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEARCH){search();return true;}return false;});
        status=new TextView(a);status.setTextSize(13);status.setPadding(dp(5),dp(6),dp(5),dp(6));view.addView(status);
        list=new ListView(a);list.setNestedScrollingEnabled(true);list.setDividerHeight(dp(1));
        more=button("Tải thêm",()->load(false));more.setVisibility(View.GONE);list.addFooterView(more,null,false);
        adapter=new BaseAdapter(){
            public int getCount(){return rows.size();}
            public Object getItem(int i){return rows.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                VideoRow r=recycled instanceof VideoRow?(VideoRow)recycled:new VideoRow();
                XTimeline.Row item=rows.get(i);r.label.setText(item.label);
                r.cover.setVisibility(item.url.isEmpty()?View.GONE:View.VISIBLE);
                CoverLoader.bind(r.cover,item.cover,FeedCache.epoch());
                return r;
            }
        };list.setAdapter(adapter);
        list.setOnItemClickListener((p,v,i,id)->{if(i>=0&&i<rows.size()){XTimeline.Row r=rows.get(i);if(!r.url.isEmpty())open.accept(r.url);else profile(r.handle);}});
        view.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    }
    private final class VideoRow extends LinearLayout{
        final ImageView cover;final TextView label;
        VideoRow(){
            super(host);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(4),dp(7),dp(4),dp(7));
            cover=new ImageView(host);cover.setScaleType(ImageView.ScaleType.FIT_CENTER);cover.setBackgroundColor(0xff202020);
            LinearLayout.LayoutParams image=new LinearLayout.LayoutParams(dp(124),dp(72));image.rightMargin=dp(10);addView(cover,image);
            label=new TextView(host);label.setTextSize(14);label.setMaxLines(5);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(label,new LinearLayout.LayoutParams(0,-2,1));
        }
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable action){Button b=new Button(host);b.setAllCaps(false);b.setText(label);b.setTextSize(13);b.setMinimumWidth(0);b.setMinWidth(0);b.setOnClickListener(v->action.run());return b;}
    void focus(){handle.requestFocus();handle.post(()->((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).showSoftInput(handle,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));}
    void inset(int px){list.setClipToPadding(false);list.setPadding(0,0,0,px);}
    private void style(){
        account.setText(XSessionStore.present(host)?"Tài khoản":"Đăng nhập");
        NativeTabs.style(forYou,mode==XTimeline.Mode.FOR_YOU);NativeTabs.style(following,mode==XTimeline.Mode.FOLLOWING);
    }
    void resume(){
        active=true;
        String next=XSessionStore.scope(host);
        boolean changed=!next.equals(scope);if(changed){scope=next;clearRows();mode=XTimeline.Mode.FOR_YOU;current="";}
        style();
        if(changed||!loaded){
            if(XSessionStore.present(host)||mode==XTimeline.Mode.PROFILE)load(true);
            else status.setText("Guest · mở link công khai hoặc nhập @tài khoản. Đăng nhập để xem feed và tìm kiếm.");
        }
    }
    void suspend(){active=false;if(job!=null){cancel();status.setText(rows.isEmpty()?"Đã dừng tải · chọn lại tab hoặc tìm kiếm":"Đã dừng tải thêm");more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);}}
    void close(){suspend();clearRows();}
    private void cancel(){generation++;XSource previous=job;job=null;if(previous!=null)previous.close();}
    private void clearRows(){cancel();rows.clear();seen.clear();adapter.notifyDataSetChanged();cursor="";loaded=false;more.setVisibility(View.GONE);}
    private void account(){
        if(!XSessionStore.present(host)){login();return;}
        new AlertDialog.Builder(host).setTitle("Tài khoản X").setItems(new String[]{"Đăng nhập lại / đổi tài khoản","Đăng xuất khỏi BiliDub"},(d,i)->{
            if(i==0)login();else if(XSessionStore.clear(host)){scope="";resume();}else status.setText("Không xóa được phiên X");
        }).setNegativeButton("Đóng",null).show();
    }
    private void login(){host.startActivity(new Intent(host,XLoginActivity.class));}
    private boolean requireSession(){if(XSessionStore.present(host))return true;status.setText("Cần đăng nhập X cho chức năng này.");return false;}
    private void switchMode(XTimeline.Mode m){if(!requireSession())return;mode=m;current="";style();load(true);}
    private void profile(String name){mode=XTimeline.Mode.PROFILE;current=name;handle.setText("@"+name);style();load(true);}
    private void search(){
        String q=handle.getText().toString().trim();
        if(q.isEmpty()||q.length()>300){handle.setError("Nhập từ khóa hoặc @tài khoản");return;}
        ((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(handle.getWindowToken(),0);handle.clearFocus();
        if(q.startsWith("@")&&q.substring(1).matches("[A-Za-z0-9_]{1,15}")){profile(q.substring(1));return;}
        if(!requireSession())return;
        new AlertDialog.Builder(host).setTitle("Tìm kiếm X").setItems(new String[]{"Video","Tài khoản"},(d,i)->{mode=i==0?XTimeline.Mode.VIDEO_SEARCH:XTimeline.Mode.PEOPLE_SEARCH;current=q;style();load(true);}).setNegativeButton("Hủy",null).show();
    }
    private void load(boolean reset){
        if(!active||(!reset&&cursor.isEmpty()))return;
        if(mode!=XTimeline.Mode.PROFILE&&!requireSession())return;
        cancel();if(reset)clearRows();
        final int request=generation;final String q=current,next=cursor,requestScope=XSessionStore.scope(host);final XTimeline.Mode m=mode;
        final XSession session;
        try{session=XSessionStore.read(host);}catch(Exception e){status.setText("X · không đọc được phiên · đăng nhập lại");return;}
        final XSource source=new XSource(session);job=source;more.setVisibility(View.GONE);status.setText("Đang tải…");
        new Thread(()->{
            try(XSource ignored=source){
                XTimeline.Page page=source.browse(m,q,next);
                host.runOnUiThread(()->{
                    if(!active||generation!=request||!requestScope.equals(XSessionStore.scope(host)))return;job=null;loaded=true;
                    for(XTimeline.Row item:page.rows)if(rows.size()<500&&seen.add(item.key())){rows.add(item);}
                    adapter.notifyDataSetChanged();
                    cursor=rows.size()>=500||next.equals(page.cursor)?"":page.cursor;
                    status.setText(rows.size()+(m==XTimeline.Mode.PEOPLE_SEARCH?" tài khoản":" video")+(page.rows.isEmpty()?" · trang này không có kết quả phù hợp":""));more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);
                });
            }catch(Exception e){host.runOnUiThread(()->{
                if(!active||generation!=request||!requestScope.equals(XSessionStore.scope(host)))return;job=null;loaded=true;
                String detail=e.getMessage();status.setText(detail!=null&&detail.startsWith("X · ")?detail:"X · chưa tải được · "+e.getClass().getSimpleName());more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);
            });}
        },"x-browse").start();
    }
}
