package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.runtime.RuntimeAccess;
import io.nmd29.wvttsbridge.infrastructure.SingleFlight;
import io.nmd29.wvttsbridge.history_storage.TitleRef;
import io.nmd29.wvttsbridge.history_storage.WatchEntry;

import java.util.concurrent.*;
import org.json.JSONObject;

final class UseCaseFlowTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        String base="https://www.bilibili.com/video/BV1hLUhzVEgE/";
        VideoId id=VideoId.parse(base);
        check(id!=null&&id.equals(VideoId.parse("https://m.bilibili.com/video/BV1hLUhzVEgE?p=1&spm_id_from=abc")),"canonical P1 aliases");
        check(!id.equals(VideoId.parse(base+"?p=2")),"part isolation");
        check(id.matches(VideoId.parse("https://www.bilibili.com/video/av100/?p=1"),"100"),"AV and BV aliases with verified aid");
        check(VideoId.parse("https://b23.tv/abc")==null,"short link not guessed");
        check(VideoId.parse("https://www.bilibili.com/bangumi/play/ep1234").url().endsWith("/ep1234"),"episode identity");
        check(VideoOpenRequest.open(base).same(id,"100")&&!VideoOpenRequest.open(base).seekCurrent(),"select current preserves playback");
        check(!VideoOpenRequest.resume(base,22).seekCurrent()&&VideoOpenRequest.resume(base,22).at==22,"resume new session position, active session stays current");
        check(VideoOpenRequest.restart(base).seekCurrent()&&VideoOpenRequest.restart(base).at==0,"restart explicit zero");
        WatchEntry old=WatchEntry.parse(new JSONObject().put("url",base).put("title","中文").put("duration",90).put("position",22).put("at",1));
        check(old.url.equals(id.url())&&old.matches("Tiếng Việt","Tiếng Việt")&&old.matches("中文","Tiếng Việt"),"history canonical ID and dual-language search");
        check(WatchEntry.parse(old.json()).position==22&&old.originalTitle().equals("中文"),"legacy history format and position");
        String longTitle=new String(new char[250]).replace('\0','中');
        check(TitleRef.normalize(longTitle).length()==250,"consistent bounded full title");
        SingleFlight<String,String> flight=new SingleFlight<>();
        SingleFlight.Claim<String> leader=flight.claim("profile:title"),follower=flight.claim("profile:title");
        check(leader.owner&&!follower.owner&&leader.result==follower.result,"overlapping surfaces single flight");
        flight.finish("profile:title",follower,"wrong",null);check(!leader.result.isDone(),"follower cannot finish");
        flight.finish("profile:title",leader,"bản dịch",null);
        check(follower.result.get(1,TimeUnit.SECONDS).equals("bản dịch")&&flight.claim("profile:title").owner,"result shared, flight released");
        PlaybackStatePublisher publisher=new PlaybackStatePublisher();
        check(publisher.shouldPublish(3,0,1,false,1000),"initial playback");
        check(!publisher.shouldPublish(3,1,1,false,1250),"suppress redundant media update");
        check(publisher.shouldPublish(3,1,1.5,false,1300),"rate change published");
        check(publisher.shouldPublish(3,20,1.5,true,1400),"seek published");
        check(publisher.shouldPublish(3,26,1.5,false,6500),"media session heartbeat");
        check(RuntimeAccess.beginOpen()&&!RuntimeAccess.beginMutation(false),"pending open excludes mutation");
        RuntimeAccess.endOpen();check(RuntimeAccess.beginMutation(false)&&!RuntimeAccess.beginOpen(),"mutation excludes pending open");
        RuntimeAccess.endMutation();check(!RuntimeAccess.beginMutation(true)&&RuntimeAccess.beginOpen(),"active media forbids mutation");
        RuntimeAccess.endOpen();
        System.out.println("PASS canonical video, explicit open/resume/restart, history search, shared title flights, playback rate/heartbeat, runtime gate");
    }
}
