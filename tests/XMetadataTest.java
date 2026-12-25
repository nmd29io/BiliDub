package io.nmd29.wvttsbridge;

import org.json.*;

final class XMetadataTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    static JSONObject post(String id)throws Exception{
        JSONObject low=new JSONObject().put("container","mp4").put("codec","h264").put("bitrate",50000).put("url","https://video.twimg.com/low.mp4");
        JSONObject high=new JSONObject().put("container","mp4").put("codec","h264").put("bitrate",90000).put("url","https://video.twimg.com/high.mp4?tag=12");
        JSONObject unsafe=new JSONObject().put("container","mp4").put("codec","h264").put("bitrate",999999).put("url","https://video.twimg.com.evil.test/bad.mp4");
        JSONObject video=new JSONObject().put("type","video").put("duration",12.5).put("width",720).put("height",1280)
            .put("url","https://video.twimg.com/fallback.mp4").put("formats",new JSONArray().put(low).put(unsafe).put(high));
        return new JSONObject().put("type","status").put("id",id).put("text","A public video").put("author",new JSONObject().put("name","Example")).put("media",new JSONObject().put("videos",new JSONArray().put(video)));
    }
    public static void main(String[] args)throws Exception{
        String id="1800000000000000000";
        JSONObject post=post(id);
        JSONObject response=new JSONObject().put("code",200).put("status",post);
        JSONObject result=XMetadata.fx(response,id,1);
        check(result.getJSONObject("media").getString("video").equals("https://video.twimg.com/high.mp4?tag=12"),"highest safe MP4");
        check(result.getString("route").equals("/x/status/"+id+"/video/1"),"original X route");
        JSONObject meta=result.getJSONObject("metadata");new TrackInfo(meta,result.getString("route"));
        check(meta.getDouble("duration")==12.5&&meta.getBoolean("portraitVideo"),"duration seconds and portrait");
        check(!result.getBoolean("subtitlePending")&&result.getJSONArray("cues").length()==0,"ASR handoff");
        for(String bad:new String[]{"https://video.twimg.com.evil.test/a.mp4","http://video.twimg.com/a.mp4","https://video.twimg.com/a.m3u8","https://x@video.twimg.com/a.mp4"}){
            try{XMetadata.mp4(bad);throw new AssertionError("accepted unsafe URL");}catch(IllegalArgumentException expected){}
        }
        try{XMetadata.fx(response,"1234",1);throw new AssertionError("wrong ID");}catch(java.io.IOException expected){}
        try{XMetadata.fx(response,id,2);throw new AssertionError("wrong part");}catch(java.io.IOException expected){}
        JSONObject hidden=post("1234");hidden.getJSONObject("author").put("protected",true);
        try{XMetadata.fx(new JSONObject().put("code",200).put("status",hidden),"1234",1);throw new AssertionError("private accepted");}catch(java.io.IOException expected){}
        XMetadata.Page page=XMetadata.profile(new JSONObject().put("code",200).put("results",new JSONArray().put(post).put(hidden).put(new JSONObject().put("id","1235"))).put("cursor",new JSONObject().put("bottom","next")));
        check(page.entries.size()==1&&page.entries.get(0).url.equals("https://x.com/i/status/"+id+"/video/1")&&page.cursor.equals("next"),"profile feed only public videos with valid MP4");
        System.out.println("PASS FxEmbed status, identity, safe MP4 selection, ASR handoff and profile feed");
    }
}
