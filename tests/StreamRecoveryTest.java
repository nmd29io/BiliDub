package io.nmd29.wvttsbridge;
import org.json.*;
import java.util.*;
final class StreamRecoveryTest{
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        String base="https://test.bilivideo.com/";
        StreamQuality q=new StreamQuality(new JSONObject().put("qn",64).put("video",base+"v").put("audio",base+"a192")
            .put("videoUrls",new JSONArray().put(base+"v2")).put("audioUrls",new JSONArray().put(base+"a128").put(base+"a64")));
        StreamRecovery r=new StreamRecovery();
        check(r.record(q,true,100),"first actual error");StreamQuality alt=r.sameVideoAudio(q);
        check(alt.video.equals(q.video)&&alt.audio.endsWith("a128")&&r.video.isEmpty(),"audio recovery does not blacklist video");
        check(r.record(alt,true,200),"second audio error");check(r.sameVideoAudio(alt).audio.endsWith("a64"),"different bitrate");
        check(r.record(q,false,300),"video error");check(r.next(q,Collections.singletonList(q),false).video.endsWith("v2"),"video fallback");
        check(!r.allow(45100),"elapsed budget");r.reset();for(int i=0;i<6;i++)check(r.record(q,false,1000+i),"bounded retries");
        check(!r.record(q,false,1007),"max attempts");
        r.reset();
        check(r.record(q,false,5000)&&!r.shouldRefreshVideo(403,false,false,5000),"try initial backup");
        check(r.record(q,false,5100)&&r.shouldRefreshVideo(403,false,false,5100),"fresh DASH after repeated denied access");
        check(!r.shouldRefreshVideo(500,false,false,5100),"not for generic server failures");
        check(!r.shouldRefreshVideo(403,true,false,5100),"do not exhaust fresh DASH stage immediately");
        check(r.record(q,false,5200)&&r.record(q,false,5300),"fresh candidates");
        check(r.shouldRefreshVideo(403,true,false,5300),"authorized MP4 stage before retry limit");
        check(!r.shouldRefreshVideo(403,true,true,5300)&&!r.shouldRefreshVideo(403,true,false,51000),"bounded refresh stages and wall time");
        PlaybackController p=new PlaybackController();p.setIntent(true);
        PlaybackController.Snapshot snapshot=p.snapshot(42,1.5,100,false,1);
        check(snapshot.position==42&&snapshot.rate==1.5&&snapshot.play&&!snapshot.shouldPause(true,true),"resume intent independent of buffering");
        p.setIntent(false);check(p.snapshot(42,2,100,true,1.25).shouldPause(true,true),"paused state preserved");
        check(p.snapshot(42,2,100,true,1.25).rate==1.25,"temporary hold speed not persisted");
        System.out.println("PASS audio-only retry, video retry, time and attempt budget, playback intent and speed snapshot");
    }
}
