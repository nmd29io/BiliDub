package io.nmd29.wvttsbridge;

import android.content.Context;
import java.util.*;

/** Catalog adapter: all endpoint selection and cursor normalization stays outside list UI. */
final class PlatformCatalog implements AutoCloseable {
    private final XSource x;
    private final BiliSource bili;
    PlatformCatalog(Context app,boolean isX)throws Exception{
        x=isX?new XSource(XSessionStore.read(app)):null;bili=isX?null:new BiliSource(app);
    }
    static final class Page {
        final List<? extends VideoListItem> rows;
        final String cursor,folder;
        final List<BiliLibrary.Folder> folders;
        Page(List<? extends VideoListItem> rows,String cursor,String folder,List<BiliLibrary.Folder> folders){
            this.rows=rows;this.cursor=cursor;this.folder=folder;this.folders=folders;
        }
    }
    Page videos(XTimeline.Mode mode,BiliFeed.Mode feed,BiliLibrary.Mode library,String channel,String related,
                String query,String cursor,int requestedPage,boolean reset,String folder,List<BiliLibrary.Folder> folders)throws Exception{
        if(x!=null){XTimeline.Page page=x.browse(mode,query,cursor);return new Page(page.rows,page.cursor,folder,folders);}
        List<BiliLibrary.Folder> available=folders;String chosen=folder;
        if(library==BiliLibrary.Mode.SAVED&&(available.isEmpty()||reset)){
            available=bili.libraryFolders();boolean found=false;for(BiliLibrary.Folder item:available)if(item.id.equals(chosen))found=true;
            if(!found&&!available.isEmpty())chosen=available.get(0).id;
        }
        int page=feed!=null?requestedPage:cursor.isEmpty()?1:Integer.parseInt(cursor);
        BiliFeed.Page result;
        if(feed!=null)result=bili.feed(feed,feed==BiliFeed.Mode.FOLLOWING?cursor:query,page);
        else if(related!=null)result=bili.feed(BiliFeed.Mode.RELATED,related,1);
        else if(!channel.isEmpty())result=bili.channelVideos(channel,page);
        else result=bili.library(library,chosen,page);
        return new Page(result.items,result.more?(feed==BiliFeed.Mode.FOLLOWING?result.cursor:String.valueOf(page+1)):"",chosen,available);
    }
    static final class Comments {
        final List<BiliCommunity.Comment> rows;final String cursor;final boolean more;
        Comments(List<BiliCommunity.Comment> rows,String cursor,boolean more){this.rows=rows;this.cursor=cursor;this.more=more;}
    }
    Comments comments(String id,int page,String cursor,boolean newest)throws Exception{
        if(x!=null){
            XTimeline.Page result=x.comments(id,cursor);
            List<BiliCommunity.Comment> rows=new ArrayList<>();
            for(XTimeline.Row row:result.rows)rows.add(new BiliCommunity.Comment(row.key(),row.title(),row.detail(),0,-1,-1));
            return new Comments(rows,result.cursor,!result.cursor.isEmpty()&&!result.cursor.equals(cursor));
        }
        BiliCommunity.Comments result=bili.comments(id,page,cursor,newest);
        return new Comments(result.rows,result.cursor,result.more);
    }
    @Override public void close(){if(x!=null)x.close();if(bili!=null)bili.close();}
}
