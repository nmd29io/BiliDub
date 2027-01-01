package io.nmd29.wvttsbridge.catalog;

import java.io.IOException;
import java.util.*;
import okhttp3.HttpUrl;
import org.json.*;

/** Public web API endpoints and bounded, identity-checked community response parsing. */
final class BiliCommunity {
    private static JSONObject data(JSONObject root,String label)throws Exception{
        JSONObject d=root.optJSONObject("data");if(root.optInt("code",-1)!=0||d==null)throw new IOException(label+" · API "+root.optInt("code",-1));return d;
    }
    static String mid(String value){if(value==null||!value.matches("[1-9][0-9]{0,19}"))throw new IllegalArgumentException("ID kênh không hợp lệ");return value;}
    static HttpUrl.Builder api(String path){return Objects.requireNonNull(HttpUrl.parse("https://api.bilibili.com"+path)).newBuilder();}
    static HttpUrl channel(String mid,int page){
        if(page<1||page>100)throw new IllegalArgumentException("Trang không hợp lệ");
        return api("/x/space/wbi/arc/search").addQueryParameter("mid",mid(mid)).addQueryParameter("pn",""+page)
            .addQueryParameter("ps","20").addQueryParameter("tid","0").addQueryParameter("order","pubdate")
            .addQueryParameter("platform","web").addQueryParameter("web_location","1550101").build();
    }
    static final int FOLLOWING_PAGE_SIZE=50,FOLLOWING_MAX_PAGES=CatalogPort.MAX_ACCOUNT_ROWS/FOLLOWING_PAGE_SIZE;
    static HttpUrl following(String ownMid,int page){
        if(page<1||page>FOLLOWING_MAX_PAGES)throw new IllegalArgumentException("Trang theo dõi không hợp lệ");
        return api("/x/relation/followings").addQueryParameter("vmid",mid(ownMid))
            .addQueryParameter("pn",String.valueOf(page)).addQueryParameter("ps",String.valueOf(FOLLOWING_PAGE_SIZE))
            .build();
    }
    /** Accounts are not playable rows: keep URL and video identifiers empty. */
    static final class FollowedChannel implements VideoListItem {
        final String mid,name,face,bio;
        FollowedChannel(String mid,String name,String face,String bio){this.mid=mid;this.name=name;this.face=face;this.bio=bio;}
        public String key(){return mid;}
        public String titleId(){return "bili-channel:"+mid;}
        public String originalTitle(){return name;}
        public String title(){return name;}
        public String detail(){return bio.isEmpty()?"UID "+mid:bio;}
        public String url(){return "";}
        public String cover(){return face;}
        public String authorKey(){return mid;}
        public String authorName(){return name;}
        public String authorAvatar(){return face;}
    }
    static CatalogPort.Page followingPage(JSONObject root,String ownMid,int page)throws Exception{
        mid(ownMid);if(page<1||page>FOLLOWING_MAX_PAGES)throw new IllegalArgumentException("Trang theo dõi không hợp lệ");
        JSONObject d=data(root,"Bilibili · danh sách kênh");
        if(d.has("mid")&&!ownMid.equals(d.optString("mid")))throw new IOException("Bilibili · tài khoản không khớp");
        JSONArray list=d.optJSONArray("list");long total=d.optLong("total",-1);
        if(list==null&&total==0)list=new JSONArray();
        if(list==null||list.length()>FOLLOWING_PAGE_SIZE)throw new IOException("Bilibili · phản hồi danh sách kênh không hợp lệ");
        List<VideoListItem> channels=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<list.length();i++){
            JSONObject row=list.optJSONObject(i);if(row==null)continue;
            String id=row.optString("mid");if(!id.matches("[1-9][0-9]{0,19}")||ownMid.equals(id)||!seen.add(id))continue;
            String name=BiliFeed.clean(row.optString("uname"));
            channels.add(new FollowedChannel(id,name.isEmpty()?"UID "+id:name,BiliFeed.cover(row.optString("face")),BiliFeed.clean(row.optString("sign"))));
        }
        boolean more=page<FOLLOWING_MAX_PAGES&&list.length()>0&&(total<0?list.length()==FOLLOWING_PAGE_SIZE:(long)page*FOLLOWING_PAGE_SIZE<total);
        return new CatalogPort.Page(channels,more?String.valueOf(page+1):"","",Collections.emptyList());
    }
    static long followers(JSONObject root,String mid)throws Exception{
        JSONObject d=data(root,"Người theo dõi");
        return mid(mid).equals(d.optString("mid"))?d.optLong("follower",-1):-1;
    }
    static HttpUrl relation(String mid){return api("/x/relation").addQueryParameter("fid",mid(mid)).build();}
    static HttpUrl modify(){return api("/x/relation/modify")
        .addQueryParameter("statistics","{\"appId\":100,\"platform\":5}")
        .addQueryParameter("x-bili-device-req-json","{\"platform\":\"web\",\"device\":\"pc\",\"spmid\":\"333.1387\"}").build();}
    static int relationState(JSONObject root,String mid)throws Exception{
        JSONObject d=data(root,"Theo dõi");
        if(!mid(mid).equals(d.optString("mid",mid)))throw new IOException("Kênh không khớp");
        int state=d.optInt("attribute",-1);if(state!=0&&state!=1&&state!=2&&state!=6&&state!=128)throw new IOException("Thiếu trạng thái theo dõi");return state;
    }
    static boolean followed(int state){return state==2||state==6;}
    static boolean canModify(int state){return state==0||followed(state);}
    /** Log only bounded internal categories; never remote message text or credentials. */
    static String followError(Exception ex){
        String message=ex.getMessage();if(message!=null){
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:API|HTTP) -?[0-9]{1,5}$").matcher(message);
            if(m.find())return m.group();
            if(message.contains("thiếu CSRF")||message.startsWith("Đăng nhập"))return "Cần đăng nhập lại";
            if(message.startsWith("Phiên"))return "Phiên đã thay đổi";
        }
        return ex.getClass().getSimpleName();
    }
    static HttpUrl comments(String aid,int page,String cursor,boolean loggedIn,boolean newest)throws Exception{
        if(page<1||page>100||cursor==null||cursor.length()>4096)throw new IllegalArgumentException("Trang bình luận không hợp lệ");
        HttpUrl.Builder b=api(loggedIn?"/x/v2/reply":"/x/v2/reply/main").addQueryParameter("oid",mid(aid)).addQueryParameter("type","1");
        if(loggedIn)b.addQueryParameter("sort",newest?"0":"1").addQueryParameter("pn",""+page).addQueryParameter("ps","20");
        else b.addQueryParameter("mode",newest?"2":"3").addQueryParameter("pagination_str",new JSONObject().put("offset",cursor).toString());
        return b.build();
    }
    static HttpUrl replies(String aid,String root,int page){
        if(page<1||page>100)throw new IllegalArgumentException("Trang trả lời không hợp lệ");
        return api("/x/v2/reply/reply").addQueryParameter("oid",mid(aid)).addQueryParameter("type","1").addQueryParameter("root",mid(root)).addQueryParameter("pn",""+page).addQueryParameter("ps","20").build();
    }
    static Comments replyPage(JSONObject response,String aid,String root,int page)throws Exception{
        JSONObject d=data(response,"Câu trả lời"),parent=d.optJSONObject("root");
        if(parent==null||!root.equals(parent.optString("rpid"))||!aid.equals(parent.optString("oid",aid)))throw new IOException("Gốc bình luận không khớp");
        JSONArray a=d.optJSONArray("replies"),valid=new JSONArray();
        if(a!=null)for(int i=0;i<Math.min(100,a.length());i++){JSONObject o=a.optJSONObject(i);if(o!=null&&root.equals(o.optString("root",root)))valid.put(o);}
        ArrayList<Comment> result=new ArrayList<>();append(result,new HashSet<>(),valid,aid);
        JSONObject paging=d.optJSONObject("page");long count=paging==null?-1:paging.optLong("count",-1);
        return new Comments(result,page<100&&a!=null&&a.length()>0&&(count<0?a.length()>=20:page*20L<count),"");
    }
    static BiliFeed.Page channelPage(JSONObject root,int page,String owner)throws Exception{
        JSONObject d=data(root,"Video của kênh"),list=d.optJSONObject("list");
        JSONArray a=list==null?null:list.optJSONArray("vlist");
        if(a==null)throw new IOException("Thiếu danh sách video");
        ArrayList<BiliFeed.Item> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<a.length()&&i<100;i++){
            JSONObject o=a.optJSONObject(i);if(o==null)continue;
            String id=o.optString("bvid"),title=BiliFeed.clean(o.optString("title"));
            if(!id.matches("BV[0-9A-Za-z]{10}")||title.isEmpty()||!seen.add(id))continue;
            String mid=o.optString("mid");if(!mid.isEmpty()&&!owner.equals(mid))continue;
            String duration=o.optString("length");if(!duration.matches("[0-9]{1,4}:[0-9]{2}(:[0-9]{2})?"))duration="";
            long published=BiliFeed.publication(o);if(published<=0)published=Math.max(0,o.optLong("created",0));
            result.add(new BiliFeed.Item(id,title,BiliFeed.clean(o.optString("author")),BiliFeed.cover(o.optString("pic")),duration,o.optString("aid"),o.optString("cid"),BiliFeed.views(o),mid.isEmpty()?owner:mid,"",published));
        }
        JSONObject p=d.optJSONObject("page");long count=p==null?-1:p.optLong("count",-1);
        return new BiliFeed.Page(Collections.unmodifiableList(result),page<100&&a.length()>0&&(count<0?a.length()>=20:page*20L<count));
    }
    static final class Comment {
        final String id,user,message;final long time,likes,replies;
        Comment(String id,String user,String message,long time,long likes,long replies){this.id=id;this.user=user;this.message=message;this.time=time;this.likes=likes;this.replies=replies;}
    }
    static final class Comments {
        final List<Comment> rows;final boolean more;final String cursor;
        Comments(List<Comment> rows,boolean more,String cursor){this.rows=rows;this.more=more;this.cursor=cursor;}
    }
    private static void append(ArrayList<Comment> result,Set<String> seen,JSONArray a,String aid){
        if(a==null)return;
        for(int i=0;i<a.length()&&result.size()<100;i++){
            JSONObject o=a.optJSONObject(i);if(o==null)continue;
            String oid=o.optString("oid",aid),id=o.optString("rpid");
            JSONObject member=o.optJSONObject("member"),content=o.optJSONObject("content");
            if(!aid.equals(oid)||!id.matches("[1-9][0-9]{0,19}")||member==null||content==null||!seen.add(id))continue;
            String message=content.optString("message").trim();if(message.isEmpty())continue;
            result.add(new Comment(id,BiliFeed.clean(member.optString("uname")),message.substring(0,Math.min(8000,message.length())),
                o.optLong("ctime"),Math.max(0,o.optLong("like")),Math.max(0,o.optLong("rcount"))));
        }
    }
    static Comments commentPage(JSONObject root,String aid,int page,String previous,boolean loggedIn)throws Exception{
        JSONObject d=data(root,"Bình luận");JSONArray a=d.optJSONArray("replies");
        ArrayList<Comment> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        if(page==1)append(result,seen,d.optJSONArray("top_replies"),aid);
        append(result,seen,a,aid);
        if(loggedIn){JSONObject p=d.optJSONObject("page");long count=p==null?-1:p.optLong("count",-1);
            return new Comments(result,page<100&&a!=null&&a.length()>0&&(count<0?a.length()>=20:page*20L<count),"");}
        JSONObject c=d.optJSONObject("cursor"),pagination=c==null?null:c.optJSONObject("pagination_reply");
        String next=pagination==null?"":pagination.optString("next_offset");
        boolean more=page<100&&c!=null&&!c.optBoolean("is_end",true)&&!next.isEmpty()&&next.length()<=4096&&!next.equals(previous);
        return new Comments(result,more,more?next:"");
    }
}
