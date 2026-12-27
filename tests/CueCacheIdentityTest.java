package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.history_storage.CacheOptions;
import io.nmd29.wvttsbridge.narration.CueContext;
import org.json.*;
import java.util.*;
public final class CueCacheIdentityTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static TrackInfo info(String cid,String title,String track)throws Exception{
        return new TrackInfo(new JSONObject().put("bvid","BV1234567890").put("aid","123").put("cid",cid).put("part",1).put("duration",60).put("expected",60).put("title",title).put("track",track).put("method","native").put("verification","native"),"/video/BV1234567890/?p=1");
    }
    public static void main(String[] args)throws Exception{
        String route="/video/BV1234567890/?p=1";
        TrackInfo a=info("456","Old title","ai-zh"),b=info("456","New title","zh-CN"),other=info("457","Old title","ai-zh");
        String g=CueContext.group(route,"zh",a);
        check(g.equals(CueContext.group(route,"zh",b)),"title/label changes");
        check(!g.equals(CueContext.group(route,"zh",other)),"CID isolation");
        check(!g.equals(CueContext.group(route,"vi",a)),"language isolation");
        String[] old=CueContext.keys(new String[]{"你好","谢谢","再见"},new double[]{1,5,9});
        String[] now=CueContext.keys(new String[]{"你好","新的一句","谢谢","再见"},new double[]{1.01,3,5.02,9});
        check(old[0].equals(now[0])&&old[1].equals(now[2])&&old[2].equals(now[3]),"insertion/rounding");
        check(!old[0].equals(CueContext.keys(new String[]{"不同"},new double[]{1})[0]),"changed text");
        check(!old[0].equals(CueContext.keys(new String[]{"你好"},new double[]{2})[0]),"repeated dialogue at different times");
        CueContext ctx=CueContext.from("track","title",1,2,new String[]{"a","b","c"},new String[3],false,new double[]{1,2,3},new double[]{2,3,4}).withKeys(g,old,2).withFollowing("new");
        check(ctx.group.equals(g)&&Arrays.equals(ctx.keys,new String[]{old[1],old[2]}),"bounded context retains cache keys");
        check(CacheOptions.size(260).equals("260 B")&&CacheOptions.size(1500).contains("KiB")&&CacheOptions.size(1048576).contains("MiB"),"nonzero small stats");
        System.out.println("PASS stable cache scope, changed track/insert, cue anchor, profile context key and small stats formatting");
    }
}
