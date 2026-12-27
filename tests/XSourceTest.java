package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.subtitle_asr.AsrConfig;
import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.playback.VideoId;
import io.nmd29.wvttsbridge.history_storage.WatchEntry;

import org.json.*;
import okhttp3.*;

final class XSourceTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        String id="1800000000000000000";
        check(AsrConfig.endpoint("https://example.test/v1/").equals("https://example.test/v1/audio/transcriptions"),"ASR base endpoint");
        check(AsrConfig.endpoint("https://example.test/v1/audio/transcriptions/").equals("https://example.test/v1/audio/transcriptions"),"ASR full endpoint");
        boolean unsafe=false;try{AsrConfig.endpoint("http://example.test/v1");}catch(Exception e){unsafe=true;}check(unsafe,"HTTPS ASR");
        check(XSource.identity("Share https://x.com/example/status/"+id+"?s=20")[0].equals(id),"shared URL");
        check(XSource.identity("https://x.com.evil.test/user/status/"+id)==null,"reject lookalike");
        check(XSource.identity("https://x.com@evil.test/user/status/"+id)==null,"reject userinfo");
        check(VideoId.parse("https://twitter.com/example/status/"+id).equals(VideoId.fromRoute("/x/status/"+id+"/video/1")),"stable identity");
        JSONObject variants=new JSONObject().put("content_type","video/mp4").put("bitrate",1000).put("url","https://video.twimg.com/test.mp4");
        JSONObject data=new JSONObject().put("id_str",id).put("text","Example").put("mediaDetails",new JSONArray().put(new JSONObject().put("type","video").put("video_info",new JSONObject().put("duration_millis",3000).put("variants",new JSONArray().put(variants)))));
        boolean rejected=false;try{NativeMedia.xCdn("https://video.twimg.com.evil.test/a.mp4");}catch(Exception e){rejected=true;}check(rejected,"CDN boundary");
        JSONObject video=data.getJSONArray("mediaDetails").getJSONObject(0);
        video.put("media_url_https","https://pbs.twimg.com/media/test.jpg");
        video.put("original_info",new JSONObject().put("width",720).put("height",1280));
        video.getJSONObject("video_info").getJSONArray("variants").put(new JSONObject().put("content_type","video/mp4").put("bitrate",999999).put("url","https://evil.test/private.mp4"));
        JSONObject user=new JSONObject().put("__typename","User").put("legacy",new JSONObject().put("name","Public").put("screen_name","example").put("protected",false));
        JSONObject tweet=new JSONObject().put("__typename","Tweet").put("rest_id",id)
            .put("legacy",new JSONObject().put("id_str",id).put("full_text","Example").put("favorite_count",5).put("reply_count",2).put("retweet_count",1).put("created_at","Wed Oct 10 20:19:24 +0000 2018").put("extended_entities",new JSONObject().put("media",new JSONArray().put(video))))
            .put("core",new JSONObject().put("user_results",new JSONObject().put("result",user)));
        JSONObject gql=new JSONObject().put("data",new JSONObject().put("tweetResult",new JSONObject().put("result",tweet)));
        JSONObject parsed=XGraphql.parse(gql,id,1);
        NativeMedia nativeMedia=new NativeMedia("id",parsed.getString("route"),parsed.getJSONObject("metadata"),parsed.getJSONObject("media"));
        check(nativeMedia.isX&&nativeMedia.videoId.isX()&&nativeMedia.duration==3&&nativeMedia.cid.isEmpty(),"no fake Bili IDs");
        check(nativeMedia.cover.equals("https://pbs.twimg.com/media/test.jpg")&&nativeMedia.xHandle.equals("example")&&nativeMedia.xLikes==5&&nativeMedia.xReplies==2&&nativeMedia.published>0,"X info and thumbnail");
        check(WatchEntry.parse(new WatchEntry(nativeMedia.videoId.url(),"Example",3,1,1,nativeMedia.cover,"","").json()).cover.equals(nativeMedia.cover),"X history cover");
        check(!parsed.getBoolean("subtitlePending")&&parsed.getJSONArray("cues").length()==0,"ASR handoff");
        check(parsed.getJSONObject("metadata").getBoolean("portraitVideo"),"dimensions");
        check(parsed.getJSONObject("media").getString("video").equals("https://video.twimg.com/test.mp4"),"reject unsafe variant");
        user.getJSONObject("legacy").put("protected",true);
        try{XGraphql.parse(gql,id,1);throw new AssertionError("private accepted");}catch(java.io.IOException expected){}
        user.getJSONObject("legacy").put("protected",false);
        try{XGraphql.parse(gql,"1234",1);throw new AssertionError("wrong status accepted");}catch(java.io.IOException expected){}
        try{XGraphql.parse(gql,id,2);throw new AssertionError("wrong part accepted");}catch(java.io.IOException expected){}
        tweet.getJSONObject("legacy").remove("extended_entities");
        JSONObject card=new JSONObject().put("media_entities",new JSONObject().put("photo",new JSONObject().put("type","photo")).put("video",video));
        tweet.put("card",new JSONObject().put("legacy",new JSONObject().put("name","unified_card").put("binding_values",new JSONArray().put(new JSONObject().put("key","unified_card").put("value",new JSONObject().put("string_value",card.toString()))))));
        check(XGraphql.parse(gql,id,1).getJSONObject("media").getString("video").endsWith("/test.mp4"),"unified card");
        JSONObject held=tweet.getJSONObject("card");
        JSONArray cardBindings=new JSONArray();
        String[][] values={{"player_stream_url","https://video.twimg.com/amplify_video/vmap/123.vmap"},{"content_duration_seconds","3"},{"player_width","16"},{"player_height","9"}};
        for(String[] pair:values)cardBindings.put(new JSONObject().put("key",pair[0]).put("value",new JSONObject().put("string_value",pair[1])));
        tweet.put("card",new JSONObject().put("legacy",new JSONObject().put("name","poll4choice_video").put("binding_values",cardBindings)));
        String xml="<vmap xmlns:t='http://twitter.com/schema/videoVMapV2.xsd'><t:videoVariant content_type='video/mp4' url='https://video.twimg.com/640x360/a.mp4'/><t:videoVariant content_type='video/mp4' url='https://video.twimg.com/1280x720/b.mp4'/></vmap>";
        check(XGraphql.parse(gql,id,1,url->xml).getJSONObject("media").getString("video").endsWith("/b.mp4"),"VMAP native video");
        try{XGraphql.vmap("<!DOCTYPE a [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><a>&x;</a>");throw new AssertionError("DTD accepted");}catch(java.io.IOException expected){}
        tweet.put("card",held);
        java.util.List<String> hosts=new java.util.ArrayList<>();
        OkHttpClient fake=new OkHttpClient.Builder().addInterceptor(chain->{
            Request req=chain.request();hosts.add(req.url().host());
            check(req.header("Cookie")==null&&req.header("Authorization")!=null,"no account cookies");
            String body;
            if(req.url().host().equals("api.x.com")){
                check(req.method().equals("POST")&&req.url().encodedPath().equals("/1.1/guest/activate.json"),"guest activation");
                body="{\"guest_token\":\"123456\"}";
            }else{
                check(req.url().host().equals("x.com")&&req.url().encodedPath().endsWith("/TweetResultByRestId"),"direct GraphQL");
                check("123456".equals(req.header("x-guest-token")),"guest passed to X only");
                try{check(new JSONObject(req.url().queryParameter("variables")).getString("tweetId").equals(id),"status ID");}catch(Exception ex){throw new java.io.IOException(ex);}
                body=gql.toString();
            }
            return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
                .body(ResponseBody.create(MediaType.parse("application/json"),body)).build();
        }).build();
        try(XSource resolver=new XSource(fake)){
            JSONObject recovered=resolver.resolve("https://x.com/example/status/"+id);
            check(recovered.getJSONObject("media").getString("video").equals("https://video.twimg.com/test.mp4"),"direct GraphQL");
        }
        check(hosts.equals(java.util.Arrays.asList("api.x.com","x.com")),"no third party");
        for(int status:new int[]{403,404,429}){
            java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
            OkHttpClient limited=new OkHttpClient.Builder().addInterceptor(chain->{
                calls.incrementAndGet();
                return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("fixture")
                    .body(ResponseBody.create(MediaType.parse("application/json"),"{}")).build();
            }).build();
            try(XSource resolver=new XSource(limited)){
                try{resolver.resolve("https://x.com/i/status/"+id);throw new AssertionError("error accepted");}
                catch(java.io.IOException expected){check(expected.getMessage().contains("HTTP "+status),"safe stage/status");}
            }
            check(calls.get()==1,"no fallback on rejection");
        }
        System.out.println("PASS X public GraphQL identity, native media, unified card, CDN boundaries, guest and refusal");
    }
}
