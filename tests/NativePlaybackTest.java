package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.narration.Playback;
import java.util.concurrent.atomic.AtomicLong;
import org.json.*;

class NativePlaybackTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static JSONObject state(String id,int n,double t,boolean running)throws Exception{
        return new JSONObject().put("id",id).put("seq",n).put("time",t).put("rate",1).put("playing",running).put("native",true).put("visible",true);
    }
    public static void main(String[] args)throws Exception{
        check(NativeMedia.cdn("https://upos-a.bilivideo.com/video.m4s").contains("bilivideo.com"));
        for(String unsafe:new String[]{"http://upos-a.bilivideo.com/a","https://127.0.0.1/a","https://upos-a.bilivideo.com.evil.org/a","https://user@upos-a.bilivideo.com/a","https://upos-a.bilivideo.com:1234/a"}){
            try{NativeMedia.cdn(unsafe);throw new AssertionError(unsafe);}catch(IllegalArgumentException ok){}
        }
        AtomicLong clock=new AtomicLong();
        PlaybackTest out=new PlaybackTest();
        Playback p=new Playback((source,items,tr)->{tr.accept("vi");return new byte[]{1};},out,clock::get,(a,b,c,d,e)->{});
        try{
            String id=p.load("zh",new JSONArray("[[0,5,'1'],[6,10,'2']]"));
            p.sync(state(id,1,0,false));Thread.sleep(30);
            check(!out.action.startsWith("play"));
            p.sync(state(id,2,0,true));Thread.sleep(30);
            check(out.action.equals("play1"));
            clock.set(1200);p.sync(state(id,3,1.2,true));check(out.action.equals("play1"));
            clock.set(2800);p.tick();check(out.action.equals("paused"));check(p.sourceStatus().contains("MPV mất trạng thái"));
            p.sync(state(id,4,2.8,true));check(p.sourceStatus().contains("Đồng bộ MPV"));
            p.sync(state(id,5,3,false));check(out.action.equals("paused")||out.action.equals("stopped"));
            p.sync(state(id,6,7,true).put("seek",true));Thread.sleep(30);check(out.action.equals("play1"));
            p.sync(state(id,7,10,false).put("ended",true));check(out.action.equals("stopped"));
        }finally{p.close();}
        System.out.println("PASS CDN validation, native clock, pause, missing sample guard, seek and end");
    }
}
