package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.playback.VideoId;
import org.json.*;
final class StreamHistoryTest{
    static void check(boolean v,String label){if(!v)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        long now=1700000000000L;String url="https://www.bilibili.com/video/BV1hLUhzVEgE/";
        check(StreamCache.expiry("https://a.bilivideo.com/x?deadline=1700000060",now)==now+30000,"known expiry");
        check(StreamCache.expiry("https://a.bilivideo.com/x",now)==now+StreamCache.TTL,"bounded unknown expiry");
        JSONObject meta=new JSONObject().put("bvid","BV1hLUhzVEgE").put("aid","100").put("cid","200").put("part",1).put("duration",90).put("expected",90).put("title","中文").put("track","").put("method","none").put("verification","none");
        JSONObject media=new JSONObject().put("video","https://a.bilivideo.com/x").put("audio","");
        JSONObject body=new JSONObject().put("route","/video/BV1hLUhzVEgE/?p=1").put("metadata",meta).put("media",media);
        long epoch=StreamCache.epoch();StreamCache.put("a",url,body,now,epoch);
        check(StreamCache.get("a",url,now+1)!=null,"cached stream");
        check(StreamCache.get("b",url,now+1)==null,"account isolation");
        check(StreamCache.get("a",url+"?p=2",now+1)==null,"part isolation");
        StreamCache.invalidate("a",VideoId.parse(url));check(StreamCache.get("a",url,now+1)==null,"error invalidation");
        StreamCache.put("a",url,body,now,epoch);check(StreamCache.get("a",url,now+1)==null,"inflight write invalidation");
        StreamCache.put("a",url,body,now,StreamCache.epoch());check(StreamCache.get("a",url,now+StreamCache.TTL)==null,"expiry");
        JSONObject history=new JSONObject().put("title","中文").put("view_at",now/1000).put("duration",90).put("progress",21).put("history",new JSONObject().put("business","archive").put("bvid","BV1hLUhzVEgE").put("page",2).put("oid",100).put("cid",200));
        WatchEntry e=BiliHistoryApi.parse(history);check(e!=null&&e.videoId.part==2&&e.position==21&&e.at==now,"history cursor parse");
        check(BiliHistoryApi.parse(history.put("progress",-1)).position==90,"completed marker");
        check("token".equals(BiliHistoryApi.cookieValue("SESSDATA=xxx; bili_jct=token","bili_jct")),"csrf cookie parse");
        System.out.println("PASS stream TTL, account/part isolation, error invalidation, history progress/date/part and CSRF parsing");
    }
}
