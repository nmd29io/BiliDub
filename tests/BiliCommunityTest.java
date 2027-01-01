package io.nmd29.wvttsbridge.catalog;

import org.json.*;
import okhttp3.HttpUrl;

final class BiliCommunityTest {
    static void ok(boolean value,String label){if(!value)throw new AssertionError(label);}
    static JSONObject body(JSONObject d)throws Exception{return new JSONObject().put("code",0).put("data",d);}
    static JSONObject reply(String id,String aid,String text)throws Exception{
        return new JSONObject().put("rpid",id).put("oid",aid).put("member",new JSONObject().put("uname","UP"))
            .put("content",new JSONObject().put("message",text)).put("like",3).put("rcount",2);
    }
    public static void main(String[] args)throws Exception{
        ok(BiliCommunity.replies("123","456",2).queryParameter("root").equals("456"),"reply endpoint root");
        JSONObject payload=body(new JSONObject().put("root",reply("456","123","root")).put("replies",new JSONArray().put(reply("789","123","child").put("root","456")).put(reply("790","999","wrong").put("root","456"))).put("page",new JSONObject().put("count",2)));
        ok(BiliCommunity.replyPage(payload,"123","456",1).rows.size()==1,"scope checked replies");

        ok("59:59".equals(BiliFeed.clock(3599))&&"1:00:00".equals(BiliFeed.clock(3600)),"hour boundary");
        ok("5:58:15".equals(BiliFeed.normalizeDuration("358:15")),"cached minutes");
        HttpUrl ch=BiliCommunity.channel("123",2);
        ok(BiliCookie.api(ch)&&"123".equals(ch.queryParameter("mid"))&&"2".equals(ch.queryParameter("pn")),"channel url");
        ok(BiliWbi.sign(ch,"ea1db124af3c7062474693fa704f4ff8",1700000000).queryParameter("w_rid").matches("[a-f0-9]{32}"),"channel WBI");
        try{BiliCommunity.channel("123&mid=9",1);throw new AssertionError("invalid channel");}catch(IllegalArgumentException expected){}
        long published=System.currentTimeMillis()/1000-4*86400L;
        JSONArray vids=new JSONArray().put(new JSONObject().put("created",published).put("author","Creator").put("bvid","BV1hLUhzVEgE").put("title","video").put("mid",123).put("length","1:20").put("play",12345))
            .put(new JSONObject().put("bvid","BV1Qu4m1g7SL").put("title","wrong owner").put("mid",999));
        BiliFeed.Page uploads=BiliCommunity.channelPage(body(new JSONObject().put("list",new JSONObject().put("vlist",vids)).put("page",new JSONObject().put("count",40))),1,"123");
        ok(uploads.items.size()==1&&uploads.more&&uploads.items.get(0).duration.equals("1:20"),"channel identity and pagination");
        ok(uploads.items.get(0).views==12345&&uploads.items.get(0).published==published&&uploads.items.get(0).detail().startsWith("Creator · 12,3K lượt xem · 4 ngày trước"),"channel views and publication");
        JSONObject stats=body(new JSONObject().put("mid",123).put("follower",12000));
        ok(BiliCommunity.followers(stats,"123")==12000&&BiliCommunity.followers(stats,"124")==-1,"scoped followers");
        ok(BiliFeed.views(new JSONObject().put("stat",new JSONObject().put("view",0)))==0,"zero views");
        ok(BiliFeed.views(new JSONObject())==-1,"unknown views");
        String offset="{\"type\":1,\"data\":\"xy&z\"}";
        HttpUrl guest=BiliCommunity.comments("456",2,offset,false,false);
        ok(guest.encodedPath().equals("/x/v2/reply/main")&&new JSONObject(guest.queryParameter("pagination_str")).getString("offset").equals(offset),"opaque offset");
        HttpUrl loggedIn=BiliCommunity.comments("456",3,"",true,true);
        ok(loggedIn.encodedPath().equals("/x/v2/reply")&&"3".equals(loggedIn.queryParameter("pn"))&&"0".equals(loggedIn.queryParameter("sort")),"logged-in page and latest");
        JSONObject good=reply("987","456","你好");
        JSONArray replies=new JSONArray().put(good).put(reply("888","999","wrong aid")).put(reply("986","456","second"));
        JSONObject data=new JSONObject().put("replies",replies).put("top_replies",new JSONArray().put(good))
            .put("cursor",new JSONObject().put("is_end",false).put("pagination_reply",new JSONObject().put("next_offset",offset)));
        BiliCommunity.Comments comments=BiliCommunity.commentPage(body(data),"456",1,"",false);
        ok(comments.rows.size()==2&&comments.more&&offset.equals(comments.cursor)&&comments.rows.get(0).likes==3,"dedupe pinned, aid, cursor");
        ok(!BiliCommunity.commentPage(body(data),"456",2,offset,false).more,"nonadvancing cursor");
        ok(BiliCommunity.commentPage(body(new JSONObject().put("replies",JSONObject.NULL)),"456",1,"",false).rows.isEmpty(),"empty comments");
        ok(BiliCommunity.followed(2)&&BiliCommunity.followed(6)&&!BiliCommunity.canModify(128)&&BiliCommunity.canModify(0),"relation states");
        ok(BiliCommunity.relationState(body(new JSONObject().put("mid",123).put("attribute",2)),"123")==2,"relation identity");
        try{BiliCommunity.relationState(body(new JSONObject().put("mid",999).put("attribute",2)),"123");throw new AssertionError("wrong relation");}catch(java.io.IOException expected){}
        ok(BiliCookie.api(BiliCommunity.modify())&&BiliCommunity.modify().queryParameter("statistics")!=null,"mutation exact HTTPS API and web parameters");
        try{BiliCommunity.relationState(body(new JSONObject().put("mid",123)),"123");throw new AssertionError("missing relation");}catch(java.io.IOException expected){}
        ok(!BiliCommunity.canModify(1)&&!BiliCommunity.canModify(128),"private/blocked relation not guessed");
        ok(BiliCommunity.followError(new java.io.IOException("Theo dõi · API -101")).equals("API -101"),"safe status");
        ok(BiliCommunity.followError(new java.io.IOException("secret cookie")).equals("IOException"),"never leak arbitrary error");
        ok("token".equals(BiliCookie.value("SESSDATA=abc; bili_jct=token","bili_jct")),"CSRF extraction");
        HttpUrl followedUrl=BiliCommunity.following("123",4);
        ok(BiliCookie.api(followedUrl)&&followedUrl.encodedPath().equals("/x/relation/followings")&&"123".equals(followedUrl.queryParameter("vmid"))&&"4".equals(followedUrl.queryParameter("pn"))&&"50".equals(followedUrl.queryParameter("ps")),"own HTTPS roster and page size");
        JSONObject silent=new JSONObject().put("mid","345").put("uname","<b>Kênh ít đăng</b>").put("face","https://i0.hdslb.com/bfs/face/avatar.jpg").put("sign","Bio");
        JSONArray roster=new JSONArray().put(silent).put(silent).put(new JSONObject().put("mid","678").put("uname","Kênh chưa đăng")).put(new JSONObject().put("mid","bad").put("uname","Invalid")).put(new JSONObject().put("mid","123").put("uname","Self"));
        CatalogPort.Page first=BiliCommunity.followingPage(body(new JSONObject().put("list",roster).put("total",70)),"123",1);
        ok(first.rows.size()==2&&"2".equals(first.cursor),"channels with no videos, dedupe and pagination");
        VideoListItem channel=first.rows.get(0);
        ok(channel.authorKey().equals("345")&&channel.authorName().equals("Kênh ít đăng")&&channel.url().isEmpty()&&channel.authorAvatar().startsWith("https://"),"safe metadata without playable ID");
        ok(BiliCommunity.followingPage(body(new JSONObject().put("list",roster).put("total",70)),"123",2).cursor.isEmpty(),"final page");
        ok(BiliCommunity.followingPage(body(new JSONObject().put("list",JSONObject.NULL).put("total",0)),"123",1).rows.isEmpty(),"empty follow list");
        try{BiliCommunity.followingPage(body(new JSONObject().put("mid","999").put("list",roster)),"123",1);throw new AssertionError("wrong account roster");}catch(java.io.IOException expected){}
        try{BiliCommunity.followingPage(new JSONObject().put("code",-101),"123",1);throw new AssertionError("unavailable roster not empty");}catch(java.io.IOException expected){}
        System.out.println("PASS community URL, channel identity, signed pagination, comments and relation fixtures");
    }
}
