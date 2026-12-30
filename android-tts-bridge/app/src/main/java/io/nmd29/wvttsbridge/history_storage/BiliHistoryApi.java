package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.catalog.BiliLogin;
import io.nmd29.wvttsbridge.infrastructure.NetworkCleanup;
import okhttp3.*;
import org.json.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Exact Bilibili history endpoints only; credentials are never attached to CDN URLs. */
final class BiliHistoryApi implements AutoCloseable {
    private static final OkHttpClient TRANSPORT=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(15,TimeUnit.SECONDS).build();
    private final OkHttpClient client=NetworkCleanup.scopedClient(TRANSPORT);
    private final String cookie;
    BiliHistoryApi(String cookie){this.cookie=cookie;}
    static String cookieValue(String raw,String key){for(String item:raw.split(";")){String t=item.trim();if(t.startsWith(key+"="))return t.substring(key.length()+1);}return "";}
    static final class Rejected extends IOException {
        final String status;
        Rejected(String status){super(status);this.status=status;}
    }
    private JSONObject request(String path,RequestBody body)throws Exception{
        if(cookie.isEmpty())throw new IOException("Chưa đăng nhập Bilibili");
        Request.Builder b=new Request.Builder().url("https://api.bilibili.com"+path).header("Cookie",cookie).header("User-Agent",BiliLogin.UA).header("Referer","https://www.bilibili.com/").header("Origin","https://www.bilibili.com");
        if(body!=null)b.post(body);
        try(Response r=client.newCall(b.build()).execute()){
            ResponseBody rb=r.body();if(!r.isSuccessful()||rb==null||rb.source().request(2*1024*1024+1))throw new Rejected("HTTP "+r.code());
            JSONObject j=new JSONObject(rb.string());if(j.optInt("code",-1)!=0)throw new Rejected("API "+j.optInt("code",-1));return j;
        }
    }
    static WatchEntry parse(JSONObject j){
        try{
            JSONObject h=j.getJSONObject("history");String kind=h.optString("business"),url="";
            if("archive".equals(kind)){String b=h.optString("bvid");if(!b.matches("BV[0-9A-Za-z]{10}"))return null;url="https://www.bilibili.com/video/"+b+"/?p="+Math.max(1,h.optInt("page",1));}
            else if("pgc".equals(kind)&&h.optLong("epid")>0)url="https://www.bilibili.com/bangumi/play/ep"+h.optLong("epid");else return null;
            long at=j.optLong("view_at",0)*1000L;double duration=j.optDouble("duration",0),pos=j.optDouble("progress",0);
            if(pos<0)pos=duration;
            if(at<=0||duration<=0)return null;
            return new WatchEntry(url,j.optString("title"),duration,pos,at,j.optString("cover"),"archive".equals(kind)?h.optString("oid"):"",h.optString("cid"));
        }catch(Exception e){return null;}
    }
    List<WatchEntry> recent()throws Exception{
        JSONArray arr=request("/x/web-interface/history/cursor?ps=30",null).getJSONObject("data").getJSONArray("list");
        List<WatchEntry> out=new ArrayList<>();for(int i=0;i<arr.length();i++){JSONObject j=arr.optJSONObject(i);if(j!=null){WatchEntry e=parse(j);if(e!=null)out.add(e);}}return out;
    }
    void report(WatchEntry e,String bvid)throws Exception{
        String csrf=cookieValue(cookie,"bili_jct");if(csrf.isEmpty())throw new Rejected("Thiếu CSRF");
        if(e.cid.isEmpty()||e.position<1)throw new Rejected("Thiếu CID hoặc tiến độ");
        // PiliPlus web heartbeat for ordinary videos; retain existing report for other media.
        if(e.videoId!=null&&!e.videoId.key.startsWith("ep")&&bvid.matches("BV[0-9A-Za-z]{10}")){
            request("/x/click-interface/web/heartbeat",new FormBody.Builder()
                .add("bvid",bvid).add("cid",e.cid).add("type","3")
                .add("played_time",String.valueOf((long)e.position)).add("csrf",csrf).build());
        }else{
            if(e.aid.isEmpty())throw new Rejected("Thiếu AID");
            request("/x/v2/history/report",new FormBody.Builder().add("aid",e.aid).add("cid",e.cid).add("progress",String.valueOf((long)e.position)).add("csrf",csrf).add("platform","android").build());
        }
    }
    public void close(){NetworkCleanup.closeRetainingPool(client,null);}
}
