package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.catalog.BiliSource;
import io.nmd29.wvttsbridge.player_ui.GesturePolicy;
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
        check(BiliSource.quality(new JSONObject().put("height",1080))==0,"no invented quality from height");
        JSONObject parsed=BiliSource.chooseMedia(root);
        List<StreamQuality> all=StreamQuality.read(parsed);
        check(all.size()==4,"Actual only, invalid CDN excluded, codec dedup");
        check(!parsed.toString().contains("backup.bilivideo.com"),"No CDN alternatives serialized");
        StreamQuality hd=StreamQuality.select(all,80),auto=StreamQuality.select(all,StreamQuality.AUTO,parsed.getInt("qn"));
        check(hd.video.endsWith("/1080")&&hd.audio.endsWith("/a-high"),"AVC and highest audio bitrate as in 0.8.1");
        check(auto.qn==80&&auto.label().equals("1080p"),"Auto uses highest granted quality");
        check(StreamQuality.requestQn(StreamQuality.AUTO)==127&&StreamQuality.requestQn(80)==80&&StreamQuality.requestQn(32)==32,"Auto asks for account-capped maximum; explicit quality unchanged");
        check(BiliSource.chooseMedia(root,32).getInt("qn")==32,"explicit 480p caps response");
        check(BiliSource.chooseMedia(root,80).getInt("qn")==80,"explicit 1080p");
        JSONObject sd=BiliSource.chooseMedia(root.put("quality",32));
        check(StreamQuality.select(StreamQuality.read(sd),StreamQuality.AUTO,sd.getInt("qn")).qn==32,"API grant beats higher DASH candidates");
        check(StreamQuality.select(all,116).qn==80,"Unavailable preference falls back");
        check(StreamQuality.read(new JSONObject().put("video","https://v.bilivideo.com/one.mp4").put("qn",64)).size()==1,"Legacy MP4");
        try{StreamQuality.read(new JSONObject().put("video","https://v.bilivideo.com/a").put("variants",new JSONArray().put(new JSONObject().put("video","https://evil.example/a"))));throw new AssertionError("foreign CDN");}catch(IllegalArgumentException expected){}
        check(GesturePolicy.dragMode(1,30,10,100,false)==7,"no portrait brightness");
        check(GesturePolicy.dragMode(1,-30,90,100,false)==6,"portrait down minimize");
        check(GesturePolicy.dragMode(30,1,10,100,false)==1,"portrait seek");
        check(GesturePolicy.dragMode(1,30,10,100,true)==2&&GesturePolicy.dragMode(1,30,90,100,true)==3,"landscape brightness+volume");
        System.out.println("PASS available DASH qualities, 0.8.1 primary selection, legacy stream, quality cap and fullscreen gesture gate");
    }
}
