package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.view.View;
import java.util.function.Consumer;

/** Shared library for both platforms. Switching pages does not load previews. */
final class LibraryPanel implements AutoCloseable {
    final PlayerContentTabs view;
    private final HistoryPanel history;
    private final PlatformVideoPanel likes,saved;
    private int page;
    private boolean active,closed;
    LibraryPanel(Activity host,Consumer<VideoOpenRequest> open,boolean x){
        history=new HistoryPanel(host,open,x);
        Consumer<VideoListItem> play=row->open.accept(VideoOpenRequest.open(row.url()));
        likes=x?new PlatformVideoPanel(host,XTimeline.Mode.LIKES,play):new PlatformVideoPanel(host,BiliLibrary.Mode.LIKES,play);
        saved=x?new PlatformVideoPanel(host,XTimeline.Mode.BOOKMARKS,play):new PlatformVideoPanel(host,BiliLibrary.Mode.SAVED,play);
        view=new PlayerContentTabs(host,new View[]{history.view,likes.view,saved.view},new String[]{"Đã xem","Đã thích","Đã lưu"},this::prepareScope,this::select);
    }
    void prepareScope(){history.prepareScope();likes.prepareScope();saved.prepareScope();}
    private void select(int next){deactivate();page=next;if(active)activate();}
    private void activate(){if(page==0)history.active(true);else if(page==1)likes.active(true);else saved.active(true);}
    private void deactivate(){history.active(false);likes.active(false);saved.active(false);}
    void active(boolean value){
        if(closed)return;
        if(value){prepareScope();active=true;activate();}
        else {active=false;view.cancel();deactivate();}
    }
    boolean handlesSwipe(int direction,float x,float y){return view.handlesSwipe(direction,x,y)||page==0&&history.handlesSwipe(direction,x,y);}
    void inset(int px){history.inset(px);likes.inset(px);saved.inset(px);}
    boolean back(){if(page==0)return false;view.selectPage(0);return true;}
    public void close(){if(closed)return;active(false);closed=true;history.close();likes.close();saved.close();}
}
