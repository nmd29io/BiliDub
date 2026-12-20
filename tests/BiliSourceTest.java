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
