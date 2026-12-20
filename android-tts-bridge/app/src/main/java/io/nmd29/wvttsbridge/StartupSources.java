package io.nmd29.wvttsbridge;
import java.util.*;

/** Pure URL selection from the authorized playurl response. No network requests. */
final class StartupSources {
    static String host(String url){try{return new java.net.URI(url).getHost();}catch(Exception e){return "CDN";}}
    static StreamQuality choose(StreamQuality preferred,List<StreamQuality> qualities,boolean lower,Set<String> failedVideo,Set<String> failedAudio){
        List<StreamQuality> list=new ArrayList<>();list.add(preferred);
        if(lower)for(StreamQuality q:qualities)if(q.qn<preferred.qn)list.add(q);
        for(StreamQuality q:list){
            String video=first(q.video,q.videoUrls,failedVideo);
            String audio=q.audioUrls.isEmpty()?"":first(q.audio,q.audioUrls,failedAudio);
            if(video!=null&&audio!=null)return q.withSources(video,audio);
        }
        return null;
    }
    private static String first(String current,List<String> urls,Set<String> failed){
        if(urls.contains(current)&&!failed.contains(current))return current;
        for(String u:urls)if(!failed.contains(u))return u;
        return null;
    }
}
