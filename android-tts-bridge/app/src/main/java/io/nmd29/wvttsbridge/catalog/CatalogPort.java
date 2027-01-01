package io.nmd29.wvttsbridge.catalog;
import java.util.*;
interface CatalogPort extends AutoCloseable {
    int MAX_ACCOUNT_ROWS=10000;
    interface Access {String scope();boolean signedIn();CatalogPort open()throws Exception;}
    final class Folder {final String id,title;Folder(String id,String title){this.id=id;this.title=title;}}
    final class Query {
        final CatalogMode mode;final String subject,cursor,folder,author;final int requestedPage;final boolean reset;final List<Folder> folders;
        Query(CatalogMode mode,String subject,String cursor,int requestedPage,boolean reset,String folder,List<Folder> folders){this(mode,subject,cursor,requestedPage,reset,folder,folders,"");}
        Query(CatalogMode mode,String subject,String cursor,int requestedPage,boolean reset,String folder,List<Folder> folders,String author){this.mode=Objects.requireNonNull(mode);this.author=author;this.subject=subject;this.cursor=cursor;this.requestedPage=requestedPage;this.reset=reset;this.folder=folder;this.folders=Collections.unmodifiableList(new ArrayList<>(folders));}
    }
    final class Page {
        final List<? extends VideoListItem> rows;final String cursor,folder;final List<Folder> folders;
        Page(List<? extends VideoListItem> rows,String cursor,String folder,List<Folder> folders){this.rows=Collections.unmodifiableList(new ArrayList<>(rows));this.cursor=cursor;this.folder=folder;this.folders=Collections.unmodifiableList(new ArrayList<>(folders));}
    }
    final class Comment {final String id,user,message;final long time,likes,replies;Comment(String id,String user,String message,long time,long likes,long replies){this.id=id;this.user=user;this.message=message;this.time=time;this.likes=likes;this.replies=replies;}}
    final class Comments {final List<Comment> rows;final String cursor;final boolean more;Comments(List<Comment> rows,String cursor,boolean more){this.rows=Collections.unmodifiableList(new ArrayList<>(rows));this.cursor=cursor;this.more=more;}}
    Page videos(Query query)throws Exception;
    Comments replies(String id,String root,int page,String cursor)throws Exception;
    Comments comments(String id,int page,String cursor,boolean newest)throws Exception;
    @Override void close();
}
