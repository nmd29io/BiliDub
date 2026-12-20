package io.nmd29.wvttsbridge;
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
            ok(u.queryParameter("qn").equals("127")&&u.queryParameter("platform").equals("pc"),"request HD");
            ok(ref.equals("https://www.bilibili.com/video/BV1jVC4zhESw/"),"video referer");
            ok("json".equals(u.queryParameter("otype"))&&"".equals(u.queryParameter("type")),"web API shape");
            return streams(false);
        },logs::add);
        ok(valid.get(VIDEO,4096).getJSONObject("data").getJSONObject("dash").getJSONArray("video").length()==4,"HD retained");
        valid.get(VIDEO,4096);ok(navs[0]==1&&plays[0]==2,"one nav per resolution");
        for(String saved:new String[]{"",COOKIE}){
            BiliPlaySession guest=new BiliPlaySession(saved,(u,max,c,ref)->{
                if(u.equals(BiliLogin.NAV)){ok(c.equals(saved),"check provided session");return nav(false);}
                ok(c.isEmpty(),"no expired credential on playurl");
                ok(u.queryParameter("qn").equals("32")&&u.queryParameter("fourk").equals("0"),"guest SD");
                return streams(false);
            },logs::add);
            JSONArray videos=guest.get(VIDEO,4096).getJSONObject("data").getJSONObject("dash").getJSONArray("video");
            ok(videos.length()==2&&videos.getJSONObject(0).getInt("id")==32,"no inaccessible guest HD");
        }
        BiliPlaySession bad=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            ok(u.equals(BiliLogin.NAV),"not silently downgraded on connection error");throw new IOException("fixture");
        },logs::add);
        try{bad.get(VIDEO,4096);throw new AssertionError("expected error");}catch(IOException expected){}
        BiliPlaySession pgc=new BiliPlaySession(COOKIE,(u,max,c,ref)->{
            ok(c.equals(COOKIE),"PGC authenticated");if(u.equals(BiliLogin.NAV))return nav(true);
            ok(u.encodedPath().equals("/pgc/player/web/playurl")&&ref.endsWith("/ep123"),"PGC path and referer");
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
        System.out.println("PASS verified session WBI HD, canonical referrer, expired/guest SD, PGC, network failure, safe diagnostics");
    }
}
