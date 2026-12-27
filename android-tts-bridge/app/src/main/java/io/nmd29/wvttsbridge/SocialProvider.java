package io.nmd29.wvttsbridge;

import android.content.Context;
import java.util.*;

/** Normalized interaction state. Network/authentication and platform semantics stay in adapters. */
interface SocialProvider {
    enum Kind { LIKE, SAVE, FOLLOW }
    final class Folder {
        final String id,title;final boolean selected;
        Folder(String id,String title,boolean selected){this.id=id;this.title=title;this.selected=selected;}
    }
    final class Post {
        final Boolean liked,saved;final List<Folder> folders;
        Post(Boolean liked,Boolean saved,List<Folder> folders){this.liked=liked;this.saved=saved;this.folders=Collections.unmodifiableList(new ArrayList<>(folders));}
    }
    final class Author {
        final String id,name,bio,cover;final long follows,followers;final int relation;
        Author(String id,String name,String bio,String cover,long follows,long followers,int relation){
            this.id=id;this.name=name;this.bio=bio;this.cover=cover;this.follows=follows;this.followers=followers;this.relation=relation;
        }
    }
    String platform();
    String scope();
    boolean signed();
    boolean folderSave();
    default boolean explicitUnknownFollow(){return false;}
    Post post(String id)throws Exception;
    Author author(String id)throws Exception;
    Post changePost(Kind kind,String id,boolean on,String folder,String scope)throws Exception;
    Author follow(String id,Author before,boolean on,String scope)throws Exception;

    static SocialProvider x(Context context){return new X(context.getApplicationContext());}
    static SocialProvider bili(Context context){return new Bili(context.getApplicationContext());}
    final class X implements SocialProvider {
        private final Context app;
        X(Context app){this.app=app;}
        public String platform(){return "x";}
        public String scope(){return XSessionStore.scope(app);}
        public boolean signed(){return XSessionStore.present(app);}
        public boolean folderSave(){return false;}
        private Author normalize(XActions.Profile p,XSession session){
            int relation=session==null?-1:p.id.equals(session.userId)?-2:p.restricted?128:p.following==null?-1:p.following?2:0;
            return new Author(p.id,p.name+" · @"+p.handle,p.bio,p.cover,p.follows,p.followers,relation);
        }
        private Post normalize(XActions.TweetState t){return new Post(t.liked,t.saved,Collections.emptyList());}
        public Post post(String id)throws Exception{try(XSource s=new XSource(XSessionStore.read(app))){return normalize(s.tweetState(id));}}
        public Author author(String id)throws Exception{XSession session=XSessionStore.read(app);try(XSource s=new XSource(session)){return normalize(s.profile(id),session);}}
        private void check(String expected)throws java.io.IOException{if(!expected.equals(scope()))throw new java.io.IOException("Phiên thay đổi");}
        public Post changePost(Kind kind,String id,boolean on,String folder,String expected)throws Exception{
            check(expected);XActions.Kind action=kind==Kind.LIKE?XActions.Kind.LIKE:XActions.Kind.BOOKMARK;
            try(XSource s=new XSource(XSessionStore.read(app))){check(expected);return normalize(s.changeTweetState(action,id,on));}
            finally{XSocialRefresh.changed(app,expected,action);}
        }
        public Author follow(String id,Author before,boolean on,String expected)throws Exception{
            check(expected);XSession session=XSessionStore.read(app);
            try(XSource s=new XSource(session)){check(expected);return normalize(s.changeFollowProfile(id,before.id,on),session);}
            finally{XSocialRefresh.changed(app,expected,XActions.Kind.FOLLOW);}
        }
    }
    final class Bili implements SocialProvider {
        private final Context app;
        Bili(Context app){this.app=app;}
        public String platform(){return "bili";}
        public String scope(){return BiliAccountStore.feedScope(app);}
        public boolean signed(){return BiliAccountStore.exists(app);}
        public boolean folderSave(){return true;}
        public boolean explicitUnknownFollow(){return true;}
        public Post post(String id)throws Exception{try(BiliSource s=new BiliSource(app)){return s.socialPost(id);}}
        public Author author(String id)throws Exception{
            try(BiliSource s=new BiliSource(app)){return author(s,id);}
        }
        private Author author(BiliSource s,String id){
            long count=-1;int relation=-1;
            try{count=s.followers(id);}catch(Exception ignored){}
            if(signed())try{relation=s.followStatus(id);}catch(Exception ignored){}
            return new Author(id,"","","",-1,count,relation);
        }
        public Post changePost(Kind kind,String id,boolean on,String folder,String expected)throws Exception{
            try(BiliSource s=new BiliSource(app)){return s.changeSocialPost(kind,id,on,folder,expected);}
            finally{
                if(expected.equals(scope())){
                    if(kind==Kind.LIKE)FeedCache.removePlatform(app,PlatformSnapshot.key("bili",expected,BiliLibrary.Mode.LIKES.name(),"",""));
                    else FeedCache.removePlatform(app,PlatformSnapshot.key("bili",expected,BiliLibrary.Mode.SAVED.name(),"",folder));
                    AppEvents.publish(kind==Kind.LIKE?AppEvents.Change.BILI_LIKE:AppEvents.Change.BILI_SAVE);
                }
            }
        }
        public Author follow(String id,Author before,boolean on,String expected)throws Exception{
            try(BiliSource s=new BiliSource(app)){
                if(!expected.equals(scope()))throw new java.io.IOException("Phiên thay đổi");
                int state=-1;try{state=s.followStatus(id);}catch(Exception e){if(!on||before.relation!=-1)throw e;}
                if(state!=-1&&!BiliCommunity.canModify(state))throw new java.io.IOException("Không thể thay đổi theo dõi");
                boolean changed=state==-1||BiliCommunity.followed(state)!=on;
                if(changed)s.followChannel(id,on,expected);
                int relation;try{relation=s.followStatus(id);}catch(Exception e){if(!changed)throw e;relation=on?2:0;BridgeLog.add("Theo dõi · POST đã xác nhận · đọc lại thất bại");}
                if(!BiliCommunity.canModify(relation)||BiliCommunity.followed(relation)!=on)throw new java.io.IOException("Chưa xác nhận theo dõi");
                return new Author(id,"","","",-1,before.followers,relation);
            }
        }
    }
}
