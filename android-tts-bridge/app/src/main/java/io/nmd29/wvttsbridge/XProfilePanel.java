package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.function.Consumer;

/** X explorer: each page owns its rows and cursor; swipe previews never make requests. */
final class XProfilePanel {
    final LinearLayout view;
    private final Activity host;
    private final EditText handle;
    private final Button account;
    private final XVideoPanel[] videos;
    private final PlayerContentTabs tabs;
    private final Switch translateTitles;
    private boolean syncingTitles,resumed;
    private int page;
    XProfilePanel(Activity a,Consumer<String> open){
        host=a;view=new LinearLayout(a);view.setOrientation(1);view.setPadding(dp(12),0,dp(12),dp(4));view.setBackgroundColor(UiStyle.bg(a));
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
        handle=new EditText(a);handle.setSingleLine(true);handle.setTextSize(15);handle.setHint("Từ khóa hoặc @tài khoản");handle.setImeOptions(EditorInfo.IME_ACTION_SEARCH);row.addView(handle,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(button("Tìm",this::search));account=button("Đăng nhập",this::account);row.addView(account);view.addView(row);
        handle.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEARCH){search();return true;}return false;});
        translateTitles=new Switch(a);translateTitles.setText("Dịch tiêu đề");translateTitles.setTextSize(14);translateTitles.setChecked(TitleRepository.enabled(a));view.addView(translateTitles,new LinearLayout.LayoutParams(-2,dp(44)));
        translateTitles.setOnCheckedChangeListener((v,on)->{if(!syncingTitles)TitleRepository.setEnabled(a,on);});
        Consumer<XTimeline.Row> select=r->{if(!r.url.isEmpty())open.accept(r.url);else profile(r.handle);};
        videos=new XVideoPanel[]{new XVideoPanel(a,XTimeline.Mode.FOR_YOU,select),new XVideoPanel(a,XTimeline.Mode.FOLLOWING,select),new XVideoPanel(a,XTimeline.Mode.VIDEO_SEARCH,select)};
        tabs=new PlayerContentTabs(a,new View[]{videos[0].view,videos[1].view,videos[2].view},new String[]{"Dành cho bạn","Đang theo dõi","Tìm kiếm"},()->{},this::selectPage);
        view.addView(tabs,new LinearLayout.LayoutParams(-1,0,1));
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable action){Button b=new Button(host);b.setAllCaps(false);b.setText(label);b.setTextSize(13);b.setMinimumWidth(0);b.setMinWidth(0);b.setOnClickListener(v->action.run());return b;}
    void focus(){handle.requestFocus();handle.post(()->((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).showSoftInput(handle,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));}
    void inset(int px){for(XVideoPanel panel:videos)panel.inset(px);}
    boolean handlesSwipe(int direction,float x,float y){return tabs.handlesSwipe(direction,x,y);}
    boolean back(){if(page==0)return false;tabs.selectPage(0);return true;}
    private void style(){
        account.setText(XSessionStore.present(host)?"Tài khoản":"Đăng nhập");
        translateTitles.setVisibility(videos[page].mode()==XTimeline.Mode.PEOPLE_SEARCH?View.GONE:View.VISIBLE);
    }
    private void selectPage(int index){
        videos[page].active(false);page=index;style();if(resumed)videos[page].active(true);
    }
    /** Check cached data before a swipe preview; no request starts here. */
    boolean prepareScope(){boolean changed=false;for(XVideoPanel panel:videos)changed|=panel.prepareScope();if(changed)style();return changed;}
    void resume(){
        prepareScope();resumed=true;
        syncingTitles=true;translateTitles.setChecked(TitleRepository.enabled(host));syncingTitles=false;
        style();videos[page].active(true);
    }
    void suspend(){resumed=false;tabs.cancel();for(XVideoPanel panel:videos)panel.active(false);}
    void close(){suspend();for(XVideoPanel panel:videos)panel.close();}
    private void account(){XAccountOptions.show(host,this::resume);}
    private void profile(String name){handle.setText("@"+name);select(XTimeline.Mode.PROFILE,name);}
    private void select(XTimeline.Mode mode,String query){videos[2].select(mode,query);tabs.select(2);style();}
    private void search(){
        String q=handle.getText().toString().trim();
        if(q.isEmpty()||q.length()>300){handle.setError("Nhập từ khóa hoặc @tài khoản");return;}
        ((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(handle.getWindowToken(),0);handle.clearFocus();
        if(q.startsWith("@")&&q.substring(1).matches("[A-Za-z0-9_]{1,15}")){profile(q.substring(1));return;}
        if(!XSessionStore.present(host)){videos[page].message("Cần đăng nhập X để tìm kiếm.");return;}
        new AlertDialog.Builder(host).setTitle("Tìm kiếm X").setItems(new String[]{"Video","Tài khoản"},(d,i)->select(i==0?XTimeline.Mode.VIDEO_SEARCH:XTimeline.Mode.PEOPLE_SEARCH,q)).setNegativeButton("Hủy",null).show();
    }
}
