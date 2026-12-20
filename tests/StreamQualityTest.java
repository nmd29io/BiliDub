package io.nmd29.wvttsbridge;
import java.util.*;
import org.json.*;
class StreamQualityTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static JSONObject video(int q,int h,String codec,String name,long bandwidth)throws Exception{
        return new JSONObject().put("id",q).put("height",h).put("codecs",codec).put("baseUrl","https://v.bilivideo.com/"+name).put("bandwidth",bandwidth);
    }
    public static void main(String[] args)throws Exception{
        JSONArray videos=new JSONArray().put(video(80,1080,"avc1","1080",1000)).put(video(80,1080,"hev1","hevc",500))
            .put(video(64,720,"avc1","720",800)).put(video(32,480,"avc1","480",400)).put(video(16,360,"avc1","360",200))
            .put(video(127,4320,"av01","invalid",3000).put("baseUrl","https://example.com/v"));
        JSONObject root=new JSONObject().put("dash",new JSONObject().put("video",videos)
            .put("audio",new JSONArray().put(video(0,0,"mp4a","a-low",100)).put(video(0,0,"mp4a","a-high",200))));
        JSONObject parsed=BiliSource.chooseMedia(root);
        List<StreamQuality> all=StreamQuality.read(parsed);
        check(all.size()==4,"Actual only, invalid CDN excluded, codec dedup");
        StreamQuality hd=StreamQuality.select(all,80),auto=StreamQuality.select(all,StreamQuality.AUTO);
        check(hd.video.endsWith("/1080")&&hd.audio.endsWith("/a-high"),"HD selection, AVC preferred");
        check(hd.audioUrls.size()==2&&hd.audioUrls.get(1).endsWith("/a-low"),"lower bitrate retained");
        check(auto.qn==64&&auto.label().equals("720p"),"Auto balanced");
        check(StreamQuality.lower(all,auto).qn==32&&StreamQuality.lower(all,all.get(3))==null,"Fallback");
        check(StreamQuality.select(all,116).qn==80,"Unavailable preference falls back");
        check(StreamQuality.read(new JSONObject().put("video","https://v.bilivideo.com/one.mp4").put("qn",64)).size()==1,"Legacy MP4");
        try{StreamQuality.read(new JSONObject().put("video","https://v.bilivideo.com/a").put("variants",new JSONArray().put(new JSONObject().put("video","https://evil.example/a"))));throw new AssertionError("foreign CDN");}catch(IllegalArgumentException expected){}
        check(GesturePolicy.dragMode(1,30,10,100,false)==7,"no portrait brightness");
        check(GesturePolicy.dragMode(1,-30,90,100,false)==6,"portrait down minimize");
        check(GesturePolicy.dragMode(30,1,10,100,false)==1,"portrait seek");
        check(GesturePolicy.dragMode(1,30,10,100,true)==2&&GesturePolicy.dragMode(1,30,90,100,true)==3,"landscape brightness+volume");
        System.out.println("PASS available DASH qualities, codec preference, legacy stream, safe fallback and fullscreen gesture gate");
    }
}
