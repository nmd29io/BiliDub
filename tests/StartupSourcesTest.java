package io.nmd29.wvttsbridge;
import org.json.*;
import java.util.*;
final class StartupSourcesTest {
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static StreamQuality q(int n,String v,String backup,String... audio)throws Exception{
        return new StreamQuality(new JSONObject().put("qn",n).put("video",v).put("audio",audio[0]).put("videoUrls",new JSONArray().put(backup)).put("audioUrls",new JSONArray(Arrays.asList(audio))));
    }
    public static void main(String[] args)throws Exception{
        String base="https://test.bilivideo.com/",hi=base+"hi",backup=base+"backup",low=base+"low",a=base+"192",b=base+"128",c=base+"64";
        StreamQuality h=q(80,hi,backup,a,b,c), l=q(64,low,base+"low2",a,b,c);
        List<StreamQuality> all=Arrays.asList(h,l);
        Set<String> vfail=new HashSet<>(),afail=new HashSet<>();
        check(StartupSources.choose(h,all,false,vfail,afail).video.equals(hi),"initial video unchanged");
        afail.add(a);StreamQuality second=StartupSources.choose(h,all,false,vfail,afail);
        check(second.video.equals(hi)&&second.audio.equals(b),"audio failure changes bitrate, not video");
        afail.add(b);check(StartupSources.choose(second,all,false,vfail,afail).audio.equals(c),"third audio bitrate");
        vfail.add(hi);check(StartupSources.choose(h,all,false,vfail,afail).video.equals(backup),"video failure keeps viable audio");
        vfail.add(backup);check(StartupSources.choose(h,all,false,vfail,afail)==null,"same quality exhausted");
        check(StartupSources.choose(h,all,true,vfail,afail).video.equals(low),"lower quality only when explicitly allowed");
        afail.add(c);check(StartupSources.choose(h,all,true,vfail,afail)==null,"all audio exhausted");
        System.out.println("PASS direct primary, different audio bitrates, video alternatives and bounded fallback without HTTP probes");
    }
}
