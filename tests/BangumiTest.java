package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.catalog.BiliSource;
import io.nmd29.wvttsbridge.subtitle_asr.TrackInfo;
import org.json.*;
import okhttp3.HttpUrl;
class BangumiTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 static JSONObject fixture(HttpUrl url,int max)throws Exception{
   String p=url.encodedPath();
   if(p.endsWith("/season"))return new JSONObject("{code:0,result:{season_id:118920,title:'fixture',episodes:[{id:12345,aid:100,cid:200,bvid:'BV1hLUhzVEgE',duration:90000,title:'1'},{id:12346,aid:101,cid:201,bvid:'BV1v3y6zAEnF',duration:90000,title:'2'}]}}");
   if(p.endsWith("/playurl"))return new JSONObject("{code:0,result:{timelength:90000,dash:{video:[{id:64,baseUrl:'https://a.bilivideo.com/v.m4s',height:720,codecs:'avc1'}],audio:[{baseUrl:'https://a.bilivideo.com/a.m4s'}]}}}");
   if(p.endsWith("/nav"))return new JSONObject("{code:-101,data:{wbi_img:{img_url:'https://i0.hdslb.com/bfs/wbi/0123456789abcdef0123456789abcdef.png',sub_url:'https://i0.hdslb.com/bfs/wbi/fedcba9876543210fedcba9876543210.png'}}}");
   if(p.endsWith("/v2")||p.endsWith("/view"))return new JSONObject("{code:0,data:{subtitle:{subtitles:[]}}}");
   throw new AssertionError(url);
 }
 public static void main(String[] args)throws Exception{
   HttpUrl u=BiliSource.shareUrl("https://m.bilibili.com/bangumi/play/ss118920");
   check(u.encodedPath().endsWith("ss118920"));
   check(BiliSource.expand(BiliSource.shareUrl("https://b23.tv/test"),x->"https://m.bilibili.com/bangumi/play/ep12346").encodedPath().endsWith("ep12346"));
   JSONObject a=BiliSource.resolveBangumi("ss","118920",BangumiTest::fixture,x->{});
   check(a.getString("route").equals("/bangumi/play/ep12345"));check(a.getJSONArray("cues").length()==0);
   JSONObject b=BiliSource.resolveBangumi("ep","12346",BangumiTest::fixture,x->{});
   check(b.getJSONObject("metadata").getString("cid").equals("201"));
   check(new NativeMedia("test",b.getString("route"),b.getJSONObject("metadata"),b.getJSONObject("media")).duration==90);
   try{new TrackInfo(b.getJSONObject("metadata"),"/bangumi/play/ep12345");throw new AssertionError();}catch(IllegalArgumentException expected){}
   try{BiliSource.resolveBangumi("ep","999",BangumiTest::fixture,x->{});throw new AssertionError();}catch(java.io.IOException expected){}
   try{BiliSource.resolveBangumi("ss","118920",(url,max)->{
     if(url.encodedPath().endsWith("/playurl"))return new JSONObject("{code:0,result:{is_preview:1}}");
     return fixture(url,max);
   },x->{});throw new AssertionError();}catch(java.io.IOException expected){}
   System.out.println("PASS season URL, exact episode, short redirect, no subtitles, route integrity, preview rejection");
 }
}
