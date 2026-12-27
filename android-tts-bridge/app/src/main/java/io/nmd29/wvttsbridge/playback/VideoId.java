package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.catalog.BiliSource;
import io.nmd29.wvttsbridge.catalog.WebStreamResolver;
import io.nmd29.wvttsbridge.catalog.XSource;

import java.util.Objects;
import okhttp3.HttpUrl;

/** Stable watch identity, independent of tracking parameters, host and signed CDN URLs. */
public final class VideoId {
    public final String key;
    public final int part;
    public final String webPage;
    private VideoId(String key,int part){this(key,part,"");}
    private VideoId(String key,int part,String page){this.key=key;this.part=part;webPage=page;}
    public static VideoId web(String page){String u=WebStreamResolver.clean(page);if(u.isEmpty()||!page.equals(u))throw new IllegalArgumentException("Invalid web page");return new VideoId("w"+WebStreamResolver.route(page).substring(5),1,page);}
    public boolean isWeb(){return !webPage.isEmpty();}
    public static VideoId parse(String raw){
        try{
            String[] x=XSource.identity(raw);if(x!=null)return new VideoId("x"+x[0],Integer.parseInt(x[1]));
            HttpUrl u=BiliSource.shareUrl(raw);
            if(!BiliSource.videoHost(u))return null; // short links need actual resolution
            String path=u.encodedPath();
            if(path.matches("/(?:[a-z]{2}(?:-[A-Za-z]{2})?/)?bangumi/play/ep[1-9][0-9]{0,19}/?"))
                return new VideoId(path.replaceAll("^.*/(ep[0-9]+)/?$","$1"),1);
            BiliSource.Video v=BiliSource.video(u);return new VideoId(v.id,v.part);
        }catch(Exception e){return null;}
    }
    public static VideoId fromRoute(String route){return route.matches("/x/status/[1-9][0-9]{0,19}/video/[1-4]")?parse("https://x.com/i"+route.substring(2)):parse("https://www.bilibili.com"+route);}
    public boolean isX(){return key.startsWith("x");}
    public String route(){if(isWeb())return "/web/"+key.substring(1);if(isX())return "/x/status/"+key.substring(1)+"/video/"+part;return key.startsWith("ep")?"/bangumi/play/"+key:"/video/"+key+"/?p="+part;}
    public String url(){return isWeb()?webPage:isX()?"https://x.com/i/status/"+key.substring(1)+"/video/"+part:"https://www.bilibili.com"+route();}
    public boolean matches(VideoId other,String aid){
        if(other==null||part!=other.part)return false;
        return equals(other)||key.startsWith("BV")&&other.key.equals("av"+aid);
    }
    @Override public boolean equals(Object o){return o instanceof VideoId&&key.equals(((VideoId)o).key)&&part==((VideoId)o).part;}
    @Override public int hashCode(){return Objects.hash(key,part);}
}
