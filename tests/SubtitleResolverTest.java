package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.catalog.BiliWbi;
import io.nmd29.wvttsbridge.history_storage.LegacyVideoCache;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import okhttp3.HttpUrl;
final class SubtitleResolverTest {
    static void ok(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    static JSONObject media(int part,String cid)throws Exception{
        JSONObject meta=new JSONObject().put("aid","123").put("bvid","BV1hLUhzVEgE").put("cid",cid).put("part",part)
            .put("duration",106).put("expected",106).put("title","Test").put("track","").put("method","none").put("verification","none").put("objectPath","");
        return new JSONObject().put("route","/video/BV1hLUhzVEgE/?p="+part).put("metadata",meta)
            .put("media",new JSONObject().put("video","https://example.test/secret?token=secret")).put("subtitlePending",true);
    }
    static JSONObject nav()throws Exception{return new JSONObject().put("data",new JSONObject().put("wbi_img",new JSONObject()
        .put("img_url","https://i0.hdslb.com/bfs/wbi/0123456789abcdef0123456789abcdef.png")
        .put("sub_url","https://i0.hdslb.com/bfs/wbi/fedcba9876543210fedcba9876543210.png")));}
    static JSONObject track(String language,String url)throws Exception{return new JSONObject().put("lan",language).put("subtitle_url",url);}
    static JSONObject catalogue(boolean login,JSONObject... tracks)throws Exception{return new JSONObject().put("code",0).put("data",new JSONObject()
        .put("need_login_subtitle",login).put("subtitle",new JSONObject().put("subtitles",new JSONArray(Arrays.asList(tracks)))));}
    static JSONObject body()throws Exception{return new JSONObject().put("body",new JSONArray().put(new JSONObject().put("from",1).put("to",2).put("content","测试"))); }
    static void fails(JSONObject initial,BiliSubtitle.Fetcher f,String label)throws Exception{
        try{BiliSubtitle.resolve(initial,f,x->{});throw new AssertionError(label);}catch(BiliSubtitle.Status expected){}
    }
    static JSONObject cue(double from,double to,String text)throws Exception{
        return new JSONObject().put("from",from).put("to",to).put("content",text);
    }
    static void timelineRegression()throws Exception{
        // BV1fhU4z2EsA P1: metadata 10133s, 3173 entries; final three timestamps
        // are from the observed CDN response. Other entries use synthetic text/timing.
        JSONArray body=new JSONArray();
        for(int i=0;i<3170;i++)body.put(cue(i*3.19,i*3.19+1,"fixture "+i));
        body.put(cue(10133.83,10135.79,"tail1")).put(cue(10135.79,10137.89,"tail2")).put(cue(10137.89,10141.92,"tail3"));
        JSONObject initial=media(1,"44539972385");
        initial.put("route","/video/BV1fhU4z2EsA/?p=1");
        initial.getJSONObject("metadata").put("bvid","BV1fhU4z2EsA").put("aid","117803101323396").put("duration",10133).put("expected",10133);
        List<String> logs=new ArrayList<>();
        JSONObject resolved=BiliSubtitle.resolve(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/wbi/v2")){
                ok("44539972385".equals(u.queryParameter("cid")),"BV1fhU4z2EsA CID");
                return catalogue(false,track("ai-zh","//aisubtitle.hdslb.com/timeline.json"));
            }
            if(u.encodedPath().equals("/timeline.json"))return new JSONObject().put("body",body);
            throw new AssertionError("unexpected fallback after valid track");
        },logs::add);
        JSONArray retained=resolved.getJSONArray("cues");
        ok(retained.length()==3170&&retained.getJSONArray(0).getString(2).equals("fixture 0")&&retained.getJSONArray(3169).getString(2).equals("fixture 3169"),"retain 3170 of 3173");
        ok(logs.toString().contains("3173 gốc · 3170 hợp lệ · 3 bỏ (3 ngoài video) · 0 clamp"),"tail counts");
        JSONArray mixed=new JSONArray().put(cue(9,14,"<b>tail</b>").put("music",true))
            .put(cue(1,2,"valid")).put(cue(10,11,"outside")).put(cue(-1,1,"negative"))
            .put(cue(2,2,"zero")).put(cue(2,1,"reversed")).put(cue(2,3,"   "))
            .put(cue(2,3,"x".repeat(3996))).put(new JSONObject().put("from","wrong").put("to",3).put("content","invalid"))
            .put(new JSONObject().put("from",2).put("to",3).put("content",JSONObject.NULL))
            .put(new JSONObject().put("from",2).put("to",3).put("content",123)).put("not an object");
        logs.clear();JSONArray clean=BiliSubtitle.cues(mixed,10,logs::add);
        JSONArray music=BiliSubtitle.cues(new JSONArray().put(cue(0,1,"♪ sample")).put(cue(1,2,"ordinary").put("type","lyrics")),10);
        ok(music.getJSONArray(0).length()==3&&music.getJSONArray(1).optBoolean(3,false),"defer music text classification, preserve explicit flags");
        ok(clean.length()==2&&clean.getJSONArray(0).getDouble(0)==1&&clean.getJSONArray(0).getDouble(1)==2&&clean.getJSONArray(0).getString(2).equals("valid"),"sort and retain ordinary cue");
        ok(clean.getJSONArray(1).getDouble(0)==9&&clean.getJSONArray(1).getDouble(1)==10&&clean.getJSONArray(1).getString(2).equals("tail")&&clean.getJSONArray(1).getBoolean(3),"clamp and preserve music");
        ok(logs.toString().contains("12 gốc · 2 hợp lệ · 10 bỏ (1 ngoài video) · 1 clamp"),"mixed counts");
        logs.clear();
        try{BiliSubtitle.cues(new JSONArray().put(cue(10,11,"outside")),10,logs::add);throw new AssertionError("all invalid accepted");}
        catch(BiliSubtitle.Status expected){ok("track rỗng".equals(expected.label)&&logs.toString().contains("0 hợp lệ"),"all invalid logged and rejected");}
        try{BiliSubtitle.cues(null,10);throw new AssertionError("missing body accepted");}catch(BiliSubtitle.Status expected){}
        try{BiliSubtitle.cues(body,Double.NaN);throw new AssertionError("invalid duration accepted");}catch(BiliSubtitle.Status expected){}
        File dir=Files.createTempDirectory("subs-timeline").toFile();
        SubtitleCache cache=new SubtitleCache(dir);
        ok(cache.write(resolved,"guest",32,cache.epoch()),"normalized track cache write");
        ok(cache.read(initial,"guest",32).getJSONArray("cues").length()==3170,"normalized track cache read");
        cache.clear();
        System.out.println("PASS BV1fhU4z2EsA timeline regression: 3170/3173, clamp, invalid cues, cache");
    }
    static void probeRegression()throws Exception{
        List<String> paths=new ArrayList<>(),logs=new ArrayList<>();
        BiliSubtitle.probe(media(1,"456"),(u,max)->{
            paths.add(u.encodedPath());
            switch(u.encodedPath()){
                case "/x/web-interface/nav":return nav().put("code",-101);
                case "/x/player/wbi/v2":
                    ok(u.queryParameter("w_rid")!=null&&u.queryParameter("cid").equals("456"),"probe signs actual WBI query");
                    return catalogue(true);
                case "/x/player/v2":throw new java.net.SocketTimeoutException();
                case "/x/v2/dm/view":
                    ok(u.queryParameter("oid").equals("456")&&u.queryParameter("aid").equals("123"),"probe DM identity");
                    return catalogue(false,track("ai-zh","https://aisubtitle.hdslb.com/fixture.json"));
                default:throw new AssertionError("probe must not fetch CDN");
            }
        },logs::add);
        ok(paths.equals(Arrays.asList("/x/web-interface/nav","/x/player/wbi/v2","/x/player/v2","/x/v2/dm/view")),"probe separately regardless of earlier outcomes");
        String report=String.join("\n",logs);
        ok(report.contains("khóa WBI hợp lệ")&&report.contains("cần đăng nhập")&&report.contains("timeout")&&report.contains("1 URL vi/zh hợp lệ"),"separate statuses");
        ok(!report.contains("fixture.json")&&!report.contains("w_rid"),"no signed URLs in report");
        paths.clear();logs.clear();
        BiliSubtitle.probe(media(1,"456"),(u,max)->{
            paths.add(u.encodedPath());
            if(u.encodedPath().endsWith("/nav"))throw new java.net.SocketTimeoutException();
            return new JSONObject().put("code",0).put("data",new JSONObject());
        },logs::add);
        ok(paths.equals(Arrays.asList("/x/web-interface/nav","/x/player/v2","/x/v2/dm/view")),"nav failure never prevents other probes");
        ok(logs.toString().contains("thiếu khóa WBI")&&logs.toString().contains("Thiếu catalogue"),"missing catalogue distinct from no tracks");
        System.out.println("PASS independent subtitle API probe, WBI/DM identity, timeout/login/schema, no CDN access or signed URL logging");
    }
    static void fastFallbackRegression()throws Exception{
        JSONObject initial=media(1,"456");List<String> calls=new ArrayList<>();
        JSONObject dm=BiliSubtitle.resolve(initial,(u,max)->{
            calls.add(u.encodedPath());
            switch(u.encodedPath()){
                case "/x/web-interface/nav":return nav();
                case "/x/player/wbi/v2":return catalogue(true);
                case "/x/v2/dm/view":return catalogue(false,track("ai-zh","https://aisubtitle.hdslb.com/dm.json"));
                case "/dm.json":return body();
                default:throw new AssertionError("unnecessary legacy request: "+u.encodedPath());
            }
        },x->{});
        ok(dm.getJSONObject("metadata").getString("method").equals("dm"),"guest DM track after login-restricted WBI");
        ok(calls.size()==4&&!calls.contains("/x/player/v2"),"skip redundant legacy player after valid WBI");
        calls.clear();
        JSONObject none=BiliSubtitle.resolve(initial,(u,max)->{
            calls.add(u.encodedPath());if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/v2"))throw new AssertionError("redundant legacy request");
            return catalogue(false);
        },x->{});
        ok(none.getString("source").equals("none")&&calls.size()==3,"authoritative absence without redundant player");
        calls.clear();
        fails(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/v2"))throw new AssertionError("redundant legacy request");
            if(u.host().equals("api.bilibili.com")){
                JSONObject[] choices=new JSONObject[5];
                for(int i=0;i<choices.length;i++)choices[i]=track("zh","https://aisubtitle.hdslb.com/"+i+".json");
                return catalogue(false,choices);
            }
            calls.add(u.encodedPath());throw new SocketTimeoutException();
        },"CDN timeouts remain errors, not absence");
        ok(calls.size()==BiliSubtitle.MAX_DOWNLOADS&&BiliSubtitle.MAX_DOWNLOADS==3,"bounded unique downloads");
        ok(BiliSubtitle.NETWORK_BUDGET_MS==22000&&BiliSubtitle.API_TIMEOUT_MS==5000&&BiliSubtitle.CDN_TIMEOUT_MS==12000,"short network budget");
        System.out.println("PASS skip duplicate player catalogue, retain DM guest fallback, CDN cap and error semantics");
    }
    static void precheckRegression()throws Exception{
        JSONObject initial=media(1,"456");List<String> calls=new ArrayList<>();
        BiliSubtitle.Availability found=BiliSubtitle.availability(initial,(u,max)->{
            calls.add(u.encodedPath());if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/wbi/v2"))return catalogue(true);
            if(u.encodedPath().equals("/x/v2/dm/view"))return catalogue(false,track("ai-zh","https://aisubtitle.hdslb.com/fixture.json"));
            throw new AssertionError("must not download CDN during metadata check");
        },"",x->{});
        ok(found.state==BiliSubtitle.Availability.HAS&&calls.size()==3,"metadata only with DM fallback");
        calls.clear();JSONObject ready=BiliSubtitle.resolve(initial,(u,max)->{calls.add(u.encodedPath());return body();},x->{},"",found);
        ok(calls.equals(Arrays.asList("/fixture.json"))&&ready.getString("source").equals("zh"),"fresh URL skips API calls");
        BiliSubtitle.Availability none=BiliSubtitle.availability(initial,(u,max)->u.encodedPath().endsWith("/nav")?nav():catalogue(false),"",x->{});
        ok(none.state==BiliSubtitle.Availability.NONE,"explicit absence both catalogues");
        ok(BiliSubtitle.resolve(initial,(u,max)->{throw new AssertionError("no network for fresh absence");},x->{},"",none).getString("source").equals("none"),"immediate ASR eligible");
        BiliSubtitle.Availability unknown=BiliSubtitle.availability(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().contains("/wbi/"))return catalogue(true);
            return catalogue(false);
        },"",x->{});
        ok(unknown.state==BiliSubtitle.Availability.UNKNOWN,"login restriction is unknown");
        BiliSubtitle.Availability malformed=BiliSubtitle.availability(initial,(u,max)->u.encodedPath().endsWith("/nav")?nav():catalogue(false,track("?", "")),"",x->{});
        ok(malformed.state==BiliSubtitle.Availability.UNKNOWN,"nonempty malformed catalogue is not confirmed absence");
        JSONObject spanish=BiliSubtitle.selected(initial,(u,max)->u.encodedPath().endsWith("/nav")?nav():u.host().equals("api.bilibili.com")?catalogue(false,track("ai-es","https://aisubtitle.hdslb.com/fixture.json")):body(),"","ai-es",x->{});
        ok("es".equals(spanish.getString("source"))&&spanish.getJSONArray("cues").length()==1,"select actual non-default caption language");
        fails(initial,(u,max)->{if(u.encodedPath().endsWith("/nav"))return nav();if(u.encodedPath().contains("/wbi/"))return catalogue(false);throw new SocketTimeoutException();},"empty WBI plus failed DM is unknown");
        System.out.println("PASS metadata-only precheck, direct CDN hint, confirmed absence and unknown");
    }
    public static void main(String[] args)throws Exception{
        precheckRegression();
        fastFallbackRegression();
        JSONObject alt=track("zh","https://aisubtitle.hdslb.com/main.json").put("subtitle_url_v2","//aisubtitle.hdslb.com/alternate.json");
        List<String> paths=new ArrayList<>(),diagnostics=new ArrayList<>();
        BiliSubtitle.Fetcher alternate=(u,max)->{
            paths.add(u.encodedPath());
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.host().equals("api.bilibili.com"))return catalogue(false,alt);
            if(u.encodedPath().equals("/main.json"))throw new SocketTimeoutException();
            return body();
        };
        ok(BiliSubtitle.resolve(media(1,"456"),alternate,x->{}).getString("source").equals("zh"),"v2 CDN fallback");
        paths.clear();BiliSubtitle.probe(media(1,"456"),alternate,diagnostics::add,true);
        ok(Collections.frequency(paths,"/main.json")==1&&Collections.frequency(paths,"/alternate.json")==1&&diagnostics.toString().contains("1 cue hợp lệ"),"probe CDN dedup and validation");
        probeRegression();
        timelineRegression();
        JSONObject initial=media(2,"456");List<String> logs=new ArrayList<>();
        JSONObject result=BiliSubtitle.resolve(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/wbi/v2")){
                ok("456".equals(u.queryParameter("cid"))&&u.queryParameter("w_rid").matches("[0-9a-f]{32}"),"WBI selected part");
                return catalogue(false,track("zh","//aisubtitle.hdslb.com/first.json?secret=xyz"),track("ai-zh","//aisubtitle.hdslb.com/zh.json"));
            }
            if(u.encodedPath().equals("/first.json"))throw new UnknownHostException("secret=xyz");
            if(u.encodedPath().equals("/zh.json"))return new JSONObject().put("data",body());
            throw new AssertionError("unexpected "+u.encodedPath());
        },logs::add);
        ok(result.getString("source").equals("zh")&&result.getJSONArray("cues").length()==1,"next AI track after CDN failure");
        ok(logs.toString().contains("DNS")&&!logs.toString().contains("secret"),"safe log");
        JSONObject preferred=BiliSubtitle.resolve(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/wbi/v2"))return catalogue(false,track("vi","//aisubtitle.hdslb.com/v.json"),track("zh","//aisubtitle.hdslb.com/c.json"));
            ok(u.encodedPath().equals("/c.json"),"prefer original Chinese");
            return new JSONObject().put("data",body());
        },x->{});
        ok("zh".equals(preferred.getString("source")),"original track");
        JSONObject legacy=BiliSubtitle.resolve(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/wbi/v2"))return new JSONObject().put("code",-400);
            if(u.encodedPath().equals("/x/v2/dm/view"))return catalogue(false,track("zh-CN","https://aisubtitle.hdslb.com/zh.json"));
            if(u.encodedPath().equals("/zh.json"))return body();
            throw new AssertionError("unexpected "+u.encodedPath());
        },x->{});
        ok(legacy.getJSONObject("metadata").getString("method").equals("dm"),"DM replaces legacy player");
        JSONObject dm=BiliSubtitle.resolve(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/v2/dm/view")){ok("456".equals(u.queryParameter("oid")),"DM CID");return catalogue(false,track("zh","//aisubtitle.hdslb.com/zh.json"));}
            if(u.encodedPath().equals("/zh.json"))return body();
            return new JSONObject().put("code",-400);
        },x->{});
        ok(dm.getJSONObject("metadata").getString("method").equals("dm"),"existing DM JSON");
        ok(BiliSubtitle.resolve(initial,(u,max)->u.encodedPath().endsWith("/nav")?nav():catalogue(false),x->{}).getString("source").equals("none"),"no track");
        // A key from the validated play session must eliminate the second nav request.
        JSONObject seeded=BiliSubtitle.resolve(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))throw new AssertionError("duplicate nav");
            if(u.encodedPath().equals("/x/player/wbi/v2")){
                ok(u.queryParameter("w_rid")!=null,"reused WBI seed signed");
                return catalogue(false,track("zh","//aisubtitle.hdslb.com/zh.json"));
            }
            return body();
        },x->{},BiliWbi.key(nav()));
        ok(seeded.getString("source").equals("zh"),"reused play-session key");
        fails(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/wbi/v2"))return new JSONObject().put("code",0).put("data",new JSONObject());
            throw new java.net.SocketTimeoutException();
        },"missing catalogue plus timeout is not authoritative absence");
        fails(initial,(u,max)->u.encodedPath().endsWith("/nav")?nav():catalogue(true),"need login");
        fails(initial,(u,max)->u.encodedPath().endsWith("/nav")?nav():catalogue(false,track("zh","https://evil.test/sub")),"invalid host");
        fails(initial,(u,max)->{if(u.encodedPath().endsWith("/nav"))return nav();if(!u.host().equals("api.bilibili.com"))throw new IOException();return catalogue(false,track("zh","//aisubtitle.hdslb.com/zh.json"));},"CDN IO not no track");
        fails(initial,(u,max)->{if(u.encodedPath().endsWith("/nav"))return nav();throw new JSONException("binary/protobuf");},"non-JSON is failure");
        ok(!BiliSubtitle.cdn(HttpUrl.parse("https://api.bilibili.com/x/"))&&!BiliSubtitle.cdn(HttpUrl.parse("http://aisubtitle.hdslb.com/a")),"redirect safety");
        JSONObject pgc=media(1,"456");
        pgc.put("route","/bangumi/play/ep7");pgc.getJSONObject("metadata").put("ep","7");
        ok(BiliSubtitle.resolve(pgc,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/wbi/v2")){
                ok("7".equals(u.queryParameter("ep_id"))&&"123".equals(u.queryParameter("aid")),"PGC IDs");
                return catalogue(false,track("zh","//aisubtitle.hdslb.com/zh.json"));
            }
            return body();
        },x->{}).getString("source").equals("zh"),"PGC track");
        File root=Files.createTempDirectory("subs-test").toFile(),dir=new File(root,"raw-subtitles");
        SubtitleCache cache=new SubtitleCache(dir);
        long epoch=cache.epoch();
        ok(cache.write(result,"guest",32,epoch),"write positive");
        ok(cache.read(initial,"guest",32).getJSONArray("cues").length()==1,"cache hit");
        JSONObject preview=new JSONObject(initial.toString());
        preview.getJSONObject("metadata").put("preview",true).put("duration",10);
        JSONObject previewResult=new JSONObject(result.toString());
        previewResult.getJSONObject("metadata").put("preview",true).put("duration",10);
        ok(cache.read(preview,"guest",32)==null&&!cache.write(previewResult,"guest",32,epoch),"preview cache isolated");
        ok(cache.read(initial,"guest",32)!=null,"full track preserved after preview");
        ok(cache.read(media(1,"455"),"guest",32)==null&&cache.read(initial,"other",32)==null,"part/scope isolation");
        ok(cache.read(initial,"guest",0)==null,"disabled");
        ok(Arrays.equals(cache.stats(),new long[]{dir.listFiles()[0].length(),1,1}),"stats");
        JSONObject english=new JSONObject(result.toString());
        english.put("source","en");english.getJSONObject("metadata").put("track","en");
        ok(cache.write(english,"guest",32,cache.epoch()),"alternate track retained");
        ok(cache.read(initial,"guest",32,"en")!=null&&cache.read(initial,"guest",32,result.getJSONObject("metadata").getString("track"))!=null,"independent track cache");
        cache.clear();epoch=cache.epoch();ok(cache.write(result,"guest",32,epoch),"restore single-track fixture");

        String raw=Files.readString(dir.listFiles()[0].toPath());ok(!raw.contains("secret")&&!raw.contains("https:"),"no stream/CDN query");
        Files.writeString(dir.listFiles()[0].toPath(),"corrupt");ok(cache.read(initial,"guest",32)==null,"corruption evicted");
        ok(cache.write(result,"guest",32,epoch),"restore");
        File expired=dir.listFiles()[0];JSONObject expiredPayload=new JSONObject(Files.readString(expired.toPath()));
        expiredPayload.put("created",System.currentTimeMillis()-8L*24*60*60*1000);
        Files.writeString(expired.toPath(),expiredPayload.toString());ok(cache.read(initial,"guest",32)==null,"TTL");
        ok(cache.write(result,"guest",32,epoch),"restore after expiry");
        cache.clear();ok(cache.read(initial,"guest",32)==null&&!cache.write(result,"guest",32,epoch),"clear blocks in-flight write");
        ok(cache.write(result,"guest",32,cache.epoch()),"new generation");
        cache.trim(0);ok(cache.stats()[0]==0,"zero quota");
        File old=new File(root,"video-ranges"),other=new File(root,"other");old.mkdir();other.mkdir();
        Files.writeString(new File(old,"old.range").toPath(),"data");Files.writeString(new File(other,"keep").toPath(),"data");
        LegacyVideoCache.clear(old);ok(!old.exists()&&new File(other,"keep").exists(),"legacy-only migration");
        System.out.println("PASS subtitle WBI, fallback, AI, CDN failure, login, raw cache, account/part isolation, clear, migration");
    }
}
