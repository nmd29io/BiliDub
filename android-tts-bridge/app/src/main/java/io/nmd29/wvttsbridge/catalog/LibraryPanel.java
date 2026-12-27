package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.history_storage.HistoryPanel;
import io.nmd29.wvttsbridge.player_ui.PlayerContentTabs;
import io.nmd29.wvttsbridge.playback.VideoOpenRequest;

import android.app.Activity;
import android.view.View;
import java.util.function.Consumer;

/** Shared library for both platforms. Switching pages does not load previews. */
public final class LibraryPanel implements AutoCloseable {
    public final PlayerContentTabs view;
    private final HistoryPanel history;
    private final PlatformVideoPanel likes,saved;
    private int page;
    private final Activity host;private final boolean x;private String restoredScope="";
    private boolean active,closed;
    public LibraryPanel(Activity host,Consumer<VideoOpenRequest> open,boolean x){
        this.host=host;this.x=x;history=new HistoryPanel(host,open,x);
        Consumer<VideoListItem> play=row->open.accept(VideoOpenRequest.open(row.url()));
        likes=x?new PlatformVideoPanel(host,CatalogMode.Platform.X,CatalogMode.LIKES,play):new PlatformVideoPanel(host,CatalogMode.Platform.BILIBILI,CatalogMode.LIKES,play);
        saved=x?new PlatformVideoPanel(host,CatalogMode.Platform.X,CatalogMode.BOOKMARKS,play):new PlatformVideoPanel(host,CatalogMode.Platform.BILIBILI,CatalogMode.SAVED,play);
        view=new PlayerContentTabs(host,new View[]{history.view,likes.view,saved.view},new String[]{"Đã xem","Đã thích","Đã lưu"},"library.tabs",this::prepareScope,this::select);
    }
    public void applyUiLayout(){view.applyUiLayout();history.applyUiLayout();likes.applyUiLayout();saved.applyUiLayout();}
    public void prepareScope(){
        history.prepareScope();likes.prepareScope();saved.prepareScope();
        String scope=x?"x-"+XSessionStore.scope(host):"bili-"+BiliAccountStore.feedScope(host);
        if(!scope.equals(restoredScope)){
            restoredScope=scope;int next=Math.max(0,Math.min(2,host.getSharedPreferences("platform_nav",0).getInt(scope+"-library",0)));
            boolean was=active;active=false;view.selectPage(next);page=next;active=was;
        }
    }
    private void select(int next){deactivate();page=next;if(!restoredScope.isEmpty())host.getSharedPreferences("platform_nav",0).edit().putInt(restoredScope+"-library",page).apply();if(active)activate();}
    private void activate(){if(page==0)history.active(true);else if(page==1)likes.active(true);else saved.active(true);}
    private void deactivate(){history.active(false);likes.active(false);saved.active(false);}
    public void active(boolean value){
        if(closed)return;
        if(value){prepareScope();active=true;activate();}
        else {active=false;view.cancel();deactivate();}
    }
    public boolean handlesSwipe(int direction,float x,float y){return view.handlesSwipe(direction,x,y)||page==0&&history.handlesSwipe(direction,x,y);}
    public void inset(int px){history.inset(px);likes.inset(px);saved.inset(px);}
    public boolean back(){if(page==0)return false;view.selectPage(0);return true;}
    public void close(){if(closed)return;active(false);closed=true;history.close();likes.close();saved.close();}
}

