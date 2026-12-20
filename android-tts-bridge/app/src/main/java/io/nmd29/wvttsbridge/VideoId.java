package io.nmd29.wvttsbridge;

import java.util.Objects;
import okhttp3.HttpUrl;

/** Stable watch identity, independent of tracking parameters, host and signed CDN URLs. */
final class VideoId {
    final String key;
    final int part;
    private VideoId(String key,int part){this.key=key;this.part=part;}
    static VideoId parse(String raw){
        try{
            HttpUrl u=BiliSource.shareUrl(raw);
            if(!BiliSource.videoHost(u))return null; // short links need actual resolution
            String path=u.encodedPath();
            if(path.matches("/(?:[a-z]{2}(?:-[A-Za-z]{2})?/)?bangumi/play/ep[1-9][0-9]{0,19}/?"))
                return new VideoId(path.replaceAll("^.*/(ep[0-9]+)/?$","$1"),1);
            BiliSource.Video v=BiliSource.video(u);return new VideoId(v.id,v.part);
        }catch(Exception e){return null;}
    }
    static VideoId fromRoute(String route){return parse("https://www.bilibili.com"+route);}
    String route(){return key.startsWith("ep")?"/bangumi/play/"+key:"/video/"+key+"/?p="+part;}
    String url(){return "https://www.bilibili.com"+route();}
    boolean matches(VideoId other,String aid){
        if(other==null||part!=other.part)return false;
        return equals(other)||key.startsWith("BV")&&other.key.equals("av"+aid);
    }
    @Override public boolean equals(Object o){return o instanceof VideoId&&key.equals(((VideoId)o).key)&&part==((VideoId)o).part;}
    @Override public int hashCode(){return Objects.hash(key,part);}
}
