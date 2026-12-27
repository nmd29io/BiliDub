package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.subtitle_asr.TrackInfo;
import org.json.*;
final class XMetadataTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        String id="1800000000000000000";
        JSONObject result=XMetadata.result(id,1,12.5,"A public video","Example","https://video.twimg.com/high.mp4?tag=12",720,1280);
        check(result.getJSONObject("media").getString("video").equals("https://video.twimg.com/high.mp4?tag=12"),"safe MP4");
        check(result.getString("route").equals("/x/status/"+id+"/video/1"),"original X route");
        JSONObject meta=result.getJSONObject("metadata");new TrackInfo(meta,result.getString("route"));
        check(meta.getDouble("duration")==12.5&&meta.getBoolean("portraitVideo"),"duration seconds and portrait");
        check(!result.getBoolean("subtitlePending")&&result.getJSONArray("cues").length()==0,"ASR handoff");
        for(String bad:new String[]{"https://video.twimg.com.evil.test/a.mp4","http://video.twimg.com/a.mp4","https://video.twimg.com/a.m3u8","https://x@video.twimg.com/a.mp4"}){
            try{XMetadata.mp4(bad);throw new AssertionError("accepted unsafe URL");}catch(IllegalArgumentException expected){}
        }
        XMetadata.Entry e=new XMetadata.Entry(id,1,meta);check(e.url.equals("https://x.com/i/status/"+id+"/video/1"),"preview ID");
        JSONArray variants=new JSONArray()
            .put(new JSONObject().put("content_type","video/mp4").put("url","https://video.twimg.com/unknown.mp4"))
            .put(new JSONObject().put("content_type","video/mp4").put("url","https://video.twimg.com/low.mp4").put("bitrate",256000))
            .put(new JSONObject().put("content_type","video/mp4").put("url","https://video.twimg.com/high.mp4").put("bitrate",2000000))
            .put(new JSONObject().put("content_type","video/mp4").put("url","https://evil.test/fake.mp4").put("bitrate",1))
            .put(new JSONObject().put("content_type","application/x-mpegURL").put("url","https://video.twimg.com/playlist.m3u8").put("bitrate",9999999));
        check(XMetadata.selectMp4(variants,false).endsWith("/high.mp4"),"default highest MP4");
        check(XMetadata.selectMp4(variants,true).endsWith("/low.mp4"),"data saving lowest known MP4");
        check(XMetadata.selectMp4(new JSONArray().put(variants.getJSONObject(0)),true).endsWith("/unknown.mp4"),"unknown bitrate fallback");
        check(XMetadata.selectMp4(new JSONArray().put(variants.getJSONObject(3)),false).isEmpty(),"reject unsafe variant");
        String thumb="https://pbs.twimg.com/ext_tw_video_thumb/123/pu/img/test.jpg";
        check(XMetadata.cover(thumb).equals(thumb),"X thumb");
        check(new XMetadata.Entry(id,1,meta.put("cover",thumb)).cover.equals(thumb),"preview cover");
        for(String bad:new String[]{"http://pbs.twimg.com/media/a.jpg","https://pbs.twimg.com.evil.test/media/a.jpg","https://a@pbs.twimg.com/media/a.jpg","https://pbs.twimg.com:444/media/a.jpg","https://pbs.twimg.com/other/a.jpg","https://pbs.twimg.com/media/../a.jpg","https://pbs.twimg.com/media/a.jpg#bad"})
            check(XMetadata.cover(bad).isEmpty(),"reject unsafe cover");
        System.out.println("PASS X metadata identity, safe MP4, ASR handoff and preview");
    }
}
