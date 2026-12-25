package io.nmd29.wvttsbridge;

import org.json.*;
import java.io.IOException;
import java.net.URI;
import java.util.*;

/** Validated public FxEmbed v2 response. No credentials, redirects or external media. */
final class XMetadata {
    static String cdn(String raw)throws Exception{
        URI u=new URI(raw);
        if(raw.length()>8192||!"https".equalsIgnoreCase(u.getScheme())||!"video.twimg.com".equalsIgnoreCase(u.getHost())||u.getUserInfo()!=null||u.getFragment()!=null||(u.getPort()!=-1&&u.getPort()!=443))throw new IllegalArgumentException("Unsupported X CDN");
        return raw;
    }
    static String mp4(String raw)throws Exception{
        String url=cdn(raw);
        if(!new URI(url).getPath().toLowerCase(Locale.ROOT).endsWith(".mp4"))throw new IllegalArgumentException("Unsupported X MP4");
        return url;
    }
    static String bounded(String raw,int max){String s=raw.replaceAll("\\s+"," ").trim();return s.substring(0,Math.min(max,s.length()));}
    static JSONObject fx(JSONObject response,String id,int part)throws Exception{
        if(response.optInt("code")!=200)throw new IOException("FxEmbed · không có bài công khai");
        JSONObject post=response.optJSONObject("status");
        if(post==null||!id.equals(post.optString("id"))||!"status".equals(post.optString("type")))throw new IOException("FxEmbed · ID không khớp hoặc bài không công khai");
        return video(post,id,part);
    }
    private static JSONObject video(JSONObject post,String id,int part)throws Exception{
        if(!id.matches("[1-9][0-9]{0,19}")||part<1||part>4)throw new IOException("X · video không hợp lệ");
        JSONObject author=post.optJSONObject("author");
        if(author!=null&&author.optBoolean("protected"))throw new IOException("X · bài không công khai");
        JSONObject media=post.optJSONObject("media");
        JSONArray videos=media==null?null:media.optJSONArray("videos");
        JSONObject v=null;int ordinal=0;
        if(videos!=null)for(int i=0;i<Math.min(videos.length(),16);i++){JSONObject item=videos.optJSONObject(i);if(item!=null&&"video".equals(item.optString("type"))&&++ordinal==part){v=item;break;}}
        if(v==null)throw new IOException("X · không có video công khai");
        double duration=v.optDouble("duration",0);
        String best="";long bitrate=-1;
        JSONArray formats=v.optJSONArray("formats");
        if(formats!=null)for(int i=0;i<Math.min(formats.length(),64);i++){
            JSONObject f=formats.optJSONObject(i);
            if(f==null||!"mp4".equals(f.optString("container")))continue;
            // Prefer AVC MP4 for native audio extraction; don't request third-party transcoding.
            String codec=f.optString("codec");if(!codec.isEmpty()&&!"h264".equals(codec))continue;
            try{String url=mp4(f.getString("url"));long b=f.optLong("bitrate",0);if(b>bitrate){best=url;bitrate=b;}}catch(Exception ignored){}
        }
        if(best.isEmpty())try{best=mp4(v.getString("url"));}catch(Exception ignored){}
        return result(id,part,duration,post.optString("text"),author==null?"X":author.optString("name","X"),best,v.optInt("width"),v.optInt("height"));
    }
    static JSONObject result(String id,int part,double duration,String title,String author,String url,int width,int height)throws Exception{
        if(!Double.isFinite(duration)||duration<=0||duration>86400)throw new IOException("X · thiếu thời lượng video");
        if(url.isEmpty())throw new IOException("X · không có luồng MP4 công khai");
        title=bounded(title,250);
        JSONObject meta=new JSONObject().put("platform","x").put("statusId",id).put("part",part).put("duration",duration).put("expected",duration)
            .put("title",title.isEmpty()?"Video X":title).put("author",bounded(author,100)).put("portraitVideo",width>0&&height>width)
            .put("track","").put("method","none").put("verification","none");
        return new JSONObject().put("route","/x/status/"+id+"/video/"+part).put("source","none").put("metadata",meta)
            .put("cues",new JSONArray()).put("media",new JSONObject().put("video",mp4(url)).put("qn",0)).put("subtitlePending",false);
    }
    static final class Entry {
        final String url,title,author;final double duration;
        Entry(String id,int part,JSONObject metadata)throws Exception{
            url="https://x.com/i/status/"+id+"/video/"+part;title=metadata.getString("title");author=metadata.getString("author");duration=metadata.getDouble("duration");
        }
        String label(){long seconds=(long)duration;return title+"\n"+author+" · "+String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
    }
    static final class Page {
        final List<Entry> entries;final String cursor;
        Page(List<Entry> e,String c){entries=e;cursor=c;}
    }
    static Page profile(JSONObject response)throws Exception{
        if(response.optInt("code")!=200)throw new IOException("FxEmbed · feed không khả dụng");
        JSONArray rows=response.optJSONArray("results");
        List<Entry> entries=new ArrayList<>();
        if(rows!=null)for(int i=0;i<Math.min(rows.length(),100);i++){
            JSONObject post=rows.optJSONObject(i);
            if(post==null||!"status".equals(post.optString("type")))continue;
            String id=post.optString("id");
            for(int part=1;part<=4;part++)try{entries.add(new Entry(id,part,video(post,id,part).getJSONObject("metadata")));}catch(Exception ignored){}
        }
        JSONObject cursor=response.optJSONObject("cursor");String next=cursor==null?"":cursor.optString("bottom","");
        if("null".equals(next)||next.length()>2048)next="";
        return new Page(entries,next);
    }
}
