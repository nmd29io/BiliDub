package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.playback.VideoId;
import io.nmd29.wvttsbridge.history_storage.StreamCache;
import org.json.*;
import java.nio.file.*;
class BiliSourceTest {
 static void ok(boolean value,String name){if(!value)throw new AssertionError(name);}
 static void rejected(String raw)throws Exception{try{BiliSource.shareUrl(raw);throw new AssertionError(raw);}catch(java.io.IOException expected){}}
 static JSONObject part(int page,long cid,double duration)throws Exception{
   return new JSONObject().put("page",page).put("cid",cid).put("duration",duration);
 }
 static JSONObject view(JSONArray pages)throws Exception{
   return new JSONObject().put("code",0).put("data",new JSONObject().put("bvid","BV1hLUhzVEgE")
     .put("aid",123).put("duration",21675).put("title","Multipart fixture").put("pages",pages));
 }
 static JSONObject play(double seconds,long cid)throws Exception{
   return new JSONObject().put("code",0).put("data",new JSONObject().put("cid",cid).put("timelength",Math.round(seconds*1000))
     .put("quality",32).put("durl",new JSONArray().put(new JSONObject().put("length",Math.round(seconds*1000))
     .put("url","https://test.bilivideo.com/video.mp4"))));
 }
 static void singleDurlMetadataMismatch()throws Exception{
   long cid=44328619463L;
   BiliSource.Video video=new BiliSource.Video("BV1gUCjzoErc",1);
   int[] plays={0},views={0};
   JSONObject result=BiliSource.resolveVideoMedia(video,(u,max)->{
     if(u.encodedPath().endsWith("/view")){
       views[0]++;
       return new JSONObject().put("code",0).put("data",new JSONObject().put("bvid","BV1gUCjzoErc").put("aid",123)
         .put("duration",35056).put("title","Reported DURL case").put("pages",new JSONArray().put(part(1,cid,35056))));
     }
     ok(u.encodedPath().endsWith("/playurl"),"no identity refresh for matching CID/playurl");
     ok(++plays[0]==1&&Long.toString(cid).equals(u.queryParameter("cid")),"one playurl for exact CID");
     JSONObject response=play(35055.33,cid);
     response.getJSONObject("data").put("quality",80).getJSONArray("durl").getJSONObject(0).put("length",939990);
     return response;
   },x->{},80);
   JSONObject stream=result.getJSONObject("media");
   NativeMedia media=new NativeMedia("test",result.getString("route"),result.getJSONObject("metadata"),stream);
   ok(views[0]==1&&plays[0]==1&&media.duration==35056&&media.segments.isEmpty(),"keep full CID and hand single URL to MPV");
   ok(media.video.equals("https://test.bilivideo.com/video.mp4"),"single progressive URL, not synthetic EDL");
   ok(media.matches(35055.33)&&!media.matches(939.99),"MPV still rejects a genuinely incomplete container");
 }
 static void segmentedTimeline()throws Exception{
   BiliSource.Video selected=new BiliSource.Video("BV1hLUhzVEgE",2);
   JSONArray pages=new JSONArray().put(part(1,456,200)).put(part(2,789,21675));
   for(int mode=0;mode<5;mode++){
     final int scenario=mode;int[] plays={0},views={0};
     JSONArray pieces=new JSONArray();
     // 13 full pieces plus a short tail: 6h01m15s in total, not 1664.99s.
     for(int n=14;n>=1;n--){
       long ms=n==14?30130:1664990;
       if(scenario==1&&n==14)ms=100;
       JSONObject item=new JSONObject().put("order",scenario==2&&n==14?13:n).put("length",ms)
         .put("url","https://test.bilivideo.com/s"+n+".mp4?sig=a,b;c");
       if(scenario==3&&n==14)item.remove("length");
       pieces.put(item);
     }
     JSONObject body;
     try{
       body=BiliSource.resolveVideoMedia(selected,(u,max)->{
         if(u.encodedPath().endsWith("/view")){views[0]++;return view(pages);}
         ok(u.encodedPath().endsWith("/playurl"),"segmented response must not fetch pagelist");
         plays[0]++;ok(plays[0]==1,"segmented response must never request again");
         JSONObject result=new JSONObject().put("cid",scenario==4?999:789).put("quality",32)
           .put("timelength",1664990).put("dash",new JSONObject().put("duration",1665)).put("durl",pieces);
         return new JSONObject().put("code",0).put("data",result);
       },x->{},32);
     }catch(java.io.IOException expected){ok(scenario!=0,"valid full segmented timeline: "+expected);ok(plays[0]==1&&views[0]==1,"invalid segments rejected without recovery");continue;}
     ok(scenario==0,"invalid segments/identity must be rejected");
     JSONObject stream=body.getJSONObject("media");
     NativeMedia media=new NativeMedia("test",body.getString("route"),body.getJSONObject("metadata"),stream);
     ok(media.duration==21675&&media.segments.size()==14,"retain verified full CID and segments");
     double total=0;StringBuilder edl=new StringBuilder("edl://");
     for(int i=0;i<media.segments.size();i++){
       NativeMedia.Segment segment=media.segments.get(i);String url="https://test.bilivideo.com/s"+(i+1)+".mp4?sig=a,b;c";
       ok(url.equals(segment.url),"explicit segment order and signed URL");
       total+=segment.duration;if(i>0)edl.append(';');
       edl.append('%').append(url.getBytes(java.nio.charset.StandardCharsets.UTF_8).length).append('%').append(url).append(",0,").append(i==13?"30.13":"1664.99");
     }
     ok(Math.abs(total-21675)<.001&&media.video.equals(edl.toString()),"MPV EDL explicit duration and global timeline");
     io.nmd29.wvttsbridge.playback.StreamQuality quality=new io.nmd29.wvttsbridge.playback.StreamQuality(stream);
     ok(quality.video.equals(media.video)&&quality.segments.size()==14,"quality switch preserves EDL");
     try{BiliSource.playRecovery((u,max)->{throw new AssertionError("segmented MPV mismatch must not request");},"BV1hLUhzVEgE","123","789",32,21675,x->{},quality,false);throw new AssertionError("must refuse retry");}catch(java.io.IOException expected){}
     ok(views[0]==1&&plays[0]==1,"one initial request");
   }
 }
 static void timelineRecovery()throws Exception{
   BiliSource.Video selected=new BiliSource.Video("BV1hLUhzVEgE",2);
   JSONArray initial=new JSONArray().put(part(1,456,200)).put(part(2,789,21675));
   // The exact reported mismatch: alternate request must recover the same full CID,
   // not accept the short 1664.99s response against 21675s.
   for(int mode=0;mode<6;mode++){
     final int scenario=mode;int[] views={0},lists={0},plays={0};
     java.util.List<JSONObject> identities=new java.util.ArrayList<>();
     try{
       JSONObject body=BiliSource.resolveVideoMedia(selected,(u,max)->{
         String path=u.encodedPath();
         if(path.endsWith("/view")){views[0]++;return view(initial);}
         if(path.endsWith("/pagelist")){
           lists[0]++;ok("BV1hLUhzVEgE".equals(u.queryParameter("bvid")),"pagelist canonical BV");
           // Independently reported exact page duration, reordered compared with view.
           return new JSONObject().put("code",0).put("data",new JSONArray()
             .put(part(2,scenario==3?999:789,scenario==1?1665:21675)).put(part(1,456,200)));
         }
         ok(path.endsWith("/wbi/playurl")&&"789".equals(u.queryParameter("cid")),"never switch requested CID");
         ok("32".equals(u.queryParameter("qn")),"do not change quality");
         if(++plays[0]==1){ok(u.queryParameter("avid")==null,"normal first request");return play(1664.99,789);}
         ok("123".equals(u.queryParameter("avid"))&&"BV1hLUhzVEgE".equals(u.queryParameter("bvid")),"explicit dual identity retry");
         if(scenario==4)return play(21675,999);
         if(scenario==5){JSONObject r=play(21675,789);r.getJSONObject("data").remove("timelength");r.getJSONObject("data").getJSONArray("durl").getJSONObject(0).remove("length");return r;}
         return play(scenario==0?21675:1664.99,789);
       },x->{},32,identities::add);
       ok(scenario<2,"only independently validated full or corrected page timeline may pass");
       JSONObject m=body.getJSONObject("metadata");
       ok(m.getInt("part")==2&&"789".equals(m.getString("cid")),"final handoff exact CID");
       ok(m.getDouble("duration")== (scenario==0?21675:1665)&&m.getDouble("expected")==m.getDouble("duration"),"final expected duration");
       ok(identities.size()==2&&identities.get(1).getJSONObject("metadata").getDouble("duration")==m.getDouble("duration"),"subtitle identity updated");
       ok(plays[0]==2,"one alternate request");
       long now=System.currentTimeMillis();
       String raw="https://www.bilibili.com/video/BV1hLUhzVEgE/?p=2";
       StreamCache.clear();
       long epoch=StreamCache.epoch();
       StreamCache.put("account:qn=32",raw,body,now,epoch);
       StreamCache.put("account:qn=80",raw,body,now,epoch);
       StreamCache.put("other:qn=32",raw,body,now,epoch);
       ok(StreamCache.get("account:qn=32",raw,now)!=null,"confirmed stream cached");
       StreamCache.invalidate("account",VideoId.parse(raw));
       ok(StreamCache.get("account:qn=32",raw,now)==null&&StreamCache.get("account:qn=80",raw,now)==null,"invalidate every quality for this account");
       ok(StreamCache.get("other:qn=32",raw,now)!=null,"preserve other account");
       StreamCache.put("account:qn=32",raw.replace("p=2","p=1"),body,now,StreamCache.epoch());
       ok(StreamCache.get("account:qn=32",raw,now)==null,"wrong request part never cached");
       StreamCache.clear();
     }catch(java.io.IOException e){ok(scenario>=2,"unexpected failure: "+e.getMessage());ok(identities.size()==1,"no invalid subtitle handoff");}
     ok(views[0]==2&&lists[0]==1&&plays[0]==(scenario==3?1:2),"bounded metadata and playback retry");
   }
   int[] freshViews={0},freshPlays={0};
   java.util.List<JSONObject> rebound=new java.util.ArrayList<>();
   JSONArray updated=new JSONArray().put(part(1,456,200)).put(part(2,888,1665));
   JSONObject changed=BiliSource.resolveVideoMedia(selected,(u,max)->{
     if(u.encodedPath().endsWith("/view"))return view(++freshViews[0]==1?initial:updated);
     if(u.encodedPath().endsWith("/pagelist"))return new JSONObject().put("code",0).put("data",updated);
     if(++freshPlays[0]==1){
       ok("789".equals(u.queryParameter("cid")),"initial stale CID");return play(1664.99,789);
     }
     ok("888".equals(u.queryParameter("cid")),"fresh view and pagelist agree on updated CID");
     return play(1664.99,888);
   },x->{},32,rebound::add);
   ok("888".equals(changed.getJSONObject("metadata").getString("cid"))&&rebound.size()==2
      &&"888".equals(rebound.get(1).getJSONObject("metadata").getString("cid")),"updated CID reaches subtitle handoff");
   // Preview is an access restriction, not a reason to search for another stream.
   int[] previewCalls={0};
   try{
     BiliSource.resolveVideoMedia(selected,(u,max)->{
       if(u.encodedPath().endsWith("/view"))return view(initial);
       ok(++previewCalls[0]==1&&u.encodedPath().endsWith("/playurl"),"preview never retried");
       JSONObject response=play(1664.99,789);response.getJSONObject("data").put("is_preview",1);return response;
     },x->{},32);
     throw new AssertionError("preview rejected");
   }catch(java.io.IOException expected){ok(previewCalls[0]==1,"no access bypass");}
   // Explicit part numbers, not array order or archive duration.
   JSONObject opened=BiliSource.resolveVideoMedia(selected,(u,max)->{
     if(u.encodedPath().endsWith("/view"))return view(new JSONArray().put(part(2,789,1665)).put(part(1,456,200)));
     ok("789".equals(u.queryParameter("cid")),"explicit page number selects P2");
     return play(1664.99,789);
   },x->{},32);
   ok(opened.getJSONObject("metadata").getDouble("duration")==1665,"ignore aggregate duration");
 }
 static void exclusivePreview()throws Exception{
   BiliSource.Video v=new BiliSource.Video("BV1hLUhzVEgE",1);
   for(int scenario=0;scenario<9;scenario++){
     final int mode=scenario;int[] plays={0};java.util.List<JSONObject> early=new java.util.ArrayList<>();
     try{
       JSONObject opened=BiliSource.resolveVideoMedia(v,(u,max)->{
         if(u.encodedPath().endsWith("/view")){
           JSONObject root=view(new JSONArray().put(part(1,456,600)));
           root.getJSONObject("data").put("is_upower_exclusive",true).put("is_upower_play",mode==0)
               .put("is_upower_preview",mode!=2);return root;
         }
         ok(++plays[0]==1&&u.encodedPath().endsWith("/playurl")&&"456".equals(u.queryParameter("cid"))&&"123".equals(u.queryParameter("avid")),"one exact authorized playurl");
         JSONObject response=play(mode==0||mode==3?600:30,mode==5?999:456);
         JSONObject data=response.getJSONObject("data");
         if(mode==1||mode==3||mode==4||mode==5||mode==6||mode==7)data.put("is_preview",1);
         if(mode==4)data.put("is_drm",true);
         if(mode==6)data.getJSONArray("durl").getJSONObject(0).put("length",20000);
         if(mode==7){data.remove("timelength");data.getJSONArray("durl").getJSONObject(0).remove("length");}
         return response;
       },x->{},32,early::add);
       ok(mode==0||mode==1||mode==8,"restricted or contradictory preview must fail: "+mode);
       NativeMedia media=new NativeMedia("fixture",opened.getString("route"),opened.getJSONObject("metadata"),opened.getJSONObject("media"));
       ok(media.exclusive()&&media.preview()==(mode!=0)&&media.fullDuration()==600,"exclusive access and distinct timelines");
       ok(media.duration()==(mode==0?600:30)&&media.matches(mode==0?600:30)&&!media.matches(mode==0?30:600),"MPV validates only playable timeline");
       ok(early.size()==1&&early.get(0).getJSONObject("metadata").getDouble("duration")==media.duration(),"subtitle handoff uses final preview/full duration");
     }catch(java.io.IOException expected){ok(mode>=2&&mode<=7,"unexpected exclusive failure: "+mode+" "+expected);ok(early.isEmpty(),"no subtitle request for denied source");}
     ok(plays[0]==(mode==2?0:1),"no access or timeline retry");
   }
   JSONObject dash=new JSONObject().put("timelength",30000).put("dash",new JSONObject().put("duration",30));
   ok(BiliSource.previewLength(dash,600)==30,"consistent DASH preview length");
   System.out.println("PASS exclusive authorization, explicit/metadata preview, denied, DRM, identity and timeline isolation");
 }
 public static void main(String[] args)throws Exception{
   exclusivePreview();
   timelineRecovery();
   segmentedTimeline();
   singleDurlMetadataMismatch();
   String base="https://test.bilivideo.com/";
   io.nmd29.wvttsbridge.playback.StreamQuality failed=new io.nmd29.wvttsbridge.playback.StreamQuality(
       new JSONObject().put("video",base+"v").put("audio",base+"a").put("codec","avc1").put("qn",16));
   for(int mode=0;mode<3;mode++){
     final int scenario=mode;
     try{
       JSONObject recovered=BiliSource.playRecovery((u,max)->{
         ok("789".equals(u.queryParameter("cid")),"same CID for alternate");
         if("1".equals(u.queryParameter("fnval")))return play(scenario==2?35088.28:35948,789);
         JSONArray variants=new JSONArray().put(new JSONObject().put("id",16).put("codecs","avc1").put("baseUrl",base+"v?fresh"));
         if(scenario==0)variants.put(new JSONObject().put("id",16).put("codecs","hev1").put("baseUrl",base+"other"));
         return new JSONObject().put("code",0).put("data",new JSONObject().put("quality",16).put("dash",
             new JSONObject().put("duration",35948).put("video",variants).put("audio",new JSONArray().put(new JSONObject().put("baseUrl",base+"a")))));
       },"BV1hLUhzVEgE","123","789",32,35948,x->{},failed,false);
       ok(scenario!=2&&recovered.getString("video").endsWith(scenario==0?"other":"video.mp4"),"alternate codec or verified MP4");
     }catch(java.io.IOException error){if(scenario!=2||!error.getMessage().contains("35088.28"))throw error;}
   }
   BiliSource.validateTimeline(new JSONObject().put("timelength",21675000).put("dash",new JSONObject().put("duration",21675)),21675,x->{});
   boolean mismatch=false;
   try{BiliSource.validateTimeline(new JSONObject().put("timelength",1665100),21675,x->{});}catch(java.io.IOException expected){mismatch=true;}
   ok(mismatch,"Reject short playurl for long CID");
   mismatch=false;
   try{BiliSource.validateTimeline(new JSONObject().put("dash",new JSONObject().put("duration",1665)),21675,x->{});}catch(java.io.IOException expected){mismatch=true;}
   ok(mismatch,"Reject short DASH for long CID");

   JSONArray multi=new JSONArray().put(new JSONObject().put("url","https://test.bilivideo.com/a.mp4").put("length",40000)).put(new JSONObject().put("url","https://test.bilivideo.com/b.mp4").put("length",60000));
   JSONObject segmented=new JSONObject().put("durl",multi).put("quality",32).put("timelength",100000);
   BiliSource.validateTimeline(segmented,100,x->{});
   JSONObject selection=BiliSource.chooseMedia(segmented,32);
   ok(selection.getJSONArray("segments").length()==2,"DURL segments preserved");
   mismatch=false;try{BiliSource.validateTimeline(segmented,150,x->{});}catch(java.io.IOException expected){mismatch=true;}
   ok(mismatch,"DURL total mismatch");
   mismatch=false;try{BiliSource.validateTimeline(new JSONObject().put("durl",new JSONArray().put(new JSONObject().put("length",12000))),100,x->{});}catch(java.io.IOException expected){mismatch=true;}
   ok(mismatch,"single DURL short despite missing playurl duration");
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
   // Metadata callback runs before playurl and carries the same CID/part, without CDN URLs.
   JSONObject videoInfo=new JSONObject().put("code",0).put("data",new JSONObject()
       .put("aid",123).put("bvid","BV1hLUhzVEgE").put("title","Test")
       .put("pages",new JSONArray().put(new JSONObject().put("cid",456).put("duration",106))
         .put(new JSONObject().put("cid",789).put("duration",106))));
   java.util.concurrent.CountDownLatch subStarted=new java.util.concurrent.CountDownLatch(1),
     releaseSub=new java.util.concurrent.CountDownLatch(1);
   java.util.concurrent.atomic.AtomicReference<JSONObject> early=new java.util.concurrent.atomic.AtomicReference<>();
   java.util.concurrent.FutureTask<JSONObject> job=new java.util.concurrent.FutureTask<>(()->{
       subStarted.countDown();releaseSub.await(5,java.util.concurrent.TimeUnit.SECONDS);
       return early.get();
   });
   JSONObject opened=BiliSource.resolveVideoMedia(v,(u,max)->{
       if(u.encodedPath().endsWith("/view"))return videoInfo;
       ok(u.encodedPath().endsWith("/playurl"),"playurl after metadata");
       ok(subStarted.await(2,java.util.concurrent.TimeUnit.SECONDS),"subtitle worker active before playurl");
       ok(!job.isDone(),"media not waiting for subtitle worker");
       return new JSONObject().put("code",0).put("data",new JSONObject()
           .put("quality",32).put("durl",new JSONArray().put(new JSONObject()
              .put("url","https://test.bilivideo.com/video.mp4"))));
   },x->{},32,identity->{
       early.set(identity);new Thread(job).start();
   });
   releaseSub.countDown();
   JSONObject identity=job.get(2,java.util.concurrent.TimeUnit.SECONDS);
   ok(!identity.has("media")&&identity.getJSONObject("metadata").getString("cid").equals("789"),"early identity selected part");
   ok(opened.getString("route").equals(identity.getString("route"))&&opened.getJSONObject("metadata").getString("cid").equals("789"),"handoff same part");
   java.util.concurrent.atomic.AtomicBoolean pgcEarly=new java.util.concurrent.atomic.AtomicBoolean();
   JSONObject episode=BiliSource.resolveBangumiMedia("ep","12346",(u,max)->{
       if(u.encodedPath().endsWith("/season"))return new JSONObject("{code:0,result:{season_id:118920,title:'fixture',episodes:[{id:12346,aid:101,cid:201,bvid:'BV1v3y6zAEnF',duration:90000,title:'2'}]}}");
       ok(pgcEarly.get(),"Bangumi identity before playurl");
       return new JSONObject("{code:0,result:{timelength:90000,quality:32,durl:[{url:'https://test.bilivideo.com/video.mp4'}]}}");
   },x->{},32,identityPgc->{
       ok(identityPgc.toString().contains("/bangumi/play/ep12346")&&!identityPgc.has("media"),"early episode identity");
       pgcEarly.set(true);
   });
   ok(episode.getJSONObject("metadata").getString("cid").equals("201"),"Bangumi CID unchanged");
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
     media.duration=35948;
     ok(!media.matches(35088.28)&&media.matches(35947.8),"MPV rejects truncated long rendition");
     media.hasSubtitles=false;media.originalSubtitleState=0;media.autoCcLookupFailed=true;
     ok(media.canFallbackToAsr()&&media.originalSubtitleState==0,"unknown CC allows AUTO without recording absence");
     media.switchingSubtitle=true;ok(!media.canFallbackToAsr(),"pending selection wins");
     media.switchingSubtitle=false;media.hasSubtitles=true;ok(!media.canFallbackToAsr(),"CC wins");
     media.hasSubtitles=false;media.selectedSubtitleChoice="zh";ok(!media.canFallbackToAsr(),"explicit CC wins");
     try{BiliSource.resolveVideo(new BiliSource.Video(id,2),fetch,x->{});throw new AssertionError("bad P");}catch(java.io.IOException expected){}
   }
   System.out.println("PASS share parser, host restrictions, part selection, real response fixtures, native payload");
 }
}
