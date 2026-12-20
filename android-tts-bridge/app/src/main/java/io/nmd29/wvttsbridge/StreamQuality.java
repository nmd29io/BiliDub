package io.nmd29.wvttsbridge;
import java.util.*;
import org.json.*;

/** Only URLs that the source actually returned are eligible. */
final class StreamQuality {
    static final int AUTO=-1;
    final int qn,height;final String video,audio,codec;
    final List<String> videoUrls,audioUrls;
    final Map<String,String> videoCodecs;
    final Map<String,Long> audioRates;
    StreamQuality(JSONObject x)throws Exception{
        qn=x.optInt("qn",0);height=x.optInt("height",0);
        if(qn<0||qn>127||height<0||height>8640)throw new IllegalArgumentException("Invalid quality");
        video=NativeMedia.cdn(x.getString("video"));
        String a=x.optString("audio","");audio=a.isEmpty()?"":NativeMedia.cdn(a);
        codec=TrackInfo.bounded(x.optString("codec",""),80);
        videoUrls=sources(video,x.optJSONArray("videoUrls"),4);audioUrls=sources(audio,x.optJSONArray("audioUrls"),24);
        Map<String,Long> rates=new LinkedHashMap<>();JSONObject ar=x.optJSONObject("audioRates");for(String u:audioUrls)rates.put(u,ar==null?0L:ar.optLong(u));audioRates=Collections.unmodifiableMap(rates);
        Map<String,String> names=new LinkedHashMap<>();JSONObject raw=x.optJSONObject("videoCodecs");
        for(String u:videoUrls)names.put(u,TrackInfo.bounded(raw==null?codec:raw.optString(u,codec),80));
        videoCodecs=Collections.unmodifiableMap(names);
    }
    private static List<String> sources(String primary,JSONArray raw,int max){
        LinkedHashSet<String> out=new LinkedHashSet<>();if(!primary.isEmpty())out.add(primary);
        if(raw!=null)for(int i=0;i<Math.min(max,raw.length())&&out.size()<max;i++)try{out.add(NativeMedia.cdn(raw.getString(i)));}catch(Exception ignored){}
        return Collections.unmodifiableList(new ArrayList<>(out));
    }
    private StreamQuality(StreamQuality base,String v,String a){qn=base.qn;height=base.height;codec=base.videoCodecs.getOrDefault(v,base.codec);video=v;audio=a;videoUrls=base.videoUrls;audioUrls=base.audioUrls;videoCodecs=base.videoCodecs;audioRates=base.audioRates;}
    StreamQuality withSources(String v,String a){
        if(!videoUrls.contains(v)||(!audioUrls.isEmpty()&&!audioUrls.contains(a))||(audioUrls.isEmpty()&&!a.isEmpty()))throw new IllegalArgumentException("Nguồn không thuộc chất lượng");
        return new StreamQuality(this,v,a);
    }
    String audioLabel(){long rate=audioRates.getOrDefault(audio,0L);return audio.isEmpty()?"MP4":rate>0?Math.round(rate/1000.0)+" kbps":"DASH";}
    String label(){
        switch(qn){case 127:return "8K";case 126:return "Dolby Vision";case 125:return "HDR";case 120:return "4K";case 116:return "1080p60";case 112:return "1080p+";case 80:return "1080p";case 74:return "720p60";case 64:return "720p";case 32:return "480p";case 16:return "360p";case 6:return "240p";default:return height>0?height+"p":"Gốc";}
    }
    static List<StreamQuality> read(JSONObject stream)throws Exception{
        TreeMap<Integer,StreamQuality> map=new TreeMap<>(Collections.reverseOrder());
        JSONArray arr=stream.optJSONArray("variants");
        if(arr!=null){if(arr.length()>32)throw new IllegalArgumentException("Too many qualities");
            for(int i=0;i<arr.length();i++){StreamQuality q=new StreamQuality(arr.getJSONObject(i));if(map.put(q.qn,q)!=null)throw new IllegalArgumentException("Duplicate quality");}}
        if(map.isEmpty()){StreamQuality q=new StreamQuality(stream);map.put(q.qn,q);}
        return Collections.unmodifiableList(new ArrayList<>(map.values()));
    }
    static StreamQuality select(List<StreamQuality> all,int preference){
        return select(all,preference,all.get(0).qn);
    }
    static StreamQuality select(List<StreamQuality> all,int preference,int apiQuality){
        int cap=preference==AUTO?apiQuality:preference;
        for(StreamQuality q:all)if(q.qn<=cap)return q;
        return all.get(all.size()-1);
    }
    static StreamQuality exact(List<StreamQuality> all,int qn){
        for(StreamQuality q:all)if(q.qn==qn)return q;return null;
    }
    static List<StreamQuality> merge(List<StreamQuality> old,List<StreamQuality> fresh){
        TreeMap<Integer,StreamQuality> map=new TreeMap<>(Collections.reverseOrder());
        for(StreamQuality q:old)map.put(q.qn,q);for(StreamQuality q:fresh)map.put(q.qn,q);
        return Collections.unmodifiableList(new ArrayList<>(map.values()));
    }
    static StreamQuality lower(List<StreamQuality> all,StreamQuality current){
        for(StreamQuality q:all)if(q.qn<current.qn)return q;return null;
    }
}
