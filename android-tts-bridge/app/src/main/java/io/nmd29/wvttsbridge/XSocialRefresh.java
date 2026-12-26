package io.nmd29.wvttsbridge;

import android.content.Context;

/** Invalidate only affected X account snapshots, never Bilibili or other stored data. */
final class XSocialRefresh {
    static boolean relevant(XTimeline.Mode m,AppEvents.Change change){
        if(change==AppEvents.Change.X_LIKE)return m==XTimeline.Mode.LIKES;
        if(change==AppEvents.Change.X_BOOKMARK)return m==XTimeline.Mode.BOOKMARKS;
        return change==AppEvents.Change.X_FOLLOW&&(m==XTimeline.Mode.FOLLOWING||m==XTimeline.Mode.FOR_YOU||XTimeline.peopleList(m));
    }
    static void changed(Context c,String scope,XActions.Kind kind){
        AppEvents.Change change=kind==XActions.Kind.LIKE?AppEvents.Change.X_LIKE:kind==XActions.Kind.BOOKMARK?AppEvents.Change.X_BOOKMARK:AppEvents.Change.X_FOLLOW;
        if(!scope.equals(XSessionStore.scope(c)))return;
        for(XTimeline.Mode mode:XTimeline.Mode.values())if(relevant(mode,change))
            FeedCache.removePlatform(c,PlatformSnapshot.key("x",scope,mode.name(),"",""));
        AppEvents.publish(change);
    }
}
