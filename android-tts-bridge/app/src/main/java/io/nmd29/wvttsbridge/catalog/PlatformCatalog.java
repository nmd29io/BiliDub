package io.nmd29.wvttsbridge.catalog;
import android.content.Context;
import java.util.*;
final class PlatformCatalog implements CatalogPort {
    private final XSource x;private final BiliSource bili;private final CatalogMode.Platform platform;
    static Access access(Context context,CatalogMode.Platform platform){
        if(platform==CatalogMode.Platform.WEB)throw new IllegalArgumentException("Web uses site browse");
        Context app=context.getApplicationContext();boolean isX=platform==CatalogMode.Platform.X;
        return new Access(){
            public String scope(){return isX?XSessionStore.scope(app):BiliAccountStore.feedScope(app);}
            public boolean signedIn(){return isX?XSessionStore.present(app):BiliAccountStore.exists(app);}
            public CatalogPort open()throws Exception{return new PlatformCatalog(app,platform);}
        };
    }
    private PlatformCatalog(Context app,CatalogMode.Platform platform)throws Exception{this.platform=platform;boolean isX=platform==CatalogMode.Platform.X;x=isX?new XSource(XSessionStore.read(app)):null;bili=isX?null:new BiliSource(app);}
    public Page videos(Query q)throws Exception{
        if(!platform.supports(q.mode))throw new IllegalArgumentException("Unsupported catalog query");
        if(x!=null&&q.mode==CatalogMode.RELATED){XTimeline.Page page=x.related(q.subject,q.author,q.cursor);return new Page(page.rows,page.cursor,q.folder,q.folders);}
        if(x!=null){XTimeline.Page page=x.browse(XTimeline.Mode.valueOf(q.mode.name()),q.subject,q.cursor);return new Page(page.rows,page.cursor,q.folder,q.folders);}
        if(q.mode==CatalogMode.FOLLOWED_USERS)return bili.followedChannels(q.cursor.isEmpty()?1:Integer.parseInt(q.cursor));
        List<Folder> available=q.folders;String chosen=q.folder;
        if(q.mode==CatalogMode.SAVED&&(available.isEmpty()||q.reset)){
            available=new ArrayList<>();for(BiliLibrary.Folder item:bili.libraryFolders())available.add(new Folder(item.id,item.title));
            boolean found=false;for(Folder item:available)if(item.id.equals(chosen))found=true;
            if(!found&&!available.isEmpty())chosen=available.get(0).id;
        }
        boolean feed=q.mode.biliFeed()&&q.mode!=CatalogMode.RELATED;
        int page=feed?q.requestedPage:q.cursor.isEmpty()?1:Integer.parseInt(q.cursor);
        BiliFeed.Page result;
        if(feed)result=bili.feed(BiliFeed.Mode.valueOf(q.mode.name()),q.mode==CatalogMode.FOLLOWING?q.cursor:q.subject,page);
        else if(q.mode==CatalogMode.RELATED)result=bili.feed(BiliFeed.Mode.RELATED,q.subject,1);
        else if(q.mode==CatalogMode.CHANNEL)result=bili.channelVideos(q.subject,page);
        else result=bili.library(BiliLibrary.Mode.valueOf(q.mode.name()),chosen,page);
        return new Page(result.items,result.more?(q.mode==CatalogMode.FOLLOWING?result.cursor:String.valueOf(page+1)):"",chosen,available);
    }
    public Comments replies(String id,String root,int page,String cursor)throws Exception{
        if(x!=null)return comments(root,page,cursor,false);
        BiliCommunity.Comments result=bili.replies(id,root,page);List<Comment> rows=new ArrayList<>();
        for(BiliCommunity.Comment row:result.rows)rows.add(new Comment(row.id,row.user,row.message,row.time,row.likes,row.replies));return new Comments(rows,result.cursor,result.more);
    }
    public Comments comments(String id,int page,String cursor,boolean newest)throws Exception{
        List<Comment> rows=new ArrayList<>();
        if(x!=null){XTimeline.Page result=x.comments(id,cursor);for(XTimeline.Row row:result.rows)rows.add(new Comment(row.commentId,row.title(),row.detail(),0,row.commentLikes,row.commentReplies));return new Comments(rows,result.cursor,!result.cursor.isEmpty()&&!result.cursor.equals(cursor));}
        BiliCommunity.Comments result=bili.comments(id,page,cursor,newest);
        for(BiliCommunity.Comment row:result.rows)rows.add(new Comment(row.id,row.user,row.message,row.time,row.likes,row.replies));return new Comments(rows,result.cursor,result.more);
    }
    public void close(){if(x!=null)x.close();if(bili!=null)bili.close();}
}
