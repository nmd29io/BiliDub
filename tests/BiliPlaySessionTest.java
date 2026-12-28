package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.playback.StreamQuality;
import java.util.*;
import java.io.IOException;
import okhttp3.HttpUrl;
import org.json.*;

class BiliPlaySessionTest {
    static void ok(boolean b,String label){if(!b)throw new AssertionError(label);}
    static final String COOKIE="SESSDATA=fixture-only";
    static final HttpUrl VIDEO=HttpUrl.parse("https://api.bilibili.com/x/player/wbi/playurl?bvid=BV1jVC4zhESw&cid=123&qn=127&fnval=16&fourk=1");
    static JSONObject nav(boolean login)throws Exception{
        return new JSONObject("{code:"+(login?0:-101)+",data:{isLogin:"+login+",vipStatus:0,wbi_img:{img_url:'https://i0.hdslb.com/bfs/wbi/7cd084941338484aae1ad9425b84077c.png',sub_url:'https://i0.hdslb.com/bfs/wbi/4932caff0ff746eab6f01bf08b70ac45.png'}}}");
    }
    static JSONObject streams(boolean pgc)throws Exception{
        return new JSONObject("{code:0,"+(pgc?"result":"data")+":{quality:80,dash:{video:[{id:80},{id:64},{id:32},{id:16}]}}}");
    }
    public static void main(String[] args)throws Exception{
        List<String> logs=new ArrayList<>();int[] navs={0},plays={0};
        BiliPlaySession valid=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            ok(c.equals(COOKIE),"same cookie nav and video");
            if(u.equals(BiliLogin.NAV)){navs[0]++;return nav(true);}
            plays[0]++;ok(u.encodedPath().equals("/x/player/wbi/playurl"),"signed endpoint");
            ok(u.queryParameter("w_rid").matches("[a-f0-9]{32}"),"signature");
            ok(u.queryParameter("qn").equals("80")&&u.queryParameter("fourk").equals("1")&&u.queryParameter("platform")==null,"request HD");
            ok(ref.equals(BiliPlaySession.REFERER),"homepage referer");
            ok(u.queryParameter("fnval").equals("4048")&&u.queryParameter("web_location").equals("1315873")&&u.queryParameter("dm_img_str")!=null,"web request shape");
            return streams(false);
        },logs::add);
        ok(valid.get(VIDEO,4096).getJSONObject("data").getJSONObject("dash").getJSONArray("video").length()==4,"HD retained");
        BiliPlaySession mp4=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            if(u.equals(BiliLogin.NAV))return nav(true);
            ok("1".equals(u.queryParameter("fnval"))&&u.queryParameter("w_rid")!=null,"signed MP4 request survives web defaults");
            return streams(false);
        },logs::add);
        mp4.get(VIDEO.newBuilder().setQueryParameter("fnval","1").build(),4096);
        valid.get(VIDEO,4096);ok(navs[0]==1&&plays[0]==2,"one nav per resolution");
        for(String saved:new String[]{"",COOKIE}){
            BiliPlaySession guest=new BiliPlaySession(saved,(u,max,c,ref)->{
                if(u.equals(BiliLogin.NAV)){ok(c.equals(saved),"check provided session");return nav(false);}
                ok(c.isEmpty(),"no expired credential on playurl");
                ok(u.queryParameter("qn").equals("32")&&u.queryParameter("fourk").equals("1"),"guest SD");
                return streams(false);
            },logs::add);
            JSONArray videos=guest.get(VIDEO,4096).getJSONObject("data").getJSONObject("dash").getJSONArray("video");
            ok(videos.length()==2&&videos.getJSONObject(0).getInt("id")==32,"no inaccessible guest HD");
        }
        for(int requested:new int[]{16,32,64,80,116}){
            for(boolean login:new boolean[]{false,true}){
                int expected=Math.min(requested,login?80:32);
                BiliPlaySession exact=new BiliPlaySession(login?COOKIE:"",(u,max,c,ref)->{
                    if(u.equals(BiliLogin.NAV))return nav(login);
                    ok(u.queryParameter("qn").equals(Integer.toString(expected)),"requested quality capped only by account");
                    ok(u.queryParameter("fourk").equals("1"),"web request format flag (rights remain capped)");
                    return streams(false);
                },logs::add);
                exact.get(VIDEO.newBuilder().setQueryParameter("qn",Integer.toString(requested)).build(),4096);
            }
        }
        BiliPlaySession vip=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            if(u.equals(BiliLogin.NAV)){JSONObject n=nav(true);n.getJSONObject("data").put("vipStatus",1);return n;}
            ok(u.queryParameter("qn").equals("127")&&u.queryParameter("fourk").equals("1"),"verified VIP auto maximum");
            return streams(false);
        },logs::add);
        vip.get(VIDEO.newBuilder().setQueryParameter("qn",Integer.toString(StreamQuality.requestQn(StreamQuality.AUTO))).build(),4096);
        BiliPlaySession filtered=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            if(u.equals(BiliLogin.NAV))return nav(true);
            JSONObject result=streams(false),d=result.getJSONObject("data");
            d.put("accept_quality",new JSONArray().put(80).put(64).put(16));
            d.put("support_formats",new JSONArray().put(new JSONObject().put("quality",64).put("need_vip",true)));
            return result;
        },logs::add);
        JSONArray allowed=filtered.get(VIDEO,4096).getJSONObject("data").getJSONObject("dash").getJSONArray("video");
        ok(allowed.length()==2&&allowed.getJSONObject(0).getInt("id")==80&&allowed.getJSONObject(1).getInt("id")==16,"intersect actual DASH, advertised formats and entitlement");
        BiliPlaySession exactRecovery=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            if(u.equals(BiliLogin.NAV))return nav(true);
            ok(COOKIE.equals(c)&&"80".equals(u.queryParameter("qn")),"recovery retains authenticated quality cap");
            ok("123".equals(u.queryParameter("cid"))&&"456".equals(u.queryParameter("avid")),"recovery exact identity");
            ok(u.queryParameter("gaia_source")==null&&u.queryParameter("isGaiaAvoided")==null,"normal WBI profile, not preload");
            ok(u.queryParameter("w_rid").matches("[a-f0-9]{32}"),"recovery signed");
            return streams(false);
        },logs::add);
        exactRecovery.get(VIDEO.newBuilder().addQueryParameter("avid","456").build(),4096);
        BiliPlaySession bad=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            ok(u.equals(BiliLogin.NAV),"not silently downgraded on connection error");throw new IOException("fixture");
        },logs::add);
        try{bad.get(VIDEO,4096);throw new AssertionError("expected error");}catch(IOException expected){}
        BiliPlaySession pgc=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            ok(c.equals(COOKIE),"PGC authenticated");if(u.equals(BiliLogin.NAV))return nav(true);
            ok(u.encodedPath().equals("/pgc/player/web/playurl")&&ref.equals(BiliPlaySession.REFERER),"PGC path and referer");
            return streams(true);
        },logs::add);
        pgc.get(HttpUrl.parse("https://api.bilibili.com/pgc/player/web/playurl?ep_id=123&qn=80"),4096);
        BiliPlaySession denied=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            if(u.equals(BiliLogin.NAV))return nav(true);
            ok(u.encodedPath().equals("/x/player/wbi/playurl"),"no legacy fallback on denied login");
            return new JSONObject("{code:-101}");
        },logs::add);
        try{denied.get(VIDEO,4096);throw new AssertionError("expected re-login");}catch(IOException expected){}
        for(String line:logs)ok(!line.contains(COOKIE)&&!line.contains("w_rid")&&!line.contains("https://"),"secret-free log");
        String device=BiliCookie.guest("guest3","guest4",123);
        ok(BiliCookie.hasDevice(device)&&!device.contains("SESSDATA"),"guest identity only");
        ok(BiliCookie.withDevice(COOKIE+"; buvid3=account3",device).contains("buvid3=account3"),"account identity precedence");
        ok(!BiliCookie.withDevice("",device).contains("SESSDATA"),"no login secret in guest");
        System.out.println("PASS verified session WBI HD, canonical referrer, expired/guest SD, PGC, network failure, safe diagnostics");
    }
}
