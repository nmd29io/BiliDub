package io.nmd29.wvttsbridge.catalog;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.history_storage.CoverLoader;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.shell.MainActivity;
import com.google.android.material.tabs.TabLayout;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.app.*;
import android.widget.*;
import android.view.*;
import java.util.function.Consumer;

/** Native profile and paginated account lists, using the existing video panel and cache. */
public final class AuthorPanel implements AutoCloseable {
    public final LinearLayout view;
    private final Activity host;private final Consumer<String> open;private final SocialProvider provider;private final boolean x;
    private final TextView name,bio,counts;private final ImageView avatar;
    private final LinearLayout actions;private final TabLayout tabs;
    private final PlatformVideoPanel list;
    private SocialControls controls;
    private String handle="";
    private boolean active,closed;private String scope="";
    private CatalogMode mode=CatalogMode.PROFILE;
    public AuthorPanel(Activity host,String handle,Consumer<String> open){this(host,SocialProvider.x(host),handle,"","",open);}
    public AuthorPanel(Activity host,SocialProvider provider,String handle,String initialName,String initialAvatar,Consumer<String> open){
        this.host=host;this.open=open;this.provider=provider;this.x="x".equals(provider.platform());view=new LinearLayout(host);view.setOrientation(1);
        AuthorHeader header=new AuthorHeader(host);view.addView(header);avatar=header.avatar;name=header.name;bio=header.bio;counts=header.counts;actions=header.actions;
        tabs=new TabLayout(UiStyle.material(host));UiStyle.tintWidget(tabs);view.addView(tabs);
        Consumer<VideoListItem> select=r->{if(!r.url().isEmpty())open.accept(r.url());else if(x&&!r.handle().isEmpty())selectProfile(r.handle());};
        list=x?new PlatformVideoPanel(host,CatalogMode.Platform.X,CatalogMode.PROFILE,select):new PlatformVideoPanel(host,handle,select);
        view.addView(list.view,new LinearLayout.LayoutParams(-1,0,1));
        selectProfile(handle);
        if(!initialName.isEmpty())name.setText(initialName);if(!initialAvatar.isEmpty()){avatar.setVisibility(View.VISIBLE);CoverLoader.bind(avatar,initialAvatar,FeedCache.epoch());}
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private void tab(String label,CatalogMode next){tabs.addTab(tabs.newTab().setText(label).setTag(next),false);}
    private void mode(CatalogMode next){mode=next;for(int i=0;i<tabs.getTabCount();i++){TabLayout.Tab tab=tabs.getTabAt(i);if(tab.getTag()==next&&tabs.getSelectedTabPosition()!=i){tabs.selectTab(tab);break;}}if(x)list.select(next,handle);if(active)list.active(true);}
    private void selectProfile(String next){
        if(closed||x&&!next.isEmpty()&&!next.matches("[A-Za-z0-9_]{1,15}")||!x&&!next.matches("[1-9][0-9]{0,19}"))return;
        handle=next;avatar.setImageDrawable(null);avatar.setTag(null);avatar.setVisibility(View.GONE);name.setText(next.isEmpty()?"Tài khoản của bạn":x?"@"+next:"Chủ kênh");bio.setText("");counts.setText("");
        if(controls!=null)controls.close();controls=null;actions.removeAllViews();tabs.clearOnTabSelectedListeners();tabs.removeAllTabs();
        if(!next.isEmpty()){
            controls=new SocialControls(host,provider,"",next,p->{
                if(!handle.equals(next))return;
                if(!p.name.isEmpty())name.setText(p.name);
                if(!p.cover.isEmpty()){avatar.setVisibility(View.VISIBLE);CoverLoader.bind(avatar,p.cover,FeedCache.epoch());}
                bio.setText(p.bio);bio.setVisibility(p.bio.isEmpty()?View.GONE:View.VISIBLE);
                counts.setText((p.follows<0?"":UiStyle.count(p.follows)+" đang theo dõi")+(p.followers<0?"":(p.follows<0?"":" · ")+UiStyle.count(p.followers)+" người theo dõi"));
                counts.setVisibility(counts.length()==0?View.GONE:View.VISIBLE);
            });
            actions.addView(controls.view,new LinearLayout.LayoutParams(-1,-2));if(x)tab("Video",CatalogMode.PROFILE);
            if(active)controls.active(true);
        }
        if(x){tab("Đang theo dõi",CatalogMode.FOLLOWED_USERS);tab("Người theo dõi",CatalogMode.FOLLOWERS);}else tabs.setVisibility(View.GONE);
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){public void onTabSelected(TabLayout.Tab tab){if(mode!=tab.getTag())mode((CatalogMode)tab.getTag());}public void onTabUnselected(TabLayout.Tab tab){}public void onTabReselected(TabLayout.Tab tab){list.scrollTop();}});
        mode(next.isEmpty()?CatalogMode.FOLLOWED_USERS:CatalogMode.PROFILE);
    }
    public void active(boolean value){if(closed)return;active=value;if(controls!=null)controls.active(value);String next=provider.scope();if(!scope.equals(next)){scope=next;if(x)list.select(mode,handle);}list.active(value);}
    public void close(){if(closed)return;closed=true;if(controls!=null)controls.close();list.close();}
    public static void show(Activity host,String handle,Consumer<String> open){
        final AlertDialog[] holder=new AlertDialog[1];AuthorPanel panel=new AuthorPanel(host,handle,url->{if(holder[0]!=null)holder[0].dismiss();open.accept(url);});
        AlertDialog dialog=UiDialogs.alert(host).setTitle("Trang tác giả").setView(panel.view).setNegativeButton("Đóng",null).create();holder[0]=dialog;
        dialog.setOnDismissListener(d->panel.close());if(!UiDialogs.show(host,dialog)){panel.close();return;}
        if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,(int)(host.getResources().getDisplayMetrics().heightPixels*.82));
        panel.active(true);
    }
}
