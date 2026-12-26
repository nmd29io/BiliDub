package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.function.Consumer;

/** Two retained feed tabs; search is a separate screen opened by the toolbar icon. */
final class XProfilePanel {
    final LinearLayout view;
    private final Activity host;
    private final EditText handle;
    private final Button account;private final Consumer<String> open;
    private final LinearLayout searchArea;
    private final PlatformVideoPanel[] videos;
    private final PlayerContentTabs tabs;
    private final Switch translateTitles;
    private boolean syncingTitles,resumed,searching;
    private int page;
    private String restoredScope="";
    XProfilePanel(Activity a,Consumer<String> open){
        host=a;this.open=open;view=new LinearLayout(a);view.setOrientation(1);view.setPadding(dp(12),0,dp(12),dp(4));view.setBackgroundColor(UiStyle.bg(a));
        LinearLayout options=new LinearLayout(a);options.setGravity(Gravity.CENTER_VERTICAL);
        translateTitles=new Switch(a);translateTitles.setText("Dịch tiêu đề");translateTitles.setTextSize(14);translateTitles.setChecked(TitleRepository.enabled(a));options.addView(translateTitles,new LinearLayout.LayoutParams(0,dp(44),1));
        translateTitles.setOnCheckedChangeListener((v,on)->{if(!syncingTitles)TitleRepository.setEnabled(a,on);});
        account=button("Đăng nhập",this::account);options.addView(account);view.addView(options);
        Consumer<VideoListItem> select=r->{if(!r.url().isEmpty())open.accept(r.url());else profile(r.handle());};
        videos=new PlatformVideoPanel[]{new PlatformVideoPanel(a,XTimeline.Mode.FOR_YOU,select),new PlatformVideoPanel(a,XTimeline.Mode.FOLLOWING,select),new PlatformVideoPanel(a,XTimeline.Mode.VIDEO_SEARCH,select)};
        tabs=new PlayerContentTabs(a,new View[]{videos[0].view,videos[1].view},new String[]{"Dành cho bạn","Đang theo dõi"},()->{},this::selectPage);
        view.addView(tabs,new LinearLayout.LayoutParams(-1,0,1));
        searchArea=new LinearLayout(a);searchArea.setOrientation(1);
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
        Button back=button("‹",()->back());back.setContentDescription("Quay lại khám phá");row.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
        handle=new EditText(a);handle.setSingleLine(true);handle.setTextSize(15);handle.setHint("Từ khóa hoặc @tài khoản");handle.setImeOptions(EditorInfo.IME_ACTION_SEARCH);row.addView(handle,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(button("Tìm",this::search));searchArea.addView(row);
        handle.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEARCH){search();return true;}return false;});
        searchArea.addView(videos[2].view,new LinearLayout.LayoutParams(-1,0,1));view.addView(searchArea,new LinearLayout.LayoutParams(-1,0,1));searchArea.setVisibility(View.GONE);
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable action){Button b=new Button(host);b.setAllCaps(false);b.setText(label);b.setTextSize(13);b.setMinimumWidth(0);b.setMinWidth(0);b.setOnClickListener(v->action.run());return b;}
    private int current(){return searching?2:page;}
    void focus(){showSearch();handle.requestFocus();handle.post(()->((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).showSoftInput(handle,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));}
    private void showSearch(){if(searching)return;tabs.cancel();videos[page].active(false);searching=true;rememberNavigation();tabs.setVisibility(View.GONE);searchArea.setVisibility(View.VISIBLE);style();if(resumed)videos[2].active(true);}
    private void hideKeyboard(){((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(handle.getWindowToken(),0);handle.clearFocus();}
    void inset(int px){for(PlatformVideoPanel panel:videos)panel.inset(px);}
    boolean handlesSwipe(int direction,float x,float y){return !searching&&tabs.handlesSwipe(direction,x,y);}
    boolean back(){if(!searching)return false;hideKeyboard();videos[2].active(false);searching=false;rememberNavigation();searchArea.setVisibility(View.GONE);tabs.setVisibility(View.VISIBLE);style();if(resumed)videos[page].active(true);return true;}
    private void style(){
        account.setVisibility(View.VISIBLE);account.setText(XSessionStore.present(host)?"Tài khoản":"Đăng nhập");
        translateTitles.setVisibility(videos[current()].mode()==XTimeline.Mode.PEOPLE_SEARCH?View.GONE:View.VISIBLE);
    }
    private void selectPage(int index){
        videos[page].active(false);page=index;rememberNavigation();style();if(resumed&&!searching)videos[page].active(true);
    }
    /** Check cached data before a swipe preview; no request starts here. */
    boolean prepareScope(){
        boolean changed=false;for(PlatformVideoPanel panel:videos)changed|=panel.prepareScope();
        String next=XSessionStore.scope(host);
        if(!next.equals(restoredScope)){
            restoredScope=next;
            android.content.SharedPreferences prefs=nav();
            int saved=Math.max(0,Math.min(1,prefs.getInt(next+"-x-page",0)));
            boolean search=prefs.getBoolean(next+"-x-searching",false);
            String q=prefs.getString(next+"-x-query","");
            XTimeline.Mode mode=XTimeline.Mode.VIDEO_SEARCH;
            try{mode=XTimeline.Mode.valueOf(prefs.getString(next+"-x-mode","VIDEO_SEARCH"));}catch(Exception ignored){}
            if(mode!=XTimeline.Mode.VIDEO_SEARCH&&mode!=XTimeline.Mode.PEOPLE_SEARCH&&mode!=XTimeline.Mode.PROFILE)mode=XTimeline.Mode.VIDEO_SEARCH;
            if(q.length()>300)q="";
            boolean was=resumed;resumed=false;for(PlatformVideoPanel panel:videos)panel.active(false);
            searching=search;tabs.selectPage(saved);page=saved;
            tabs.setVisibility(search?View.GONE:View.VISIBLE);searchArea.setVisibility(search?View.VISIBLE:View.GONE);
            handle.setText(mode==XTimeline.Mode.PROFILE&&!q.isEmpty()?"@"+q:q);
            videos[2].select(mode,q);resumed=was;style();
            // selectPage may have emitted an intermediate update; persist the restored values.
            rememberNavigation(mode,q);return true;
        }
        return changed;
    }
    private android.content.SharedPreferences nav(){return host.getSharedPreferences("platform_nav",0);}
    private void rememberNavigation(){if(!restoredScope.equals(XSessionStore.scope(host)))return;nav().edit().putInt(restoredScope+"-x-page",page).putBoolean(restoredScope+"-x-searching",searching).apply();}
    private void rememberNavigation(XTimeline.Mode mode,String query){rememberNavigation();if(restoredScope.equals(XSessionStore.scope(host)))nav().edit().putString(restoredScope+"-x-mode",mode.name()).putString(restoredScope+"-x-query",query).apply();}
    void resume(){
        prepareScope();resumed=true;
        syncingTitles=true;translateTitles.setChecked(TitleRepository.enabled(host));syncingTitles=false;
        style();videos[current()].active(true);
    }
    void suspend(){resumed=false;tabs.cancel();for(PlatformVideoPanel panel:videos)panel.active(false);}
    void close(){suspend();for(PlatformVideoPanel panel:videos)panel.close();}
    private void account(){if(!XSessionStore.present(host)){XAccountOptions.show(host,this::resume);return;}new AlertDialog.Builder(host).setTitle("Tài khoản X").setItems(new String[]{"Đang theo dõi / Người theo dõi","Quản lý phiên đăng nhập"},(d,i)->{if(i==0)XAccountPanel.show(host,"",open);else XAccountOptions.show(host,this::resume);}).setNegativeButton("Đóng",null).show();}
    private void profile(String name){hideKeyboard();XAccountPanel.show(host,name,open);}
    private void select(XTimeline.Mode mode,String query){showSearch();videos[2].select(mode,query);rememberNavigation(mode,query);style();}
    private void search(){
        String q=handle.getText().toString().trim();
        if(q.isEmpty()||q.length()>300){handle.setError("Nhập từ khóa hoặc @tài khoản");return;}
        hideKeyboard();
        if(q.startsWith("@")&&q.substring(1).matches("[A-Za-z0-9_]{1,15}")){profile(q.substring(1));return;}
        if(!XSessionStore.present(host)){videos[2].message("Cần đăng nhập X để tìm kiếm.");return;}
        new AlertDialog.Builder(host).setTitle("Tìm kiếm X").setItems(new String[]{"Video","Tài khoản"},(d,i)->select(i==0?XTimeline.Mode.VIDEO_SEARCH:XTimeline.Mode.PEOPLE_SEARCH,q)).setNegativeButton("Hủy",null).show();
    }
}

