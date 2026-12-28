package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.infrastructure.CrashLog;
import okhttp3.HttpUrl;
import org.json.*;
class BiliFeedTest {
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        String valid="BV1hLUhzVEgE";
        HttpUrl recommendation=BiliFeed.endpoint(BiliFeed.Mode.RECOMMEND,"",2);
        check(BiliCookie.api(recommendation)&&"2".equals(recommendation.queryParameter("fresh_idx")),"page");
        HttpUrl sign=BiliWbi.sign(recommendation,"ea1db124af3c7062474693fa704f4ff8",1700000000);
        check(sign.encodedPath().equals(BiliFeed.RECOMMEND)&&sign.queryParameter("w_rid").length()==32,"recommend WBI");
        HttpUrl search=BiliFeed.endpoint(BiliFeed.Mode.SEARCH,"中文 & test",1);
        check("中文 & test".equals(search.queryParameter("keyword"))&&BiliWbi.sign(search,"ea1db124af3c7062474693fa704f4ff8",1700000000).encodedPath().equals(BiliFeed.SEARCH),"search");
        try{BiliWbi.sign(HttpUrl.parse("https://api.bilibili.com/unapproved"),"ea1db124af3c7062474693fa704f4ff8",1);throw new AssertionError("unapproved sign");}catch(IllegalArgumentException expected){}
        JSONObject card=new JSONObject().put("goto","av").put("bvid",valid).put("id",123L).put("cid",456L).put("title","<em>测试</em> &amp; title").put("pic","//i0.hdslb.com/bfs/a.jpg").put("duration",68).put("owner",new JSONObject().put("name","author"));
        JSONObject live=new JSONObject(card.toString()).put("goto","live");
        JSONArray items=new JSONArray().put(card).put(card).put(live).put(new JSONObject().put("goto","av").put("bvid","https://evil.test"));
        BiliFeed.Page p=BiliFeed.parse(BiliFeed.Mode.RECOMMEND,new JSONObject().put("code",0).put("data",new JSONObject().put("item",items)),1);
        check(p.items.size()==1&&p.more,"duplicate and nonvideo filter");
        BiliFeed.Item item=p.items.get(0);
        check(item.title.equals("测试 & title")&&item.duration.equals("1:08")&&item.author.equals("author")&&item.url().equals("https://www.bilibili.com/video/"+valid+"/"),"metadata");
        check(item.aid.equals("123")&&item.cid.equals("456"),"feed identity retained");
        check(BiliFeed.cover("http://evil.test/a.jpg").isEmpty()&&BiliFeed.cover("https://hdslb.com.evil.test/a.jpg").isEmpty()&&BiliFeed.cover("https://user@i0.hdslb.com/a.jpg").isEmpty(),"image scope");
        check(!BiliFeed.parse(BiliFeed.Mode.RELATED,new JSONObject().put("code",0).put("data",new JSONArray().put(card)),1).more,"related one page");
        check(!BiliFeed.parse(BiliFeed.Mode.POPULAR,new JSONObject().put("code",0).put("data",new JSONObject().put("list",new JSONArray().put(card)).put("no_more",true)),1).more,"popular last page");
        check(!BiliFeed.parse(BiliFeed.Mode.SEARCH,new JSONObject().put("code",0).put("data",new JSONObject().put("result",new JSONArray()).put("numPages",1)),1).more,"empty search");
        try{BiliFeed.parse(BiliFeed.Mode.RECOMMEND,new JSONObject().put("code",-412),1);throw new AssertionError("API error");}catch(java.io.IOException expected){}
        // Dynamic feed is a nested archive rather than a homepage video item.
        JSONObject archive=new JSONObject().put("bvid",valid).put("title","Following video").put("cover","//i0.hdslb.com/bfs/a.jpg").put("duration_text","1:08");
        JSONObject modules=new JSONObject().put("module_author",new JSONObject().put("name","Followed creator")).put("module_dynamic",new JSONObject().put("major",new JSONObject().put("archive",archive)));
        JSONObject dynamic=new JSONObject().put("type","DYNAMIC_TYPE_AV").put("modules",modules);
        JSONObject other=new JSONObject().put("type","DYNAMIC_TYPE_WORD").put("modules",modules);
        JSONObject feed=new JSONObject().put("code",0).put("data",new JSONObject().put("items",new JSONArray().put(dynamic).put(dynamic).put(other)).put("has_more",true).put("offset","123456"));
        BiliFeed.Page following=BiliFeed.parse(BiliFeed.Mode.FOLLOWING,feed,1);
        check(following.items.size()==1&&following.more&&following.cursor.equals("123456")&&following.items.get(0).author.equals("Followed creator"),"following nested archive and cursor");
        HttpUrl first=BiliFeed.endpoint(BiliFeed.Mode.FOLLOWING,"",1);
        check(BiliFeed.isEndpoint(first)&&first.queryParameter("offset")==null&&"video".equals(first.queryParameter("type")),"following request");
        check("123456".equals(BiliFeed.endpoint(BiliFeed.Mode.FOLLOWING,following.cursor,2).queryParameter("offset")),"following page 2");
        feed.getJSONObject("data").put("offset","");
        check(!BiliFeed.parse(BiliFeed.Mode.FOLLOWING,feed,1).more,"missing cursor stops");
        check(!CrashLog.describe(new IllegalStateException("SECRET-cookie-url")).contains("SECRET"),"private crash message excluded");
        check(BiliFeed.relativeDate(1000,1000+7200).equals("2 giờ trước"),"relative hours");
        check(BiliFeed.relativeDate(1000,1000+86400*3).equals("3 ngày trước"),"relative days");
        check(BiliFeed.relativeDate(0,1000).isEmpty()&&BiliFeed.relativeDate(2000,1000).isEmpty(),"unknown/future publication omitted");
        check(BiliFeed.metadata("",-1,0,"").isEmpty(),"unknown metadata omitted");
        System.out.println("PASS native feed endpoints, WBI scope, safe video parsing/thumbnail hosts, pagination and errors");
    }
}
