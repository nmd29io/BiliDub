package io.nmd29.wvttsbridge;
import org.json.*;
import java.nio.file.*;
class BiliSourceTest {
 static void ok(boolean value,String name){if(!value)throw new AssertionError(name);}
 static void rejected(String raw)throws Exception{try{BiliSource.shareUrl(raw);throw new AssertionError(raw);}catch(java.io.IOException expected){}}
 public static void main(String[] args)throws Exception{
   BiliSource.Video v=BiliSource.video(BiliSource.shareUrl("【示例】 https://www.bilibili.com/video/BV1hLUhzVEgE/?p=2&share_source=copy_web"));
   ok(v.id.equals("BV1hLUhzVEgE")&&v.part==2,"share BV/P2");
   ok(BiliSource.video(BiliSource.shareUrl("http://m.bilibili.com/video/av1234/")).id.equals("av1234"),"av");
   ok(BiliSource.shareUrl("标题 https://b23.tv/Abc123 中文").host().equals("b23.tv"),"short share");
   String shared="[[Xiaochaomeng Darius] Aatrox vs Darius matchup guide in both directions! Even after a brain-fart Flash into tower for a free kill, still stomps the lane — the streamer is just showing off the margin for error!-bilibili] https://b23.tv/C689gYs";
   okhttp3.HttpUrl shortUrl=BiliSource.shareUrl(shared);
   ok(shortUrl.toString().equals("https://b23.tv/C689gYs"),"exact shared text");
   BiliSource.Video actual = BiliSource.video(BiliSource.expand(shortUrl,u->"https://www.bilibili.com/en/video/BV1v3y6zAEnF?p=1"));
   ok(actual.id.equals("BV1v3y6zAEnF")&&actual.part==1,"observed localized redirect");
   ok(BiliSource.video(BiliSource.shareUrl("https://www.bilibili.com/en/video/BV1v3y6zAEnF?p=2")).part==2,"localized pasted URL");
   // Additional mocked destination.
   BiliSource.Video redirected=BiliSource.video(BiliSource.expand(shortUrl,u->"https://m.bilibili.com/video/BV1Qu4m1g7SL/?p=2"));
   ok(redirected.id.equals("BV1Qu4m1g7SL")&&redirected.part==2,"redirect fixture");
   for(String dest:new String[]{"https://evil.test/video/BV1Qu4m1g7SL/","https://b23.tv/C689gYs"}){
     try{BiliSource.expand(shortUrl,u->dest);throw new AssertionError(dest);}catch(java.io.IOException expected){}
   }
   for(String bad:new String[]{"https://b23.tv.evil.test/a","https://www.bilibili.com.evil.test/video/BV1hLUhzVEgE","https://evil@b23.tv/Abc123","https://127.0.0.1/video/BV1hLUhzVEgE","https://b23.tv:444/a"})rejected(bad);
   try{BiliSource.video(BiliSource.shareUrl("https://www.bilibili.com/video/BV1hLUhzVEgE/?p=0"));throw new AssertionError();}catch(java.io.IOException expected){}
   String signed="https://test.bilivideo.com/v.m4s?e=a%2Bb%3D&upsig=abc&n=2,3";
   JSONObject urls=new JSONObject().put("baseUrl",signed).put("backupUrl",new JSONArray().put("https://backup.bilivideo.com/v.m4s"));
   ok(BiliSource.stream(urls).equals(signed),"preserve primary signature and ignore backup");
   urls.put("baseUrl","http://test.bilivideo.com/v.m4s?upsig=abc");
   ok(BiliSource.stream(urls).equals("https://test.bilivideo.com/v.m4s?upsig=abc"),"0.8.1 HTTPS upgrade");
   urls.put("baseUrl","https://evil.example/v.m4s");try{BiliSource.stream(urls);throw new AssertionError("invalid primary must not use backup");}catch(IllegalArgumentException expected){}
   // Signed player info, using the selected video's own CID and no legacy call on a hit.
   JSONObject metaWbi=new JSONObject().put("aid","123").put("bvid","BV1hLUhzVEgE").put("cid","456").put("part",1)
     .put("duration",106).put("expected",106).put("title","Test").put("track","").put("method","none").put("verification","none").put("objectPath","");
   JSONObject payload=new JSONObject().put("route","/video/BV1hLUhzVEgE/?p=1").put("metadata",metaWbi);
   JSONObject nav=new JSONObject().put("data",new JSONObject().put("wbi_img",new JSONObject()
     .put("img_url","https://i0.hdslb.com/bfs/wbi/0123456789abcdef0123456789abcdef.png")
     .put("sub_url","https://i0.hdslb.com/bfs/wbi/fedcba9876543210fedcba9876543210.png")));
   JSONObject track=new JSONObject().put("lan","ai-zh").put("type",1).put("subtitle_url","//aisubtitle.hdslb.com/test.json");
   JSONObject catalog=new JSONObject().put("code",0).put("data",new JSONObject().put("subtitle",new JSONObject().put("subtitles",new JSONArray().put(track))));
   JSONObject subtitle=new JSONObject().put("body",new JSONArray().put(new JSONObject().put("from",1).put("to",2).put("content","测试")));
   JSONObject result=BiliSource.resolveSubtitles(payload,(u,max)->{
      if(u.equals(BiliLogin.NAV))return nav;
      if(u.encodedPath().equals("/x/player/wbi/v2")){
         ok(u.queryParameter("bvid").equals("BV1hLUhzVEgE")&&u.queryParameter("cid").equals("456"),"correct WBI video/part");
         ok(u.queryParameter("wts")!=null&&u.queryParameter("w_rid").matches("[0-9a-f]{32}"),"WBI signed");
         return catalog;
      }
      ok(u.host().equals("aisubtitle.hdslb.com"),"no legacy API on successful WBI track");
      return subtitle;
   },x->{});
   ok(result.getString("source").equals("zh")&&result.getJSONArray("cues").length()==1,"AI Chinese cue");
   ok(result.getJSONObject("metadata").getString("method").equals("wbi"),"WBI provenance");
   JSONObject legacy=BiliSource.resolveSubtitles(payload,(u,max)->{
      if(u.equals(BiliLogin.NAV))return nav;
      if(u.encodedPath().equals("/x/player/wbi/v2"))return new JSONObject().put("code",-400);
      if(u.encodedPath().equals("/x/v2/dm/view")){
         ok("123".equals(u.queryParameter("aid"))&&"456".equals(u.queryParameter("oid")),"legacy ids");return catalog;
      }
      return subtitle;
   },x->{});
   ok(legacy.getJSONObject("metadata").getString("method").equals("dm"),"legacy compatibility");
   if(args.length>0){
     Path dir=Paths.get(args[0]);String id="BV1hLUhzVEgE";
     BiliSource.Fetcher fetch=(u,max)->{
       String f=u.encodedPath().endsWith("/view")?(u.encodedPath().contains("/dm/")?"-dm.body":".json"):
         u.encodedPath().endsWith("/playurl")?"-play.body":"-subtitle.body";
       return new JSONObject(Files.readString(dir.resolve(id+f)));
     };
     JSONObject body=BiliSource.resolveVideo(new BiliSource.Video(id,1),fetch,x->{});
     JSONObject meta=body.getJSONObject("metadata");
     ok(meta.getString("cid").equals("44544886743"),"CID");
     ok(body.getJSONArray("cues").length()==19,"cue count");
     NativeMedia media=new NativeMedia("test",body.getString("route"),meta,body.getJSONObject("media"));
     ok(media.duration==106&&!media.audio.isEmpty(),"media");
     try{BiliSource.resolveVideo(new BiliSource.Video(id,2),fetch,x->{});throw new AssertionError("bad P");}catch(java.io.IOException expected){}
   }
   System.out.println("PASS share parser, host restrictions, part selection, real response fixtures, native payload");
 }
}
