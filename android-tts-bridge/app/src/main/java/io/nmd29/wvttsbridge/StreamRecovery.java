package io.nmd29.wvttsbridge;
import java.util.*;

/** Per-recovery episode budget and failed URL tracking. No HTTP requests here. */
final class StreamRecovery {
    static final int MAX_ATTEMPTS=6;
    static final long MAX_ELAPSED_MS=45000;
    final Set<String> video=new HashSet<>(),audio=new HashSet<>();
    private int attempts;
    private long started=-1;
    void reset(){video.clear();audio.clear();attempts=0;started=-1;}
    boolean allow(long now){return attempts<MAX_ATTEMPTS&&(started<0||now-started<MAX_ELAPSED_MS);}
    boolean expired(long now){return started>=0&&now-started>=MAX_ELAPSED_MS;}
    boolean record(StreamQuality failed,boolean audioOnly,long now){
        if(!allow(now))return false;
        if(started<0)started=now;
        attempts++;
        if(audioOnly&&!failed.audio.isEmpty())audio.add(failed.audio);else video.add(failed.video);
        return true;
    }
    int attempts(){return attempts;}
    boolean shouldRefreshVideo(int http,boolean dashRefreshed,boolean mp4Refreshed,long now){
        if(!allow(now)||(http!=401&&http!=403&&http!=404&&http!=410))return false;
        return !dashRefreshed?attempts>=2:!mp4Refreshed&&attempts>=4;
    }
    StreamQuality sameVideoAudio(StreamQuality q){
        for(String a:q.audioUrls)if(!a.equals(q.audio)&&!audio.contains(a))return q.withSources(q.video,a);
        return null;
    }
    StreamQuality next(StreamQuality q,List<StreamQuality> all,boolean lower){return StartupSources.choose(q,all,lower,video,audio);}
}
