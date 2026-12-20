package io.nmd29.wvttsbridge;
import java.util.*;
import org.json.*;
class StreamQualityTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static JSONObject video(int q,int h,String codec,String name,long bandwidth)throws Exception{
        return new JSONObject().put("id",q).put("height",h).put("codecs",codec).put("baseUrl","https://v.bilivideo.com/"+name).put("bandwidth",bandwidth);
    }
    public static void main(String[] args)throws Exception{
        JSONArray videos=new JSONArray().put(video(80,1080,"hev1","hevc",500).put("backupUrl",new JSONArray().put("https://backup.bilivideo.com/hevc"))).put(video(80,1080,"avc1","1080",1000))
            .put(video(64,720,"avc1","720",800)).put(video(32,480,"avc1","480",400)).put(video(16,360,"avc1","360",200))
            .put(video(127,4320,"av01","invalid",3000).put("baseUrl","https://example.com/v"));
        JSONObject root=new JSONObject().put("quality",80).put("dash",new JSONObject().put("video",videos)
            .put("audio",new JSONArray().put(video(0,0,"mp4a","a-low",100)).put(video(0,0,"mp4a","a-high",200))));
        JSONObject parsed=BiliSource.chooseMedia(root);
        List<StreamQuality> all=StreamQuality.read(parsed);
        check(all.size()==4,"Actual only, invalid CDN excluded, codec dedup");
        StreamQuality hd=StreamQuality.select(all,80),auto=StreamQuality.select(all,StreamQuality.AUTO,parsed.getInt("qn"));
        check(hd.video.endsWith("/hevc")&&hd.audio.endsWith("/a-low"),"First API video and audio; no codec/bitrate ranking");
        check(hd.videoUrls.get(1).equals("https://backup.bilivideo.com/hevc")&&hd.videoUrls.get(2).endsWith("/1080"),"API primary then backup then next representation");
        check(hd.audioUrls.size()==2&&hd.audioUrls.get(1).endsWith("/a-high"),"Other bitrate retained");
        check(auto.qn==80&&auto.label().equals("1080p"),"Auto uses granted API quality");
        JSONObject sd=BiliSource.chooseMedia(root.put("quality",32));
        check(StreamQuality.select(StreamQuality.read(sd),StreamQuality.AUTO,sd.getInt("qn")).qn==32,"API grant beats higher DASH candidates");
        check(StreamQuality.lower(all,auto).qn==64&&StreamQuality.lower(all,all.get(3))==null,"Fallback");
        check(StreamQuality.select(all,116).qn==80,"Unavailable preference falls back");
        check(StreamQuality.read(new JSONObject().put("video","https://v.bilivideo.com/one.mp4").put("qn",64)).size()==1,"Legacy MP4");
        try{StreamQuality.read(new JSONObject().put("video","https://v.bilivideo.com/a").put("variants",new JSONArray().put(new JSONObject().put("video","https://evil.example/a"))));throw new AssertionError("foreign CDN");}catch(IllegalArgumentException expected){}
        check(GesturePolicy.dragMode(1,30,10,100,false)==7,"no portrait brightness");
        check(GesturePolicy.dragMode(1,-30,90,100,false)==6,"portrait down minimize");
        check(GesturePolicy.dragMode(30,1,10,100,false)==1,"portrait seek");
        check(GesturePolicy.dragMode(1,30,10,100,true)==2&&GesturePolicy.dragMode(1,30,90,100,true)==3,"landscape brightness+volume");
        System.out.println("PASS available DASH qualities, API ordering, legacy stream, safe fallback and fullscreen gesture gate");
    }
}
