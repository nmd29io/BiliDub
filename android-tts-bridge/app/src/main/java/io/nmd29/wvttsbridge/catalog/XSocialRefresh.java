package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.history_storage.FeedCache;

import android.content.Context;

/** Invalidate only affected X account snapshots, never Bilibili or other stored data. */
final class XSocialRefresh {
    static boolean relevant(CatalogMode m,AppEvents.Change change){
        if(change==AppEvents.Change.X_LIKE)return m==CatalogMode.LIKES;
        if(change==AppEvents.Change.X_BOOKMARK)return m==CatalogMode.BOOKMARKS;
        return change==AppEvents.Change.X_FOLLOW&&(m==CatalogMode.FOLLOWING||m==CatalogMode.FOR_YOU||m!=null&&m.peopleList());
    }
    static void changed(Context c,String scope,XActions.Kind kind){
        AppEvents.Change change=kind==XActions.Kind.LIKE?AppEvents.Change.X_LIKE:kind==XActions.Kind.BOOKMARK?AppEvents.Change.X_BOOKMARK:AppEvents.Change.X_FOLLOW;
        if(!scope.equals(XSessionStore.scope(c)))return;
        for(CatalogMode mode:CatalogMode.values())if(CatalogMode.Platform.X.supports(mode)&&relevant(mode,change))
            FeedCache.removePlatform(c,PlatformSnapshot.key("x",scope,mode.name(),"",""));
        AppEvents.publish(change);
    }
}
