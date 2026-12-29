package io.nmd29.wvttsbridge.shell;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.catalog.CatalogMode;
import io.nmd29.wvttsbridge.catalog.ExplorePanel;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.history_storage.TitleRepository;
import io.nmd29.wvttsbridge.infrastructure.HomePanel;
import io.nmd29.wvttsbridge.catalog.LibraryPanel;
import io.nmd29.wvttsbridge.catalog.PlatformVideoPanel;
import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
import io.nmd29.wvttsbridge.catalog.RecentShelf;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.catalog.VideoLink;
import io.nmd29.wvttsbridge.catalog.VideoListItem;
import io.nmd29.wvttsbridge.playback.VideoOpenRequest;
import io.nmd29.wvttsbridge.catalog.WebSourcePanel;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.function.Consumer;

/** The same four native pages are used by the launcher and by the mini-player. */
public final class BrowsePanel {
    public static final int EXPLORE=0,FOLLOWING=1,HISTORY=2,SETTINGS=3;
    public final LinearLayout view;
    private android.graphics.drawable.Drawable navIcon(int index){
        String[] ids={"explore","following","history","account"};
        android.graphics.drawable.Drawable icon=UiAppearance.drawable(a,ids[index]);
        return icon!=null?icon:a.getDrawable(new int[]{io.nmd29.wvttsbridge.R.drawable.browse_explore,io.nmd29.wvttsbridge.R.drawable.browse_following,io.nmd29.wvttsbridge.R.drawable.browse_history,io.nmd29.wvttsbridge.R.drawable.browse_personal}[index]);
    }
    public void refreshAppearance(){if(navFrame==null)return;navFrame.setBackgroundColor(UiStyle.surface(a));android.content.res.ColorStateList colors=new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{UiStyle.accent(a),UiStyle.secondary(a)});navFrame.setItemIconTintList(colors);navFrame.setItemTextColor(colors);for(int i=0;i<4;i++){android.view.MenuItem item=navFrame.getMenu().findItem(i+1);if(item!=null)item.setIcon(navIcon(i));}}
    private final FrameLayout content;
    private final BrowseHeader scrollingHeader;
    private final Activity a;
    private final HomePanel settings;
    private final Consumer<VideoOpenRequest> open;
    private final TextView title; private final LinearLayout header; private final Button searchIcon; private final LinearLayout searchBar; private final Button gear; private final Button libraryBack;
    private final com.google.android.material.bottomnavigation.BottomNavigationView navFrame;
    private final RecentShelf recent;
    private boolean syncingNav;
    private Runnable chromeChanged=()->{};
    public void onChromeChanged(Runnable changed){chromeChanged=changed;}
    public int navHeight(){return navFrame.getVisibility()!=View.VISIBLE?0:navFrame.getHeight()>0?navFrame.getHeight():dp(UiStyle.COMPACT_NAV);}
    private final String[] labels={"Khám phá","Theo dõi","Thư viện","Cá nhân"};
    private int page=EXPLORE;
    private int bottomInset;
    public void inset(int px){bottomInset=px;if(following!=null)following.inset(px+dp(56));if(xFollowing!=null)xFollowing.inset(px+dp(56));if(feed!=null)feed.inset(px+dp(56));if(xFeed!=null)xFeed.inset(px+dp(56));if(webFeed!=null)webFeed.inset(px+dp(56));if(history!=null)history.inset(px+dp(56));if(xHistory!=null)xHistory.inset(px+dp(56));settings.body.setPadding(dp(16),dp(12),dp(16),dp(18)+px+(page==SETTINGS&&settings.settingsOpen()?0:dp(56)));}
    private boolean active;
    private ExplorePanel feed,xFeed;private PlatformVideoPanel following,xFollowing;private boolean xPlatform;
    private WebSourcePanel webFeed;private boolean webPlatform;
    private LibraryPanel history,xHistory;
    private LibraryPanel library(){return xPlatform?xHistory:history;}
    public BrowsePanel(Activity a,HomePanel settings,Consumer<VideoOpenRequest> open){
        this.a=a;this.settings=settings;this.open=open;
        xPlatform=TtsChoices.prefs(a).getBoolean("browseX",false);webPlatform=TtsChoices.prefs(a).getBoolean("browseWeb",false);android.content.SharedPreferences prefs=TtsChoices.prefs(a);
        int old=prefs.getInt("browsePage",0);
        page=Math.max(EXPLORE,Math.min(SETTINGS,prefs.getInt("browsePageV2",old==2?SETTINGS:old==1?HISTORY:EXPLORE)));
        if(!prefs.contains("browsePageV2")){
            if(page==EXPLORE&&!xPlatform&&!webPlatform&&"FOLLOWING".equals(a.getSharedPreferences("feed_nav",0).getString(FeedCache.scope(a)+"-mode","")))page=FOLLOWING;
            prefs.edit().putInt("browsePageV2",page).apply();
        }
        view=new LinearLayout(a);view.setOrientation(1);
        view.setBackgroundColor(UiStyle.bg(a));
        header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(12),0,dp(8),0);
        libraryBack=icon(PlayerIconButton.BACK,"Quay lại Cá nhân",()->select(SETTINGS));header.addView(libraryBack,new LinearLayout.LayoutParams(dp(44),dp(48)));
        title=new TextView(a);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setTextSize(18);title.setTypeface(null,Typeface.BOLD);header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));title.setGravity(Gravity.CENTER_VERTICAL);title.setOnClickListener(v->{choosePlatform();});
        UiDialogs.quickSwitch(title,delta->{applyPlatform(Math.floorMod(selectedPlatform()+delta,page==EXPLORE||page==SETTINGS?3:2));});
        searchIcon=icon(PlayerIconButton.SEARCH,"Tìm kiếm",()->{if(page!=EXPLORE)select(EXPLORE);if(webPlatform){if(webFeed!=null)webFeed.choose();}else if(xPlatform){if(xFeed!=null)xFeed.focus();}else if(feed!=null)feed.focus();});searchBar=new LinearLayout(a);searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.addView(searchIcon,new LinearLayout.LayoutParams(dp(44),dp(48)));
        header.addView(searchBar,new LinearLayout.LayoutParams(dp(44),dp(48)));
        gear=icon(PlayerIconButton.SETTINGS,"Cài đặt",settings::showSettings);
        header.addView(gear,new LinearLayout.LayoutParams(dp(48),dp(48)));
        Button link=icon(PlayerIconButton.LINK,"Mở link",this::linkDialog);header.addView(link,new LinearLayout.LayoutParams(dp(48),dp(48)));
        content=new FrameLayout(a);
        scrollingHeader=new BrowseHeader(a,header,content,dp(48));
        view.addView(scrollingHeader,new LinearLayout.LayoutParams(-1,0,1));
        navFrame=new com.google.android.material.bottomnavigation.BottomNavigationView(UiStyle.material(a));
        navFrame.setBackgroundColor(UiStyle.surface(a));
        navFrame.setItemHorizontalTranslationEnabled(false);
        navFrame.setLabelVisibilityMode(com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED);
        for(int i=0;i<labels.length;i++)if(i!=HISTORY)navFrame.getMenu().add(0,i+1,i,labels[i]).setIcon(navIcon(i));
        navFrame.setOnItemReselectedListener(item->{if(!syncingNav)scrollTop();});
        navFrame.setOnItemSelectedListener(item->{if(!syncingNav)select(item.getItemId()-1);return true;});
        view.addView(navFrame,new LinearLayout.LayoutParams(-1,dp(UiStyle.COMPACT_NAV)));
        recent=new RecentShelf(a,open,this::libraryPage);
        LinearLayout personalLibrary=new LinearLayout(a);personalLibrary.setOrientation(LinearLayout.VERTICAL);
        TextView libraryHeading=new TextView(a);libraryHeading.setText("Thư viện");libraryHeading.setTextSize(19);libraryHeading.setTypeface(null,Typeface.BOLD);libraryHeading.setGravity(Gravity.CENTER_VERTICAL);personalLibrary.addView(libraryHeading,new LinearLayout.LayoutParams(-1,dp(48)));
        personalLibrary.addView(recent.view);settings.addShelf(personalLibrary);settings.onNavigationChanged(this::searchChrome);refreshAppearance();
        style();
    }
    private void libraryPage(int tab){
        if(!active)return;
        if(xPlatform){if(xHistory==null)xHistory=new LibraryPanel(a,open,true);}else if(history==null)history=new LibraryPanel(a,open,false);
        library().prepareScope();library().view.selectPage(tab);
        select(HISTORY);
    }
    private Button icon(int glyph,String label,Runnable action){Button b=new PlayerIconButton(a,glyph,label);b.setBackground(UiStyle.ripple(a,Color.TRANSPARENT,12));b.setOnClickListener(v->action.run());return b;}
    private int theme(int attr,int fallback){android.util.TypedValue t=new android.util.TypedValue();return a.getTheme().resolveAttribute(attr,t,true)?t.data:fallback;}
    private int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private Button button(String text,Runnable action){Button b=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(a));b.setAllCaps(false);b.setText(text);b.setTextSize(14);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);b.setOnClickListener(v->action.run());return b;}
    private void style(){
        gear.setVisibility(page==SETTINGS?View.VISIBLE:View.GONE);libraryBack.setVisibility(page==HISTORY?View.VISIBLE:View.GONE);
        searchBar.setVisibility(page==EXPLORE&&!webPlatform?View.VISIBLE:View.GONE);
        String platform=(page==EXPLORE||page==SETTINGS)&&webPlatform?"Web":xPlatform?"X":"Bilibili";title.setText(page==SETTINGS?"Cá nhân · "+platform+" ▾":page==HISTORY?"Thư viện · "+platform+" ▾":platform+" ▾");
        title.setClickable(true);title.setContentDescription(title.isClickable()?"Chọn nền tảng · "+(page==EXPLORE&&webPlatform?"Web":xPlatform?"X":"Bilibili"):labels[page]);
        syncingNav=true;
        try{navFrame.setSelectedItemId((page==HISTORY?SETTINGS:page)+1);}finally{syncingNav=false;}
    }
    private boolean searchOpen(){return page==EXPLORE&&!webPlatform&&(xPlatform?xFeed!=null&&xFeed.searching():feed!=null&&feed.searching());}
    private void searchChrome(){boolean inSettings=page==SETTINGS&&settings.settingsOpen();int visibility=searchOpen()||inSettings?View.GONE:View.VISIBLE;boolean changed=navFrame.getVisibility()!=visibility;navFrame.setVisibility(visibility);if(changed)view.post(()->chromeChanged.run());scrollingHeader.searchMode(searchOpen()||inSettings);if(!searchOpen())scrollingHeader.allow(page!=SETTINGS);settings.body.setPadding(dp(16),dp(12),dp(16),dp(18)+bottomInset+(inSettings?0:dp(56)));if(inSettings||page==SETTINGS&&webPlatform)recent.hide();else if(active&&page==SETTINGS)recent.show(xPlatform);}
    private void scrollTop(){
        if(!searchOpen())scrollingHeader.reveal();
        if(page==EXPLORE){if(webPlatform&&webFeed!=null)webFeed.scrollTop();else if(xPlatform&&xFeed!=null)xFeed.scrollTop();else if(!xPlatform&&feed!=null)feed.scrollTop();}
        else if(page==FOLLOWING){PlatformVideoPanel panel=xPlatform?xFollowing:following;if(panel!=null)panel.scrollTop();}
        else if(page==HISTORY){if(library()!=null)library().scrollTop();}
        else settings.view.smoothScrollTo(0,0);
    }
    public void select(int target){
        if(target<EXPLORE||target>SETTINGS||target==page)return;
        if(target==HISTORY&&library()!=null)library().prepareScope();
        UiStyle.transition(content);detach();page=target;rememberNavigation();style();
        if(active)attach();
    }
    public boolean back(){if(page==SETTINGS&&settings.back())return true;if(page==HISTORY){select(SETTINGS);return true;}if(page==EXPLORE)return !webPlatform&&(xPlatform?xFeed!=null&&xFeed.back():feed!=null&&feed.back());select(EXPLORE);return true;}
    public void active(boolean visible){
        if(active==visible)return;active=visible;
        if(visible){attach();}
        else {recent.hide();if(following!=null)following.active(false);if(xFollowing!=null)xFollowing.active(false);if(feed!=null)feed.suspend();if(xFeed!=null)xFeed.suspend();if(webFeed!=null)webFeed.active(false);if(library()!=null)library().active(false);}
    }
    private void attach(){
        searchChrome();
        if(page==FOLLOWING){
            Consumer<VideoListItem> play=row->open.accept(VideoOpenRequest.open(row.url()));
            if(xPlatform){if(xFollowing==null)xFollowing=new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.FOLLOWING,play);}
            else if(following==null)following=new PlatformVideoPanel(a,CatalogMode.Platform.BILIBILI,CatalogMode.FOLLOWING,play);
            PlatformVideoPanel current=xPlatform?xFollowing:following;
            current.inset(bottomInset+dp(56));if(current.view.getParent()!=content){content.removeAllViews();content.addView(current.view,new FrameLayout.LayoutParams(-1,-1));}
            current.active(true);return;
        }
        if(page==EXPLORE){
            if(webPlatform){
                if(webFeed==null)webFeed=new WebSourcePanel(a,open);
                webFeed.active(true);webFeed.inset(bottomInset+dp(56));
                if(webFeed.view.getParent()!=content){content.removeAllViews();content.addView(webFeed.view,new FrameLayout.LayoutParams(-1,-1));}
                return;
            }
            if(xPlatform){
                if(xFeed==null){xFeed=new ExplorePanel(a,true,raw->open.accept(VideoOpenRequest.open(raw)));xFeed.onSearchChanged(this::searchChrome);}
                xFeed.resume();searchChrome();xFeed.inset(bottomInset+dp(56));
                if(xFeed.view.getParent()!=content){content.removeAllViews();content.addView(xFeed.view,new FrameLayout.LayoutParams(-1,-1));}
                return;
            }
            if(feed==null){feed=new ExplorePanel(a,false,raw->open.accept(VideoOpenRequest.open(raw)));feed.onSearchChanged(this::searchChrome);}feed.resume();searchChrome();feed.inset(bottomInset+dp(56));
            if(feed.view.getParent()!=content){content.removeAllViews();content.addView(feed.view,new FrameLayout.LayoutParams(-1,-1));}
        }else{
            if(page==HISTORY){
                if(xPlatform&&xHistory==null)xHistory=new LibraryPanel(a,open,true);
                if(!xPlatform&&history==null)history=new LibraryPanel(a,open,false);
                LibraryPanel current=library();if(current.view.getParent()!=content){content.removeAllViews();content.addView(current.view,new FrameLayout.LayoutParams(-1,-1));}current.inset(bottomInset+dp(56));current.active(true);
            }
            else {settings.platform(xPlatform,webPlatform);settings.refresh();if(settings.root.getParent()!=content){content.removeAllViews();content.addView(settings.root,new FrameLayout.LayoutParams(-1,-1));}}
        }
    }

    private void detach(){recent.hide();View child=content.getChildAt(0);if(child!=null)NativeMotion.reset(child);if(following!=null)following.active(false);if(xFollowing!=null)xFollowing.active(false);if(feed!=null)feed.suspend();if(xFeed!=null)xFeed.suspend();if(webFeed!=null)webFeed.active(false);if(library()!=null)library().active(false);content.removeAllViews();}
    public void close(){active(false);if(following!=null){following.close();following=null;}if(xFollowing!=null){xFollowing.close();xFollowing=null;}if(feed!=null){feed.close();feed=null;}if(xFeed!=null){xFeed.close();xFeed=null;}if(webFeed!=null){webFeed.close();webFeed=null;}if(history!=null){history.close();history=null;}if(xHistory!=null){xHistory.close();xHistory=null;}content.removeAllViews();}
    private void rememberNavigation(){TtsChoices.prefs(a).edit().putBoolean("browseX",xPlatform).putBoolean("browseWeb",webPlatform).putInt("browsePageV2",page).apply();}
    private int selectedPlatform(){return (page==EXPLORE||page==SETTINGS)&&webPlatform?2:xPlatform?1:0;}
    private void applyPlatform(int index){
        boolean explore=page==EXPLORE||page==SETTINGS,nextWeb=explore&&index==2,nextX=index==1;
        if(explore&&nextWeb==webPlatform&&(nextWeb||nextX==xPlatform)||!explore&&nextX==xPlatform)return;
        detach();if(explore)webPlatform=nextWeb;if(!nextWeb)xPlatform=nextX;
        rememberNavigation();style();if(active)attach();
    }
    private void choosePlatform(){
        boolean explore=page==EXPLORE||page==SETTINGS;
        String[] platforms=explore?new String[]{"Bilibili","X · video","Web · RSS / HTML"}:new String[]{"Bilibili","X · video"};
        UiDialogs.menu(a).setTitle("Nền tảng").setSingleChoiceItems(platforms,selectedPlatform(),(d,i)->{d.dismiss();applyPlatform(i);}).setNegativeButton("Đóng",null).show();
    }
    private void linkDialog(){
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(dp(20),dp(4),dp(20),0);
        EditText input=new EditText(a);input.setTextSize(15);input.setHint("Link Bilibili / X / web HTTPS");input.setSingleLine(false);input.setMaxLines(4);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);box.addView(input);
        Button paste=button("Dán từ clipboard",()->{try{ClipboardManager c=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);if(c.hasPrimaryClip()&&c.getPrimaryClip().getItemCount()>0)input.setText(c.getPrimaryClip().getItemAt(0).coerceToText(a));}catch(Exception ignored){}});box.addView(paste);
        androidx.appcompat.app.AlertDialog dialog=new com.google.android.material.dialog.MaterialAlertDialogBuilder(UiStyle.material(a)).setTitle("Mở video từ link").setView(box).setNegativeButton("Hủy",null).setPositiveButton("Mở",null).create();
        UiStyle.show(a,dialog);if(!dialog.isShowing())return;dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String raw=input.getText().toString();try{VideoLink.validate(raw);}catch(Exception e){input.setError(e.getMessage());return;}dialog.dismiss();open.accept(VideoOpenRequest.open(raw));});
    }
}

