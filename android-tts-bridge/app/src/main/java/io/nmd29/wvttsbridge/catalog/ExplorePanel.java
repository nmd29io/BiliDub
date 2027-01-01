package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.player_ui.PlayerContentTabs;
import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.function.Consumer;

/** Two retained feed tabs; search is a separate screen opened by the toolbar icon. */
public final class ExplorePanel {
    public final LinearLayout view;
    private final Activity host;private final boolean x;
    private final EditText handle;
    private final Consumer<String> open;
    private final LinearLayout searchArea,suggestions;private final ScrollView suggestionScroll;private boolean submitted,restoringSearch;
    private final PlatformVideoPanel[] videos;
    private final CatalogPort.Access catalog;
    private final PlayerContentTabs tabs;
    private boolean resumed,searching;private Runnable searchChanged=()->{};
    public void onSearchChanged(Runnable changed){searchChanged=changed;}
    public boolean searching(){return searching;}
    private int page;
    private String restoredScope="";
    public ExplorePanel(Activity a,boolean x,Consumer<String> open){
        host=a;this.x=x;this.open=open;this.catalog=PlatformCatalog.access(a,x?CatalogMode.Platform.X:CatalogMode.Platform.BILIBILI);view=new LinearLayout(a);UiStyle.retainPalette(view);view.setOrientation(1);view.setPadding(0,0,0,dp(4));view.setBackgroundColor(UiStyle.bg(a));
        Consumer<VideoListItem> select=r->{if(!r.url().isEmpty())open.accept(r.url());else profile(r.handle());};
        videos=x?new PlatformVideoPanel[]{new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.FOR_YOU,select),new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.FOLLOWING,select),new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.VIDEO_SEARCH,select)}
            :new PlatformVideoPanel[]{new PlatformVideoPanel(a,CatalogMode.Platform.BILIBILI,CatalogMode.RECOMMEND,select),new PlatformVideoPanel(a,CatalogMode.Platform.BILIBILI,CatalogMode.POPULAR,select),new PlatformVideoPanel(a,CatalogMode.Platform.BILIBILI,CatalogMode.SEARCH,select)};
        tabs=new PlayerContentTabs(a,new View[]{videos[0].view,videos[1].view},x?new String[]{"Dành cho bạn","Đang theo dõi"}:new String[]{"Đề xuất","Thịnh hành"},()->{},this::selectPage);
        view.addView(tabs,new LinearLayout.LayoutParams(-1,0,1));
        searchArea=new LinearLayout(a);searchArea.setOrientation(1);
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
        PlayerIconButton back=icon(PlayerIconButton.BACK,"Quay lại khám phá",()->back());row.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
        handle=UiStyle.input(a);handle.setSingleLine(true);handle.setTextSize(15);UiStyle.field(handle);handle.setHint(x?"Từ khóa hoặc @tài khoản":"Tìm video Bilibili");handle.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(x?300:100)});handle.setImeOptions(EditorInfo.IME_ACTION_SEARCH);row.addView(UiStyle.clearableSearch(handle),new LinearLayout.LayoutParams(0,-2,1));
        PlayerIconButton go=icon(PlayerIconButton.SEARCH,"Tìm",this::search);row.addView(go,new LinearLayout.LayoutParams(dp(44),dp(44)));searchArea.addView(row);
        handle.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEARCH){search();return true;}return false;});
        suggestions=new LinearLayout(a);suggestions.setOrientation(1);
        suggestionScroll=new ScrollView(a);suggestionScroll.addView(suggestions);searchArea.addView(suggestionScroll,new LinearLayout.LayoutParams(-1,0,1));
        handle.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){if(searching&&!restoringSearch){submitted=false;updateSearchVisibility();}}public void afterTextChanged(android.text.Editable e){}});
        searchArea.addView(videos[2].view,new LinearLayout.LayoutParams(-1,0,1));view.addView(searchArea,new LinearLayout.LayoutParams(-1,0,1));searchArea.setVisibility(View.GONE);
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable action){Button b=UiStyle.textAction(host);b.setAllCaps(false);b.setText(label);b.setTextSize(13);b.setMinimumWidth(0);b.setMinWidth(0);b.setOnClickListener(v->action.run());return b;}
    private PlayerIconButton icon(int glyph,String label,Runnable action){PlayerIconButton button=new PlayerIconButton(host,glyph,label);button.setOnClickListener(v->action.run());return button;}
    private int current(){return searching?2:page;}
    public void focus(){showSearch();submitted=false;updateSearchVisibility();handle.requestFocus();handle.post(()->((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).showSoftInput(handle,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));}
    private void showSearch(){if(searching)return;tabs.cancel();videos[page].active(false);searching=true;searchChanged.run();rememberNavigation();tabs.setVisibility(View.GONE);searchArea.setVisibility(View.VISIBLE);submitted=false;updateSearchVisibility();}
    private void hideKeyboard(){((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(handle.getWindowToken(),0);handle.clearFocus();}
    public void scrollTop(){videos[current()].scrollTop();}
    public void inset(int px){for(PlatformVideoPanel panel:videos)panel.inset(px);}
    public boolean handlesSwipe(int direction,float x,float y){return !searching&&tabs.handlesSwipe(direction,x,y);}
    public boolean back(){if(!searching)return false;hideKeyboard();videos[2].active(false);searching=false;searchChanged.run();rememberNavigation();searchArea.setVisibility(View.GONE);tabs.setVisibility(View.VISIBLE);if(resumed)videos[page].active(true);return true;}
    private void selectPage(int index){
        videos[page].active(false);page=index;rememberNavigation();if(resumed&&!searching)videos[page].active(true);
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
            restoringSearch=true;handle.setText(mode==CatalogMode.PROFILE&&!q.isEmpty()?"@"+q:q);restoringSearch=false;submitted=!q.isEmpty();if(search)updateSearchVisibility();
            if(x)videos[2].select(mode,q);else videos[2].selectBiliQuery(q);resumed=was;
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
        if(searching)updateSearchVisibility();else videos[current()].active(true);
    }
    public void suspend(){resumed=false;tabs.cancel();for(PlatformVideoPanel panel:videos)panel.active(false);}
    public void close(){suspend();for(PlatformVideoPanel panel:videos)panel.close();}
    private void profile(String name){hideKeyboard();AuthorPanel.show(host,name,open);}
    private void select(CatalogMode mode,String query){showSearch();submitted=true;updateSearchVisibility();videos[2].select(mode,query);rememberNavigation(mode,query);}
    private java.util.ArrayList<String> searchHistory(){
        java.util.ArrayList<String> result=new java.util.ArrayList<>();
        try{org.json.JSONArray a=new org.json.JSONArray(nav().getString(navKey(scope(),"history-v1"),"[]"));for(int i=0;i<Math.min(30,a.length());i++){String q=a.optString(i).trim();if(!q.isEmpty()&&q.length()<=300)result.add(q);}}catch(Exception ignored){}
        return result;
    }
    private void saveSearch(java.util.List<String> items){org.json.JSONArray data=new org.json.JSONArray();for(int i=0;i<Math.min(30,items.size());i++)data.put(items.get(i));nav().edit().putString(navKey(scope(),"history-v1"),data.toString()).apply();}
    private void rememberSearch(String q){java.util.ArrayList<String> items=searchHistory();items.removeIf(x->x.equalsIgnoreCase(q));items.add(0,q);saveSearch(items);}
    private void updateSearchVisibility(){
        if(!searching)return;
        videos[2].view.setVisibility(submitted?View.VISIBLE:View.GONE);suggestionScroll.setVisibility(submitted?View.GONE:View.VISIBLE);videos[2].active(resumed&&submitted);
        if(submitted)return;
        suggestions.removeAllViews();String query=handle.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);java.util.ArrayList<String> history=searchHistory();
        for(String term:history)if(query.isEmpty()||term.toLowerCase(java.util.Locale.ROOT).contains(query)){
            LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
            TextView t=UiStyle.textView(host);t.setText("↺  "+term);t.setTextSize(15);t.setPadding(dp(14),dp(12),dp(8),dp(12));row.addView(t,new LinearLayout.LayoutParams(0,-2,1));t.setOnClickListener(v->{handle.setText(term);search();});
            PlayerIconButton remove=icon(PlayerIconButton.CLOSE,"Xóa lịch sử "+term,()->{java.util.ArrayList<String> list=searchHistory();list.remove(term);saveSearch(list);updateSearchVisibility();});row.addView(remove,new LinearLayout.LayoutParams(dp(44),dp(44)));suggestions.addView(row);
        }
        if(query.isEmpty()&&!x)suggestions.addView(button("Xem video thịnh hành",()->{back();tabs.selectPage(1);}));
    }
    private void search(){
        String q=handle.getText().toString().trim();
        if(q.isEmpty()||q.length()>300){UiStyle.inputError(handle,"Nhập từ khóa hoặc @tài khoản");return;}
        rememberSearch(q);submitted=true;updateSearchVisibility();hideKeyboard();
        if(!x){videos[2].selectBiliQuery(q);rememberNavigation(CatalogMode.VIDEO_SEARCH,q);return;}
        if(q.startsWith("@")&&q.substring(1).matches("[A-Za-z0-9_]{1,15}")){profile(q.substring(1));return;}
        if(!catalog.signedIn()){videos[2].message("Cần đăng nhập X để tìm kiếm.");return;}
        UiDialogs.menu(host).setTitle("Tìm kiếm X").setItems(new String[]{"Video","Tài khoản"},(d,i)->select(i==0?CatalogMode.VIDEO_SEARCH:CatalogMode.PEOPLE_SEARCH,q)).setNegativeButton("Hủy",null).show();
    }
}

