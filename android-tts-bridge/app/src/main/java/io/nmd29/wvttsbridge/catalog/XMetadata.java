package io.nmd29.wvttsbridge.catalog;

import org.json.*;
import java.io.IOException;
import java.net.URI;
import java.util.*;

/** Validated public X player metadata and lightweight timeline preview. */
public final class XMetadata {
    public static String cdn(String raw)throws Exception{
        URI u=new URI(raw);
        if(raw.length()>8192||!"https".equalsIgnoreCase(u.getScheme())||!"video.twimg.com".equalsIgnoreCase(u.getHost())||u.getUserInfo()!=null||u.getFragment()!=null||(u.getPort()!=-1&&u.getPort()!=443))throw new IllegalArgumentException("Unsupported X CDN");
        return raw;
    }
    static String mp4(String raw)throws Exception{
        String url=cdn(raw);
        if(!new URI(url).getPath().toLowerCase(Locale.ROOT).endsWith(".mp4"))throw new IllegalArgumentException("Unsupported X MP4");
        return url;
    }
    /** Select only validated MP4 variants. Prefer known positive rates for data saving; unknown rates are fallback only. */
    static String selectMp4(JSONArray variants,boolean low){
        String best="";long rate=-1;
        if(variants!=null)for(int i=0;i<Math.min(variants.length(),64);i++){
            JSONObject variant=variants.optJSONObject(i);
            if(variant==null||!"video/mp4".equals(variant.optString("content_type")))continue;
            try{
                String url=mp4(variant.getString("url"));long b=variant.optLong("bitrate",0);
                if(best.isEmpty()||(!low&&b>rate)||(low&&b>0&&(rate<=0||b<rate))){best=url;rate=b;}
            }catch(Exception ignored){}
        }
        return best;
    }
    /** Public thumbnail only; never forward the X session to the image CDN. */
    public static String cover(String raw){
        try{
            URI u=new URI(raw);
            if(raw.length()>2048||!"https".equalsIgnoreCase(u.getScheme())||!"pbs.twimg.com".equalsIgnoreCase(u.getHost())||u.getUserInfo()!=null||u.getFragment()!=null||(u.getPort()!=-1&&u.getPort()!=443))return "";
            String path=u.getPath();
            if(path==null||!path.matches("/(?:media|ext_tw_video_thumb|amplify_video_thumb|tweet_video_thumb|profile_images)/[A-Za-z0-9_./-]+")||path.contains(".."))return "";
            return raw;
        }catch(Exception e){return "";}
    }
    public static String bounded(String raw,int max){String s=raw.replaceAll("\\s+"," ").trim();return s.substring(0,Math.min(max,s.length()));}
    public static JSONObject result(String id,int part,double duration,String title,String author,String url,int width,int height)throws Exception{
        if(!Double.isFinite(duration)||duration<=0||duration>86400)throw new IOException("X · thiếu thời lượng video");
        if(url.isEmpty())throw new IOException("X · không có luồng MP4 công khai");
        title=bounded(title,250);
        JSONObject meta=new JSONObject().put("platform","x").put("statusId",id).put("part",part).put("duration",duration).put("expected",duration)
            .put("title",title.isEmpty()?"Video X":title).put("author",bounded(author,100)).put("portraitVideo",width>0&&height>width)
            .put("track","").put("method","none").put("verification","none");
        return new JSONObject().put("route","/x/status/"+id+"/video/"+part).put("source","none").put("metadata",meta)
            .put("cues",new JSONArray()).put("media",new JSONObject().put("video",mp4(url)).put("qn",0)).put("subtitlePending",false);
    }
    /** X snowflake timestamp in epoch seconds, independent of thumbnail availability. */
    public static long published(String id){
        if(id==null||!id.matches("[1-9][0-9]{0,19}"))return 0;
        try{long value=Long.parseUnsignedLong(id);return ((value>>>22)+1288834974657L)/1000;}catch(NumberFormatException e){return 0;}
    }
    private static final java.util.regex.Pattern VIDEO_URL=java.util.regex.Pattern.compile("https://x\\.com/i/status/([1-9][0-9]{0,19})/video/[1-9][0-9]?");
    static boolean videoUrl(String url){return url!=null&&VIDEO_URL.matcher(url).matches();}
    public static long publishedUrl(String url){
        if(url==null)return 0;
        java.util.regex.Matcher m=VIDEO_URL.matcher(url);
        return m.matches()?published(m.group(1)):0;
    }
    public static final class Entry {
        public final String url,title,author,cover,authorHandle,avatar;public final double duration;public final long views;
        public Entry(String id,int part,JSONObject metadata)throws Exception{
            url="https://x.com/i/status/"+id+"/video/"+part;title=metadata.getString("title");author=metadata.getString("author");duration=metadata.getDouble("duration");cover=XMetadata.cover(metadata.optString("cover"));authorHandle=metadata.optString("xHandle");avatar=XMetadata.cover(metadata.optString("xAvatar"));views=Math.max(-1,metadata.optLong("views",-1));
        }
        public String label(){long seconds=(long)duration;return title+"\n"+author+" · "+(seconds<3600?String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60):String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60));}
    }
}
