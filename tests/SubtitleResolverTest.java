package io.nmd29.wvttsbridge;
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
    public static void main(String[] args)throws Exception{
        JSONObject initial=media(2,"456");List<String> logs=new ArrayList<>();
        JSONObject result=BiliSubtitle.resolve(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/wbi/v2")){
                ok("456".equals(u.queryParameter("cid"))&&u.queryParameter("w_rid").matches("[0-9a-f]{32}"),"WBI selected part");
                return catalogue(false,track("vi","//aisubtitle.hdslb.com/vi.json?secret=xyz"),track("ai-zh","//aisubtitle.hdslb.com/zh.json"));
            }
            if(u.encodedPath().equals("/vi.json"))throw new UnknownHostException("secret=xyz");
            if(u.encodedPath().equals("/zh.json"))return new JSONObject().put("data",body());
            throw new AssertionError("unexpected "+u.encodedPath());
        },logs::add);
        ok(result.getString("source").equals("zh")&&result.getJSONArray("cues").length()==1,"next AI track after CDN failure");
        ok(logs.toString().contains("DNS")&&!logs.toString().contains("secret"),"safe log");
        JSONObject legacy=BiliSubtitle.resolve(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/player/wbi/v2"))return new JSONObject().put("code",-400);
            if(u.encodedPath().equals("/x/player/v2"))return catalogue(false,track("zh-CN","https://aisubtitle.hdslb.com/zh.json"));
            if(u.encodedPath().equals("/zh.json"))return body();
            throw new AssertionError("unexpected "+u.encodedPath());
        },x->{});
        ok(legacy.getJSONObject("metadata").getString("method").equals("player"),"legacy player");
        JSONObject dm=BiliSubtitle.resolve(initial,(u,max)->{
            if(u.encodedPath().endsWith("/nav"))return nav();
            if(u.encodedPath().equals("/x/v2/dm/view")){ok("456".equals(u.queryParameter("oid")),"DM CID");return catalogue(false,track("zh","//aisubtitle.hdslb.com/zh.json"));}
            if(u.encodedPath().equals("/zh.json"))return body();
            return new JSONObject().put("code",-400);
        },x->{});
        ok(dm.getJSONObject("metadata").getString("method").equals("dm"),"existing DM JSON");
        ok(BiliSubtitle.resolve(initial,(u,max)->u.encodedPath().endsWith("/nav")?nav():catalogue(false),x->{}).getString("source").equals("none"),"no track");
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
        ok(cache.read(media(1,"455"),"guest",32)==null&&cache.read(initial,"other",32)==null,"part/scope isolation");
        ok(cache.read(initial,"guest",0)==null,"disabled");
        ok(Arrays.equals(cache.stats(),new long[]{dir.listFiles()[0].length(),1,1}),"stats");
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
