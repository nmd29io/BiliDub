package io.nmd29.wvttsbridge;

import java.io.IOException;
import java.util.function.Consumer;
import okhttp3.HttpUrl;
import org.json.*;

/** One playback-resolution session: validate the saved login before asking for HD. */
final class BiliPlaySession {
    // One coherent web playback profile; account cookies remain scoped to the API host.
    static final String ORIGIN="https://www.bilibili.com";
    static final String WEB_UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    interface Transport { JSONObject get(HttpUrl url,int max,String cookie,String referer)throws Exception; }
    private final Transport transport;
    private final Consumer<String> log;
    private final String saved;
    private String cookie="", key="";
    private boolean checked, signedIn;
    BiliPlaySession(String saved,Transport transport,Consumer<String> log){
        this.saved=saved;this.transport=transport;this.log=log;
    }
    private void check()throws Exception{
        if(checked)return;
        JSONObject nav;
        try{nav=transport.get(BiliLogin.NAV,1024*1024,saved,"https://www.bilibili.com/");}
        catch(Exception e){
            if(!saved.isEmpty()||Thread.currentThread().isInterrupted())throw e;
            log.accept("Bilibili · không kiểm tra được nav · khách SD");
            checked=true;return;
        }
        if(!saved.isEmpty()){
            BiliLogin.Account account=BiliLogin.account(nav);
            signedIn=account.valid;
            if(signedIn)cookie=saved;
            log.accept(signedIn?"Bilibili · phiên hợp lệ · "+(account.vip?"VIP":"tài khoản thường"):"Bilibili · phiên hết hạn · đăng nhập lại để xem HD");
        }else log.accept("Bilibili · chưa đăng nhập · phát khách");
        // Even guest nav may provide the public WBI keys.
        try{key=BiliWbi.key(nav);}catch(Exception e){
            key="";
        }
        checked=true;
    }
    static boolean isPlay(HttpUrl u){
        return BiliCookie.api(u)&&("/x/player/playurl".equals(u.encodedPath())||"/x/player/wbi/playurl".equals(u.encodedPath())||"/pgc/player/web/playurl".equals(u.encodedPath()));
    }
    static String referer(HttpUrl u){
        String bv=u.queryParameter("bvid"),ep=u.queryParameter("ep_id");
        if(bv!=null&&bv.matches("BV[0-9A-Za-z]{10}"))return "https://www.bilibili.com/video/"+bv+"/";
        if(ep!=null&&ep.matches("[1-9][0-9]{0,19}"))return "https://www.bilibili.com/bangumi/play/ep"+ep;
        return "https://www.bilibili.com/";
    }
    JSONObject get(HttpUrl input,int max)throws Exception{
        if(!isPlay(input))throw new IOException("API phát không hợp lệ");
        check();
        boolean pgc=input.encodedPath().startsWith("/pgc/");
        HttpUrl.Builder b=input.newBuilder();
        if(!pgc)b.setQueryParameter("platform","pc").setQueryParameter("otype","json").setQueryParameter("type","");
        if(!signedIn&&!pgc)b.setQueryParameter("qn","32").setQueryParameter("fourk","0");
        HttpUrl url=b.build();String ref=referer(url);
        if(!pgc&&!key.isEmpty())url=BiliWbi.sign(url,key,System.currentTimeMillis()/1000);
        else if(!pgc)throw new IOException("Bilibili · thiếu khóa WBI");
        log.accept("Bilibili · lấy luồng "+(pgc?"PGC":url.encodedPath().contains("/wbi/")?"WBI":"API khách")+" · "+(signedIn?"đã xác thực":"khách")+" · qn "+url.queryParameter("qn")+(pgc?"":" · web PC"));
        JSONObject result=transport.get(url,max,cookie,ref);
        int code=result.optInt("code",-1);
        if(code==-101&&signedIn){
            checked=false;cookie="";key="";signedIn=false;
            throw new IOException("Bilibili · phiên không còn hiệu lực · đăng nhập lại");
        }
        JSONObject d=result.optJSONObject(pgc?"result":"data");
        if(code==0&&d!=null){
            if(!signedIn&&!pgc)limitGuest(d);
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
    static void limitGuest(JSONObject d)throws Exception{
        JSONObject dash=d.optJSONObject("dash");
        if(dash==null)return;
        JSONArray src=dash.optJSONArray("video");
        if(src==null)return;
        JSONArray dst=new JSONArray();
        for(int i=0;i<src.length();i++){
            JSONObject v=src.optJSONObject(i);if(v!=null&&BiliSource.quality(v)>0&&BiliSource.quality(v)<=32)dst.put(v);
        }
        if(dst.length()==0)throw new IOException("Bilibili · không có luồng SD cho khách · đăng nhập để xem HD");
        dash.put("video",dst);
    }
}
