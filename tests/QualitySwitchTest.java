package io.nmd29.wvttsbridge;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.*;
import okhttp3.*;

class QualitySwitchTest {
    static void check(boolean b,String name){if(!b)throw new AssertionError(name);}
    static JSONObject v(String codec,String path,int q,long bw)throws Exception{
        return new JSONObject().put("id",q).put("height",q==80?1080:480).put("codecs",codec).put("bandwidth",bw)
            .put("baseUrl","https://v.bilivideo.com/"+path).put("backupUrl",new JSONArray().put("https://backup.bilivideo.com/"+path));
    }
    public static void main(String[] args)throws Exception{
        check(BiliSource.qualityParams(80,false).equals("&qn=80&fnver=0&fnval=16&fourk=0"),"explicit 1080p request");
        check(BiliSource.qualityParams(120,false).endsWith("fourk=1"),"4K opt-in");
        JSONObject media=new JSONObject().put("dash",new JSONObject()
            .put("video",new JSONArray().put(v("avc1.640028","avc",80,2000)).put(v("hev1.1.6","hevc",80,1200)).put(v("av01.0.08","av1",80,1000)).put(v("avc1","sd",32,500)))
            .put("audio",new JSONArray().put(new JSONObject().put("baseUrl","https://a.bilivideo.com/audio").put("bandwidth",200))));
        List<StreamQuality> all=StreamQuality.read(BiliSource.chooseMedia(media));
        StreamQuality hd=StreamQuality.exact(all,80),sd=StreamQuality.exact(all,32);
        check(all.size()==2&&hd.videoUrls.size()==4&&hd.video.endsWith("/avc"),"one entry per quality and 4 candidate URLs");
        check(hd.videoUrls.get(1).equals("https://backup.bilivideo.com/avc")&&hd.videoUrls.get(2).endsWith("/hevc"),"API backup then alternative codec retained");
        check(StreamQuality.exact(all,64)==null,"no synthetic HD");
        check(StreamQuality.merge(Collections.singletonList(sd),Collections.singletonList(hd)).size()==2,"fresh exact result preserves other menu choices");
        StreamQuality actual=StartupSources.choose(hd,all,false,Collections.singleton(hd.video),Collections.emptySet());
        check(actual!=null&&actual.qn==80&&!actual.video.equals(hd.video),"same-quality alternate only after failed primary");
        check(StartupSources.choose(sd,all,false,new HashSet<>(sd.videoUrls),Collections.emptySet())==null,"exhausted requested quality");
        System.out.println("PASS exact HD request, multi-codec alternatives, requested-quality isolation, merged menu");
    }
}
