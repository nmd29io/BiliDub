package io.nmd29.wvttsbridge;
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
        System.out.println("PASS X metadata identity, safe MP4, ASR handoff and preview");
    }
}
