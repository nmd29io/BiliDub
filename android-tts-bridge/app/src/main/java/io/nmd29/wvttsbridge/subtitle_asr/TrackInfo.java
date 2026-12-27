package io.nmd29.wvttsbridge.subtitle_asr;

import org.json.JSONObject;
import java.util.regex.*;
import java.util.Locale;

/** Evidence reported by the active browser and checked against the received timeline. */
public final class TrackInfo {
    public final String title,bvid,aid,cid,track,verification,method;
    public volatile double duration;
    public final int part;
    public TrackInfo(JSONObject j,String route)throws Exception{
        if("web".equals(j.optString("platform"))){
            bvid=aid="";cid=j.getString("webRevision");if(!cid.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid web revision");part=j.getInt("part");duration=j.getDouble("duration");title=bounded(j.getString("title"),250);
            track=j.getString("track");method=j.getString("method");verification=j.getString("verification");
            if(!route.matches("/web/[a-f0-9]{64}")||part!=1||!Double.isFinite(duration)||duration<0||duration>86400||j.getDouble("expected")!=duration||!method.equals("none")||!verification.equals("none")||!track.isEmpty())throw new IllegalArgumentException("Invalid web media");
            return;
        }
        if("x".equals(j.optString("platform"))){
            bvid=aid=cid="";part=j.getInt("part");duration=j.getDouble("duration");
            double expected=j.getDouble("expected");
            title=bounded(j.getString("title"),250);track=j.getString("track");method=j.getString("method");verification=j.getString("verification");
            String status=j.getString("statusId");
            if(!status.matches("[1-9][0-9]{0,19}")||part<1||part>4||!route.equals("/x/status/"+status+"/video/"+part)||!Double.isFinite(duration)||duration<=0||duration>86400||!Double.isFinite(expected)||expected<=0||Math.abs(duration-expected)>3||!method.equals("none")||!verification.equals("none")||!track.isEmpty())throw new IllegalArgumentException("Invalid X media");
            return;
        }
        bvid=j.getString("bvid");aid=j.getString("aid");cid=j.getString("cid");
        part=j.getInt("part");duration=j.getDouble("duration");
        double expected=j.getDouble("expected");
        title=bounded(j.getString("title"),250);track=bounded(j.getString("track"),100);
        method=j.getString("method");verification=j.getString("verification");
        String ep=j.optString("ep","");
        boolean validRoute=ep.isEmpty()?route.matches("/video/"+bvid+"/?\\?p="+part):ep.matches("[1-9][0-9]{0,19}")&&part==1&&route.equals("/bangumi/play/ep"+ep);
        if(!bvid.matches("BV[0-9A-Za-z]{10}")||!aid.matches("[0-9]{1,20}")||!cid.matches("[0-9]{1,20}")||
            part<1||!validRoute||!Double.isFinite(duration)||duration<=0||
            !Double.isFinite(expected)||expected<=0||Math.abs(duration-expected)>3)
            throw new IllegalArgumentException("Video ID / timeline mismatch");
        if(method.equals("none")){
            if(!verification.equals("none")||!track.isEmpty())throw new IllegalArgumentException("Invalid empty track");
        }else if(method.equals("native")){
            if(!verification.equals("native"))throw new IllegalArgumentException("Invalid native track");
        }else if(method.equals("dm")||method.equals("wbi")||method.equals("player")){
            String path=bounded(j.getString("objectPath"),1000);
            Matcher m=Pattern.compile("/ai_subtitle/prod/([0-9]+)[a-fA-F0-9]{32}(?:\\.json)?$").matcher(path);
            boolean hasId=m.find();
            if(hasId&&!m.group(1).equals(aid+cid))throw new IllegalArgumentException("Wrong subtitle video ID");
            if(!verification.equals(hasId?"url":"query"))throw new IllegalArgumentException("Invalid track verification");
        }else throw new IllegalArgumentException("Unknown source");
    }
    public static String bounded(String value,int max){
        if(value.length()>max)throw new IllegalArgumentException("Source metadata too long");
        return value;
    }
    public String summary(String language,int count){
        if(method.equals("none"))return "Không có phụ đề · phát nguyên bản";
        String verdict=verification.equals("url")?"Khớp aid/cid trên URL · timeline hợp lệ":
            verification.equals("native")?"Track của player · timeline hợp lệ":
            "Khớp truy vấn CID · timeline hợp lệ (chưa xác minh URL)";
        return "Đã có phụ đề · "+count+" cue · "+language+" / "+track+"\n"+
            title+"\n"+bvid+" · P"+part+" · CID "+cid+" · "+String.format(Locale.ROOT,"%.1fs",duration)+"\n"+verdict;
    }
}

