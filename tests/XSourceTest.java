package io.nmd29.wvttsbridge;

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
        JSONObject result=XSource.parse(data,id,1);
        NativeMedia nativeMedia=new NativeMedia("id",result.getString("route"),result.getJSONObject("metadata"),result.getJSONObject("media"));
        check(nativeMedia.isX&&nativeMedia.videoId.isX()&&nativeMedia.duration==3&&nativeMedia.cid.isEmpty(),"no fake Bili IDs");
        check(!result.getBoolean("subtitlePending"),"do not invoke Bili subtitle resolver");
        boolean rejected=false;try{XSource.parse(data,"1234",1);}catch(Exception e){rejected=true;}check(rejected,"wrong ID");
        rejected=false;try{NativeMedia.xCdn("https://video.twimg.com.evil.test/a.mp4");}catch(Exception e){rejected=true;}check(rejected,"CDN boundary");
        String[] ids={id,"1937341563369124218","1000000000000000000","2000000000000000000","1534728123485274112"};
        String[] tokens={"4d2v7cbm2xj","4p2c62ssoa4","2f9lc2ug9mm","4uj6o5owj98","3pxhntc8y9q"};
        for(int i=0;i<ids.length;i++)check(XSource.token(ids[i]).equals(tokens[i]),"embed token "+i);
        java.util.List<String> hosts=new java.util.ArrayList<>();
        JSONObject fxVideo=new JSONObject().put("type","video").put("url","https://video.twimg.com/fx.mp4").put("duration",3);
        JSONObject post=new JSONObject().put("type","status").put("id",id).put("media",new JSONObject().put("videos",new JSONArray().put(fxVideo)));
        OkHttpClient fake=new OkHttpClient.Builder().addInterceptor(chain->{
            Request req=chain.request();hosts.add(req.url().host());
            check(req.header("Cookie")==null&&req.header("Authorization")==null,"public request has no credentials");
            String body="{}";int code=503;
            if(req.url().host().equals("api.fxtwitter.com")){
                check(req.url().encodedPath().equals("/2/status/"+id),"fx lookup by post ID only");
                body=new JSONObject().put("code",200).put("status",post).toString();code=200;
            }
            return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("fixture")
                .body(ResponseBody.create(MediaType.parse("application/json"),body)).build();
        }).build();
        try(XSource resolver=new XSource(fake)){
            JSONObject recovered=resolver.resolve("https://x.com/example/status/"+id);
            check(recovered.getJSONObject("media").getString("video").equals("https://video.twimg.com/fx.mp4"),"fallback after embed HTTP error");
        }
        check(hosts.equals(java.util.Arrays.asList("cdn.syndication.twimg.com","api.fxtwitter.com")),"direct first, public fallback second");
        System.out.println("PASS X public embed identity, metadata, CDN boundaries and mock HTTP fallback");
    }
}
