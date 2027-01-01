package io.nmd29.wvttsbridge.catalog;
import org.json.*;
import java.io.IOException;
final class BiliLibraryTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    public static void main(String[] args)throws Exception{
        check(BiliLibrary.folders("123").encodedPath().equals("/x/v3/fav/folder/created/list-all"),"folder operation");
        okhttp3.Request add=BiliLibrary.watchLaterAdd("BV1AbCdEfGhJ","test-csrf");
        check("POST".equals(add.method())&&BiliCookie.api(add.url())&&add.url().encodedPath().equals("/x/v2/history/toview/add"),"watch later add uses only scoped HTTPS mutation");
        okhttp3.FormBody body=(okhttp3.FormBody)add.body();
        check(body.size()==2&&body.name(0).equals("bvid")&&body.value(0).equals("BV1AbCdEfGhJ")&&body.name(1).equals("csrf")&&body.value(1).equals("test-csrf"),"explicit watch later form");
        check(!BiliLibrary.isEndpoint(add.url()),"mutation stays outside read-only endpoint list");
        for(String bad:new String[]{"","123","BV1AbCdEfGhJ&csrf=bad"})try{BiliLibrary.watchLaterAdd(bad,"secret");throw new AssertionError("invalid video");}catch(IOException expected){}
        try{BiliLibrary.watchLaterAdd("BV1AbCdEfGhJ","");throw new AssertionError("missing CSRF");}catch(IOException expected){}

        check(BiliLibrary.videos(BiliLibrary.Mode.LIKES,"123","",1).queryParameter("vmid").equals("123"),"own recent likes");
        check(BiliLibrary.videos(BiliLibrary.Mode.SAVED,"123","456",2).queryParameter("pn").equals("2"),"paged favorites");
        check(BiliLibrary.videos(BiliLibrary.Mode.SAVED,"123",BiliLibrary.LATER,1).encodedPath().equals("/x/v2/history/toview/web"),"watch later");
        try{BiliLibrary.videos(BiliLibrary.Mode.SAVED,"123","evil",1);throw new AssertionError("invalid folder");}catch(IOException expected){}
        long published=System.currentTimeMillis()/1000-4*86400L;
        JSONObject valid=new JSONObject().put("pubtime",published).put("fav_time",published+3*86400L).put("bvid","BV1AbCdEfGhJ").put("type",2).put("title","Example").put("duration",65).put("cover","https://i0.hdslb.com/bfs/archive/a.jpg").put("upper",new JSONObject().put("name","Author")).put("cnt_info",new JSONObject().put("play",1200000));
        JSONArray items=new JSONArray().put(valid).put(valid).put(new JSONObject(valid.toString()).put("type",12).put("bvid","BV1AbCdEfGhK")).put(new JSONObject().put("title","deleted"));
        JSONObject root=new JSONObject().put("code",0).put("data",new JSONObject().put("medias",items).put("has_more",true));
        BiliFeed.Page page=BiliLibrary.parse(BiliLibrary.Mode.SAVED,"456",root,1);
        check(page.items.size()==1&&page.more&&page.items.get(0).detail().contains("1:05")&&page.items.get(0).cover().startsWith("https://"),"video-only dedup, paging and metadata");
        check(page.items.get(0).views==1200000&&page.items.get(0).detail().startsWith("Author · 1,2M lượt xem"),"saved count from cnt_info");
        check(page.items.get(0).published==published&&page.items.get(0).detail().contains("Author · 1,2M lượt xem · 4 ngày trước"),"favorite publication rather than save time");
        check(BiliFeed.publication(new JSONObject().put("fav_time",published))==0,"save time is not publication");
        JSONObject folders=new JSONObject().put("code",0).put("data",new JSONObject().put("list",new JSONArray().put(new JSONObject().put("id",456).put("title","My folder"))));
        check(BiliLibrary.parseFolders(folders).size()==2&&BiliLibrary.parseFolders(folders).get(1).id.equals(BiliLibrary.LATER),"folder and watch later");
        check(!BiliLibrary.parse(BiliLibrary.Mode.LIKES,"",new JSONObject().put("code",0).put("data",new JSONArray().put(valid)),1).more,"likes page is recent only");
        try{BiliLibrary.parse(BiliLibrary.Mode.LIKES,"",new JSONObject().put("code",-101),1);throw new AssertionError("auth failure accepted");}catch(IOException expected){}
        System.out.println("PASS account-only Bilibili recent likes, favorite folders/media, watch later, invalid input and paging");
    }
}
