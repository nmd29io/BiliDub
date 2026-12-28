package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.playback.StreamQuality;

import java.io.IOException;
import java.util.function.Consumer;
import okhttp3.HttpUrl;
import org.json.*;

/** One playback-resolution session: validate the saved login before asking for HD. */
public final class BiliPlaySession {
    // Tested public web API session and media headers (PiliPlus profile).
    static final String API_UA="Dart/3.6 (dart:io)";
    public static final String PLAYBACK_UA="Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.2 Safari/605.1.15";
    public static final String REFERER="https://www.bilibili.com";
    public interface Transport { JSONObject get(HttpUrl url,int max,String cookie,String referer)throws Exception; }
    private final Transport transport;
    private final Consumer<String> log;
    private final String saved;
    private String cookie="", key="";
    private boolean checked, signedIn, vip;
    public BiliPlaySession(String saved,Transport transport,Consumer<String> log){
        this.saved=saved;this.transport=transport;this.log=log;
    }
    private void check()throws Exception{
        if(checked)return;
        JSONObject nav=transport.get(BiliLogin.NAV,1024*1024,saved,REFERER);
        if(!saved.isEmpty()){
            BiliLogin.Account account=BiliLogin.account(nav);
            signedIn=account.valid;vip=signedIn&&account.vip;
            if(signedIn)cookie=saved;
            log.accept(signedIn?"Bilibili · phiên hợp lệ · "+(account.vip?"VIP":"tài khoản thường"):"Bilibili · phiên hết hạn · đăng nhập lại để xem HD");
        }else log.accept("Bilibili · chưa đăng nhập · phát khách");
        // Even guest nav may provide the public WBI keys.
        try{key=BiliWbi.key(nav);}catch(Exception e){
            key="";
        }
        checked=true;
    }
    String auth()throws Exception{check();return cookie;}
    String wbiKey(){return key;}
    private static String sample(int min,int max){
        java.util.concurrent.ThreadLocalRandom r=java.util.concurrent.ThreadLocalRandom.current();
        String alphabet="abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        byte[] bytes=new byte[r.nextInt(min,max+1)];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)alphabet.charAt(r.nextInt(alphabet.length()));
        return java.util.Base64.getEncoder().withoutPadding().encodeToString(bytes);
    }
    static HttpUrl.Builder webParams(HttpUrl.Builder b){
        return b.setQueryParameter("fnval","4048").setQueryParameter("fnver","0").setQueryParameter("fourk","1")
            .setQueryParameter("voice_balance","0").setQueryParameter("gaia_source","pre-load").setQueryParameter("isGaiaAvoided","true")
            .setQueryParameter("web_location","1315873").setQueryParameter("dm_img_list","[]")
            .setQueryParameter("dm_img_str",sample(16,64)).setQueryParameter("dm_cover_img_str",sample(32,128))
            .setQueryParameter("dm_img_inter","{\"ds\":[],\"wh\":[0,0,0],\"of\":[0,0,0]}");
    }
    static boolean isPlay(HttpUrl u){
        return BiliCookie.api(u)&&("/x/player/playurl".equals(u.encodedPath())||"/x/player/wbi/playurl".equals(u.encodedPath())||"/pgc/player/web/playurl".equals(u.encodedPath()));
    }
    public JSONObject get(HttpUrl input,int max)throws Exception{
        if(!isPlay(input))throw new IOException("API phát không hợp lệ");
        check();
        boolean pgc=input.encodedPath().startsWith("/pgc/");
        HttpUrl.Builder b=input.newBuilder();
        int requested=StreamQuality.requestQn(input.queryParameter("qn")==null?StreamQuality.AUTO:Integer.parseInt(input.queryParameter("qn")));
        int qn=Math.min(requested,!signedIn&&!pgc?32:vip?127:80);
        b.setQueryParameter("qn",Integer.toString(qn)).setQueryParameter("fourk",qn>=120?"1":"0");
        if(!pgc){
            webParams(b);
            if("1".equals(input.queryParameter("fnval")))b.setQueryParameter("fnval","1").setQueryParameter("fourk","0");
            // Exact-identity recovery uses the same signed WBI endpoint and rights,
            // but a normal playback query rather than the preload profile.
            if(input.queryParameter("avid")!=null&&input.queryParameter("bvid")!=null)
                b.removeAllQueryParameters("gaia_source").removeAllQueryParameters("isGaiaAvoided");
        }
        HttpUrl url=b.build();String ref=REFERER;
        if(!pgc&&!key.isEmpty())url=BiliWbi.sign(url,key,System.currentTimeMillis()/1000);
        else if(!pgc)throw new IOException("Bilibili · thiếu khóa WBI");
        log.accept("Bilibili · lấy luồng "+(pgc?"PGC":url.encodedPath().contains("/wbi/")?"WBI":"API khách")+" · "+(signedIn?"đã xác thực":"khách")+" · qn "+url.queryParameter("qn")+(pgc?"":" · web API"));
        JSONObject result=transport.get(url,max,cookie,ref);
        int code=result.optInt("code",-1);
        if(code==-101&&signedIn){
            checked=false;cookie="";key="";signedIn=false;
            throw new IOException("Bilibili · phiên không còn hiệu lực · đăng nhập lại");
        }
        JSONObject d=result.optJSONObject(pgc?"result":"data");
        if(code==0&&d!=null){
            limitVideo(d,!signedIn&&!pgc?32:vip?127:80,signedIn,vip);
            JSONArray videos=d.optJSONObject("dash")==null?null:d.optJSONObject("dash").optJSONArray("video");
            java.util.TreeSet<Integer> qualities=new java.util.TreeSet<>();
            if(videos!=null)for(int i=0;i<videos.length();i++){
                JSONObject v=videos.optJSONObject(i);if(v!=null)qualities.add(BiliSource.quality(v));
            }
            log.accept("Bilibili · API cấp qn "+d.optInt("quality",0)+(qualities.isEmpty()?"":" · DASH "+qualities));
        }else log.accept("Bilibili · API phát lỗi "+code);
        return result;
    }
    // Some guest DASH responses advertise inaccessible HD representations. Only
    // retain ordinary SD candidates, without rewriting any server-signed URL.
    static void limitGuest(JSONObject d)throws Exception{limitVideo(d,32,false,false);}
    private static boolean required(JSONObject f,String field){return f.optBoolean(field,false)||f.optInt(field,0)!=0;}
    private static void limitVideo(JSONObject d,int cap,boolean signedIn,boolean vip)throws Exception{
        JSONObject dash=d.optJSONObject("dash");
        if(dash==null)return;
        JSONArray src=dash.optJSONArray("video");
        if(src==null)return;
        // accept_quality is advertised availability, not authorization by itself.
        // Intersect it with actual DASH video IDs and explicit rights flags if present.
        java.util.Set<Integer> advertised=new java.util.HashSet<>(),restricted=new java.util.HashSet<>();
        JSONArray accepted=d.optJSONArray("accept_quality"),formats=d.optJSONArray("support_formats");
        if(accepted!=null)for(int i=0;i<accepted.length();i++){int q=accepted.optInt(i,0);if(q>0&&q<=127)advertised.add(q);}
        if(formats!=null)for(int i=0;i<formats.length();i++){
            JSONObject format=formats.optJSONObject(i);if(format==null)continue;
            int q=format.optInt("quality",0);
            if((!vip&&required(format,"need_vip"))||(!signedIn&&required(format,"need_login")))restricted.add(q);
        }
        JSONArray dst=new JSONArray();
        for(int i=0;i<src.length();i++){
            JSONObject v=src.optJSONObject(i);if(v==null)continue;
            int q=BiliSource.quality(v);
            if(q>0&&q<=cap&&!restricted.contains(q)&&(advertised.isEmpty()||advertised.contains(q)))dst.put(v);
        }
        if(dst.length()==0)throw new IOException("Bilibili · không có luồng trong quyền chất lượng hiện tại");
        dash.put("video",dst);
    }
}
