package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.subtitle_asr.TrackInfo;
import java.util.*;
import org.json.*;

/** Only URLs that the source actually returned are eligible. */
public final class StreamQuality {
    public static final int AUTO=-1;
    public static int requestQn(int preference){return preference>0&&preference<=127?preference:127;}
    public final int qn,height;public final String video,audio,codec;
    public final java.util.List<NativeMedia.Segment> segments;
    final long audioBandwidth;
    public StreamQuality(JSONObject x)throws Exception{this(x,false);}
    public StreamQuality(JSONObject x,boolean isX)throws Exception{this(x,isX,false);}
    public StreamQuality(JSONObject x,boolean isX,boolean isWeb)throws Exception{
        qn=x.optInt("qn",0);height=x.optInt("height",0);
        if(qn<0||qn>127||height<0||height>8640)throw new IllegalArgumentException("Invalid quality");
        segments=isX||isWeb?Collections.emptyList():NativeMedia.segments(x);
        video=isWeb?NativeMedia.webCdn(x.getString("video")):isX?NativeMedia.xCdn(x.getString("video")):NativeMedia.videoStream(x);
        String a=x.optString("audio","");if(isWeb&&!a.isEmpty())throw new IllegalArgumentException("Unsupported web audio");audio=a.isEmpty()?"":isX?NativeMedia.xCdn(a):NativeMedia.cdn(a);
        codec=TrackInfo.bounded(x.optString("codec",""),80);
        audioBandwidth=Math.max(0,x.optLong("audioBandwidth",0));
    }
    String audioLabel(){return audio.isEmpty()?"MP4":audioBandwidth>0?Math.round(audioBandwidth/1000.0)+" kbps":"DASH";}
    public String label(){
        return label(qn,height);
    }
    public static String label(int qn,int height){
        switch(qn){case 127:return "8K";case 126:return "Dolby Vision";case 125:return "HDR";case 120:return "4K";case 116:return "1080p60";case 112:return "1080p+";case 80:return "1080p";case 74:return "720p60";case 64:return "720p";case 32:return "480p";case 16:return "360p";case 6:return "240p";default:return height>0?height+"p":"Gốc";}
    }
    public static List<StreamQuality> read(JSONObject stream)throws Exception{return read(stream,false);}
    public static List<StreamQuality> read(JSONObject stream,boolean isX)throws Exception{return read(stream,isX,false);}
    public static List<StreamQuality> read(JSONObject stream,boolean isX,boolean isWeb)throws Exception{
        TreeMap<Integer,StreamQuality> map=new TreeMap<>(Collections.reverseOrder());
        JSONArray arr=stream.optJSONArray("variants");
        if(arr!=null){if(isWeb||arr.length()>32)throw new IllegalArgumentException("Too many qualities");
            for(int i=0;i<arr.length();i++){StreamQuality q=new StreamQuality(arr.getJSONObject(i),isX,isWeb);if(map.put(q.qn,q)!=null)throw new IllegalArgumentException("Duplicate quality");}}
        if(map.isEmpty()){StreamQuality q=new StreamQuality(stream,isX,isWeb);map.put(q.qn,q);}
        return Collections.unmodifiableList(new ArrayList<>(map.values()));
    }
    public static StreamQuality select(List<StreamQuality> all,int preference){
        return select(all,preference,all.get(0).qn);
    }
    public static StreamQuality select(List<StreamQuality> all,int preference,int apiQuality){
        int cap=preference==AUTO?apiQuality:preference;
        for(StreamQuality q:all)if(q.qn<=cap)return q;
        return all.get(all.size()-1);
    }
    public static StreamQuality exact(List<StreamQuality> all,int qn){
        for(StreamQuality q:all)if(q.qn==qn)return q;return null;
    }
    public static List<StreamQuality> merge(List<StreamQuality> old,List<StreamQuality> fresh){
        TreeMap<Integer,StreamQuality> map=new TreeMap<>(Collections.reverseOrder());
        for(StreamQuality q:old)map.put(q.qn,q);for(StreamQuality q:fresh)map.put(q.qn,q);
        return Collections.unmodifiableList(new ArrayList<>(map.values()));
    }
}
