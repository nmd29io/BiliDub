package io.nmd29.wvttsbridge.catalog;
import org.json.*;
import java.io.IOException;
final class BiliLibraryTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    public static void main(String[] args)throws Exception{
        check(BiliLibrary.folders("123").encodedPath().equals("/x/v3/fav/folder/created/list-all"),"folder operation");
        check(BiliLibrary.videos(BiliLibrary.Mode.LIKES,"123","",1).queryParameter("vmid").equals("123"),"own recent likes");
        check(BiliLibrary.videos(BiliLibrary.Mode.SAVED,"123","456",2).queryParameter("pn").equals("2"),"paged favorites");
        check(BiliLibrary.videos(BiliLibrary.Mode.SAVED,"123",BiliLibrary.LATER,1).encodedPath().equals("/x/v2/history/toview/web"),"watch later");
        try{BiliLibrary.videos(BiliLibrary.Mode.SAVED,"123","evil",1);throw new AssertionError("invalid folder");}catch(IOException expected){}
        JSONObject valid=new JSONObject().put("bvid","BV1AbCdEfGhJ").put("type",2).put("title","Example").put("duration",65).put("cover","https://i0.hdslb.com/bfs/archive/a.jpg").put("upper",new JSONObject().put("name","Author")).put("cnt_info",new JSONObject().put("play",1200000));
        JSONArray items=new JSONArray().put(valid).put(valid).put(new JSONObject(valid.toString()).put("type",12).put("bvid","BV1AbCdEfGhK")).put(new JSONObject().put("title","deleted"));
        JSONObject root=new JSONObject().put("code",0).put("data",new JSONObject().put("medias",items).put("has_more",true));
        BiliFeed.Page page=BiliLibrary.parse(BiliLibrary.Mode.SAVED,"456",root,1);
        check(page.items.size()==1&&page.more&&page.items.get(0).detail().contains("1:05")&&page.items.get(0).cover().startsWith("https://"),"video-only dedup, paging and metadata");
        check(page.items.get(0).views==1200000&&page.items.get(0).detail().startsWith("1,2M lượt xem"),"saved count from cnt_info");
        JSONObject folders=new JSONObject().put("code",0).put("data",new JSONObject().put("list",new JSONArray().put(new JSONObject().put("id",456).put("title","My folder"))));
        check(BiliLibrary.parseFolders(folders).size()==2&&BiliLibrary.parseFolders(folders).get(1).id.equals(BiliLibrary.LATER),"folder and watch later");
        check(!BiliLibrary.parse(BiliLibrary.Mode.LIKES,"",new JSONObject().put("code",0).put("data",new JSONArray().put(valid)),1).more,"likes page is recent only");
        try{BiliLibrary.parse(BiliLibrary.Mode.LIKES,"",new JSONObject().put("code",-101),1);throw new AssertionError("auth failure accepted");}catch(IOException expected){}
        System.out.println("PASS account-only Bilibili recent likes, favorite folders/media, watch later, invalid input and paging");
    }
}
