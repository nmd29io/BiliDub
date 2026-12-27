package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.player_ui.PlayerContentTabs;
import io.nmd29.wvttsbridge.history_storage.TitleRepository;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.function.Consumer;

/** Two retained feed tabs; search is a separate screen opened by the toolbar icon. */
public final class ExplorePanel {
    public final LinearLayout view;
    private final Activity host;private final boolean x;
    private final EditText handle;
    private final Button account;private final Consumer<String> open;
    private final LinearLayout searchArea,options,searchRow;
    private final Button backButton,searchButton;
    private final PlatformVideoPanel[] videos;
    private final CatalogPort.Access catalog;
    private final PlayerContentTabs tabs;
    private final android.widget.CompoundButton translateTitles;
    private boolean syncingTitles,resumed,searching;
    private int page;
    private String restoredScope="";
    public ExplorePanel(Activity a,boolean x,Consumer<String> open){
        host=a;this.x=x;this.open=open;this.catalog=PlatformCatalog.access(a,x?CatalogMode.Platform.X:CatalogMode.Platform.BILIBILI);view=new LinearLayout(a);view.setOrientation(1);view.setPadding(dp(12),0,dp(12),dp(4));view.setBackgroundColor(UiStyle.bg(a));
        options=new LinearLayout(a);options.setGravity(Gravity.CENTER_VERTICAL);
        translateTitles=new com.google.android.material.materialswitch.MaterialSwitch(UiStyle.material(a));translateTitles.setText("Dịch tiêu đề");translateTitles.setTextSize(14);translateTitles.setChecked(TitleRepository.enabled(a));options.addView(translateTitles,new LinearLayout.LayoutParams(0,dp(44),1));
        translateTitles.setOnCheckedChangeListener((v,on)->{if(!syncingTitles)TitleRepository.setEnabled(a,on);});
        account=button("Đăng nhập",this::account);options.addView(account);view.addView(options);
        Consumer<VideoListItem> select=r->{if(!r.url().isEmpty())open.accept(r.url());else profile(r.handle());};
        videos=x?new PlatformVideoPanel[]{new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.FOR_YOU,select),new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.FOLLOWING,select),new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.VIDEO_SEARCH,select)}
            :new PlatformVideoPanel[]{new PlatformVideoPanel(a,CatalogMode.Platform.BILIBILI,CatalogMode.RECOMMEND,select),new PlatformVideoPanel(a,CatalogMode.Platform.BILIBILI,CatalogMode.POPULAR,select),new PlatformVideoPanel(a,CatalogMode.Platform.BILIBILI,CatalogMode.SEARCH,select)};
        tabs=new PlayerContentTabs(a,new View[]{videos[0].view,videos[1].view},x?new String[]{"Dành cho bạn","Đang theo dõi"}:new String[]{"Đề xuất","Thịnh hành"},x?"explore.xTabs":"explore.biliTabs",()->{},this::selectPage);
        view.addView(tabs,new LinearLayout.LayoutParams(-1,0,1));
        searchArea=new LinearLayout(a);searchArea.setOrientation(1);
        searchRow=new LinearLayout(a);LinearLayout row=searchRow;row.setGravity(Gravity.CENTER_VERTICAL);
        backButton=button("‹",()->back());backButton.setContentDescription("Quay lại khám phá");row.addView(backButton,new LinearLayout.LayoutParams(dp(44),dp(44)));
        handle=new EditText(a);handle.setSingleLine(true);handle.setTextSize(15);UiStyle.field(handle);handle.setHint(x?"Từ khóa hoặc @tài khoản":"Tìm video Bilibili");handle.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(x?300:100)});handle.setImeOptions(EditorInfo.IME_ACTION_SEARCH);row.addView(handle,new LinearLayout.LayoutParams(0,-2,1));
        searchButton=button("Tìm",this::search);row.addView(searchButton);searchArea.addView(row);
        handle.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEARCH){search();return true;}return false;});
        searchArea.addView(videos[2].view,new LinearLayout.LayoutParams(-1,0,1));view.addView(searchArea,new LinearLayout.LayoutParams(-1,0,1));searchArea.setVisibility(View.GONE);applyUiLayout();
    }
    public void applyUiLayout(){
        int pad=dp(UiStyle.uiNumber(host,"feedPaddingDp"));view.setPadding(pad,0,pad,dp(4));
        UiStyle.orderViews(options,"explore.options",translateTitles,account);
        UiStyle.orderViews(searchRow,"explore.search",backButton,handle,searchButton);
        tabs.applyUiLayout();for(PlatformVideoPanel panel:videos)panel.applyUiLayout();
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable action){Button b=UiStyle.action(host);b.setAllCaps(false);b.setText(label);b.setTextSize(13);b.setMinimumWidth(0);b.setMinWidth(0);b.setOnClickListener(v->action.run());return b;}
    private int current(){return searching?2:page;}
    public void focus(){showSearch();handle.requestFocus();handle.post(()->((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).showSoftInput(handle,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));}
    private void showSearch(){if(searching)return;tabs.cancel();videos[page].active(false);searching=true;rememberNavigation();tabs.setVisibility(View.GONE);searchArea.setVisibility(View.VISIBLE);style();if(resumed)videos[2].active(true);}
    private void hideKeyboard(){((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(handle.getWindowToken(),0);handle.clearFocus();}
    public void inset(int px){for(PlatformVideoPanel panel:videos)panel.inset(px);}
    public boolean handlesSwipe(int direction,float x,float y){return !searching&&tabs.handlesSwipe(direction,x,y);}
    public boolean back(){if(!searching)return false;hideKeyboard();videos[2].active(false);searching=false;rememberNavigation();searchArea.setVisibility(View.GONE);tabs.setVisibility(View.VISIBLE);style();if(resumed)videos[page].active(true);return true;}
    private void style(){
        account.setVisibility(View.VISIBLE);account.setText(catalog.signedIn()?"Tài khoản":"Đăng nhập");
        translateTitles.setVisibility(videos[current()].mode()==CatalogMode.PEOPLE_SEARCH?View.GONE:View.VISIBLE);
    }
    private void selectPage(int index){
        videos[page].active(false);page=index;rememberNavigation();style();if(resumed&&!searching)videos[page].active(true);
    }
    /** Check cached data before a swipe preview; no request starts here. */
    public boolean prepareScope(){
        boolean changed=false;for(PlatformVideoPanel panel:videos)changed|=panel.prepareScope();
        String next=scope();
        if(!next.equals(restoredScope)){
            restoredScope=next;
            android.content.SharedPreferences prefs=nav();
            android.content.SharedPreferences legacy=host.getSharedPreferences("feed_nav",0);
            String old=legacy.getString(next+"-mode","RECOMMEND");
            int saved=Math.max(0,Math.min(1,prefs.getInt(navKey(next,"page"),!x&&"POPULAR".equals(old)?1:0)));
            boolean search=prefs.getBoolean(navKey(next,"searching"),!x&&"SEARCH".equals(old));
            String q=prefs.getString(navKey(next,"query"),x?"":legacy.getString(next+"-search",""));
            CatalogMode mode=CatalogMode.VIDEO_SEARCH;
            try{mode=CatalogMode.valueOf(prefs.getString(navKey(next,"mode"),"VIDEO_SEARCH"));}catch(Exception ignored){}
            if(mode!=CatalogMode.VIDEO_SEARCH&&mode!=CatalogMode.PEOPLE_SEARCH&&mode!=CatalogMode.PROFILE)mode=CatalogMode.VIDEO_SEARCH;
            if(q.length()>(x?300:100))q="";
            boolean was=resumed;resumed=false;for(PlatformVideoPanel panel:videos)panel.active(false);
            searching=search;tabs.selectPage(saved);page=saved;
            tabs.setVisibility(search?View.GONE:View.VISIBLE);searchArea.setVisibility(search?View.VISIBLE:View.GONE);
            handle.setText(mode==CatalogMode.PROFILE&&!q.isEmpty()?"@"+q:q);
            if(x)videos[2].select(mode,q);else videos[2].selectBiliQuery(q);resumed=was;style();
            // selectPage may have emitted an intermediate update; persist the restored values.
            rememberNavigation(mode,q);return true;
        }
        return changed;
    }
    private String scope(){return catalog.scope();}
    private String navKey(String scope,String key){return scope+(x?"-x-":"-bili-")+key;}
    private android.content.SharedPreferences nav(){return host.getSharedPreferences("platform_nav",0);}
    private void rememberNavigation(){if(!restoredScope.equals(scope()))return;nav().edit().putInt(navKey(restoredScope,"page"),page).putBoolean(navKey(restoredScope,"searching"),searching).apply();}
    private void rememberNavigation(CatalogMode mode,String query){rememberNavigation();if(restoredScope.equals(scope()))nav().edit().putString(navKey(restoredScope,"mode"),mode.name()).putString(navKey(restoredScope,"query"),query).apply();}
    public void resume(){
        prepareScope();resumed=true;
        syncingTitles=true;translateTitles.setChecked(TitleRepository.enabled(host));syncingTitles=false;
        style();videos[current()].active(true);
    }
    public void suspend(){resumed=false;tabs.cancel();for(PlatformVideoPanel panel:videos)panel.active(false);}
    public void close(){suspend();for(PlatformVideoPanel panel:videos)panel.close();}
    private void account(){if(!x){host.startActivity(new android.content.Intent(host,BiliAccountActivity.class));return;}if(!catalog.signedIn()){XAccountOptions.show(host,this::resume);return;}new AlertDialog.Builder(host).setTitle("Tài khoản X").setItems(new String[]{"Đang theo dõi / Người theo dõi","Quản lý phiên đăng nhập"},(d,i)->{if(i==0)AuthorPanel.show(host,"",open);else XAccountOptions.show(host,this::resume);}).setNegativeButton("Đóng",null).show();}
    private void profile(String name){hideKeyboard();AuthorPanel.show(host,name,open);}
    private void select(CatalogMode mode,String query){showSearch();videos[2].select(mode,query);rememberNavigation(mode,query);style();}
    private void search(){
        String q=handle.getText().toString().trim();
        if(q.isEmpty()||q.length()>300){handle.setError("Nhập từ khóa hoặc @tài khoản");return;}
        hideKeyboard();
        if(!x){videos[2].selectBiliQuery(q);rememberNavigation(CatalogMode.VIDEO_SEARCH,q);return;}
        if(q.startsWith("@")&&q.substring(1).matches("[A-Za-z0-9_]{1,15}")){profile(q.substring(1));return;}
        if(!catalog.signedIn()){videos[2].message("Cần đăng nhập X để tìm kiếm.");return;}
        new AlertDialog.Builder(host).setTitle("Tìm kiếm X").setItems(new String[]{"Video","Tài khoản"},(d,i)->select(i==0?CatalogMode.VIDEO_SEARCH:CatalogMode.PEOPLE_SEARCH,q)).setNegativeButton("Hủy",null).show();
    }
}

