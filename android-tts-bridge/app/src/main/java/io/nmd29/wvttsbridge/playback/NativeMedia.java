package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.catalog.BiliFeed;
import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.history_storage.HistoryMedia;
import io.nmd29.wvttsbridge.catalog.SeriesInfo;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import io.nmd29.wvttsbridge.subtitle_asr.TrackInfo;
import io.nmd29.wvttsbridge.catalog.WebStreamResolver;
import io.nmd29.wvttsbridge.catalog.XMetadata;
import io.nmd29.wvttsbridge.catalog.XSource;

import java.net.URI;
import java.util.Locale;
import org.json.JSONObject;

/** Authenticated, short-lived handoff of public Bilibili streams; never a blob URL. */
public final class NativeMedia implements PlayerMediaView,HistoryMedia {
    public final String id,route,title,video,audio,aid,cid,bvid,cover;
    public final java.util.List<Segment> segments;
    private volatile StreamQuality refreshedAudio;
    public StreamQuality refreshedAudio(){return refreshedAudio;}
    void refreshedAudio(StreamQuality quality){refreshedAudio=quality;}
    public volatile String historyScope="";
    public SessionTrace trace=SessionTrace.OFF;
    public final VideoId videoId;
    public final boolean isX,isWeb;
    public final String webFormat,webReferrer,description;
    public final String xHandle,xText,xAvatar,authorAvatar;public final long xLikes,xReplies,xReposts;
    public final SeriesInfo series; public final String author,ownerMid; public final boolean portraitVideo; public final long views,published;
    public volatile String displayTitle;
    public String titleId(){return id;}
    public String originalTitle(){return title;}
    public boolean multilingual(){return isX||isWeb;}
    public final java.util.List<StreamQuality> qualities;
    final int apiQuality;
    public volatile boolean hasSubtitles,subtitlePending,asrRetryable,selectedAsr;
    public boolean asrSelected(){return selectedAsr;}
    public volatile String selectedSubtitleChoice="",activeSubtitleTrack="";
    public volatile boolean switchingSubtitle;
    public volatile String switchingSubtitleChoice="";
    public boolean asrSelectionPending(){return switchingSubtitle&&"ASR".equals(switchingSubtitleChoice); }
    public String subtitleChoice(){return selectedSubtitleChoice;}
    public String subtitleTrack(){return activeSubtitleTrack;}
    public boolean subtitleSwitching(){return switchingSubtitle;}
    public volatile String asrStage="";
    public volatile long asrEpoch;private volatile double[] activeAsrWindow=new double[0];
    public double[] asrWindow(){return activeAsrWindow.clone();}
    public synchronized void asrWindow(long epoch,double start,double end){if(epoch==asrEpoch)activeAsrWindow=end>start?new double[]{start,end}:new double[0];}
    public synchronized long nextAsrEpoch(){activeAsrWindow=new double[0];return ++asrEpoch;}
    public synchronized void asrStage(long epoch,String label){if(epoch==asrEpoch)asrStage=label;}
    public volatile String subtitleError="";
    public String subtitleLabel(){return !subtitleError.isEmpty()?subtitleError:!asrStage.isEmpty()?asrStage:subtitlePending?"Đang tải phụ đề…":hasSubtitles?"":originalSubtitleState==0?"Chưa xác minh CC":"Không có phụ đề";}
    public volatile int originalSubtitleState;
    // A failed lookup permits configured ASR for this session, never a negative CC cache entry.
    public volatile boolean autoCcLookupFailed;
    public boolean canFallbackToAsr(){
        return !isX&&!isWeb&&!hasSubtitles&&!switchingSubtitle&&selectedSubtitleChoice.isEmpty()&&autoCcLookupFailed;
    }
    public int originalSubtitleState(){return originalSubtitleState;}
    public volatile double duration;
    private final boolean exclusive,preview;
    private final double fullDuration;
    public boolean exclusive(){return exclusive;}
    public boolean preview(){return preview;}
    public double fullDuration(){return preview?fullDuration:duration;}
    public String historyScope(){return historyScope;}
    public SessionTrace historyTrace(){return trace;}
    public String id(){return id;}
    public String route(){return route;}
    public String title(){return title;}
    public String displayTitle(){return displayTitle;}
    public VideoId videoId(){return videoId;}
    public boolean isX(){return isX;}
    public boolean isWeb(){return isWeb;}
    public String description(){return description;}
    public String author(){return author;}
    public String authorAvatar(){return authorAvatar;}
    public String cover(){return cover;}
    public String cid(){return cid;}
    public String aid(){return aid;}
    public String bvid(){return bvid;}
    public long views(){return views;}
    public long published(){return published;}
    public boolean portraitVideo(){return portraitVideo;}
    public SeriesInfo series(){return series;}
    public double duration(){return duration;}
    public boolean hasSubtitles(){return hasSubtitles;}
    public boolean asrProcessing(){return !asrStage.isEmpty();}
    public boolean subtitlePending(){return subtitlePending;}
    public boolean asrRetryable(){return asrRetryable;}
    public String authorId(){return isX?xHandle:ownerMid;}
    public String postId(){String[] identity=isX?XSource.identity(videoId.url()):null;return isX?(identity==null?"":identity[0]):aid;}
    public String relatedId(){return isX?postId():bvid;}
    public String fullText(){return xText;}
    private long biliLikes=-1,biliReplies=-1;
    public long likes(){return isX?xLikes:biliLikes;}
    public long replies(){return isX?xReplies:biliReplies;}
    public long reposts(){return isX?xReposts:-1;}
    public boolean canRetryAsr(){return asrRetryable&&(!isWeb||"file".equals(webFormat));}
    public NativeMedia(String id,String route,JSONObject metadata,JSONObject stream)throws Exception {
        TrackInfo info=new TrackInfo(metadata,route);
        this.id=id;this.route=route;isX="x".equals(metadata.optString("platform"));isWeb="web".equals(metadata.optString("platform"));videoId=isWeb?VideoId.web(metadata.getString("page")):VideoId.fromRoute(route);if(isWeb&&!route.equals(videoId.route()))throw new IllegalArgumentException("Web identity mismatch");webFormat=isWeb?stream.optString("format"):"";if(isWeb&&!java.util.Arrays.asList("file","HLS","DASH").contains(webFormat))throw new IllegalArgumentException("Invalid web format");description=isWeb?TrackInfo.bounded(metadata.optString("description"),1800):TrackInfo.bounded(metadata.optString("description"),16000);title=info.title;displayTitle=title;aid=info.aid;cid=info.cid;bvid=info.bvid;duration=info.duration;hasSubtitles=!"none".equals(info.method);originalSubtitleState=hasSubtitles?1:isX||isWeb?2:0;activeSubtitleTrack=info.track;
        exclusive=!isX&&!isWeb&&metadata.optBoolean("exclusive");preview=exclusive&&metadata.optBoolean("preview");
        fullDuration=preview?metadata.getDouble("fullDuration"):duration;
        if(metadata.optBoolean("preview")!=preview||preview&&(!Double.isFinite(fullDuration)||fullDuration<=duration+3||!Double.isFinite(stream.optDouble("previewDuration",Double.NaN))||Math.abs(stream.getDouble("previewDuration")-duration)>.01))throw new IllegalArgumentException("Invalid preview timeline");
        if(!preview&&stream.has("previewDuration"))throw new IllegalArgumentException("Unexpected preview timeline");
        cover=isWeb?WebStreamResolver.clean(metadata.optString("cover","")):isX?XMetadata.cover(metadata.optString("cover","")):BiliFeed.cover(metadata.optString("cover",""));
        xAvatar=isX?XMetadata.cover(metadata.optString("xAvatar")):"";authorAvatar=isX?xAvatar:BiliFeed.cover(metadata.optString("ownerAvatar"));xHandle=isX?metadata.optString("xHandle"):"";xText=isX?metadata.optString("xText"):"";
        biliLikes=metadata.optLong("likes",-1);biliReplies=metadata.optLong("replies",-1);
        xLikes=metadata.optLong("xLikes",-1);xReplies=metadata.optLong("xReplies",-1);xReposts=metadata.optLong("xReposts",-1);
        series=new SeriesInfo(metadata);author=metadata.optString("author");
        String mid=metadata.optString("ownerMid");ownerMid=mid.matches("[1-9][0-9]{0,19}")?mid:"";
        portraitVideo=metadata.optBoolean("portraitVideo",false);views=metadata.optLong("views",-1);published=metadata.optLong("published");
        segments=isWeb||isX?java.util.Collections.emptyList():segments(stream);
        if(!segments.isEmpty()){double total=0;for(Segment part:segments)total+=part.duration;if(!matches(total))throw new IllegalArgumentException("DURL timeline mismatch");}
        video=isWeb?webCdn(stream.getString("video")):isX?xCdn(stream.getString("video")):videoStream(stream);
        webReferrer=isWeb?WebStreamResolver.checkedReferrer(stream.optString("webReferrer","")):"";
        if(isWeb&&!cid.equals(CueContext.hash("web-stream-v1",video)))throw new IllegalArgumentException("Web stream identity mismatch");
        String a=stream.optString("audio","");
        if(isWeb&&!a.isEmpty())throw new IllegalArgumentException("Unsupported web audio");
        audio=a.isEmpty()?"":isX?xCdn(a):cdn(a);
        qualities=StreamQuality.read(stream,isX,isWeb);apiQuality=stream.optInt("qn",qualities.get(0).qn);
    }
    public static final class Segment {
        public final String url;public final double duration;
        Segment(String url,double duration){this.url=url;this.duration=duration;}
    }
    static java.util.List<Segment> segments(JSONObject stream)throws Exception{
        org.json.JSONArray parts=stream.optJSONArray("segments");
        if(parts==null)return java.util.Collections.emptyList();
        if(parts.length()<2||parts.length()>128||!stream.optString("audio").isEmpty())throw new IllegalArgumentException("Invalid DURL segments");
        java.util.ArrayList<Segment> all=new java.util.ArrayList<>();
        for(int i=0;i<parts.length();i++){
            JSONObject part=parts.getJSONObject(i);String url=cdn(part.getString("url"));double duration=part.getDouble("duration");
            if(!Double.isFinite(duration)||duration<=0||duration>86400)throw new IllegalArgumentException("Invalid DURL duration");
            if(i==0&&!url.equals(stream.getString("video")))throw new IllegalArgumentException("Invalid DURL identity");
            all.add(new Segment(url,duration));
        }
        return java.util.Collections.unmodifiableList(all);
    }
    static String videoStream(JSONObject stream)throws Exception{
        java.util.List<Segment> parts=segments(stream);if(parts.isEmpty())return cdn(stream.getString("video"));
        StringBuilder edl=new StringBuilder("edl://");
        for(Segment part:parts){
            if(edl.length()>6)edl.append(';');
            edl.append('%').append(part.url.getBytes(java.nio.charset.StandardCharsets.UTF_8).length).append('%').append(part.url).append(",0,").append(java.math.BigDecimal.valueOf(part.duration).stripTrailingZeros().toPlainString());
        }
        return edl.toString();
    }
    static String webCdn(String raw){String u=WebStreamResolver.clean(raw);if(u.isEmpty()||!u.equals(raw))throw new IllegalArgumentException("Invalid public web stream");return u;}
    public static String xCdn(String raw)throws Exception{
        return XMetadata.cdn(raw);
    }
    public static String cdn(String raw) throws Exception {
        if(raw.length()>8192||raw.indexOf('\r')>=0||raw.indexOf('\n')>=0)throw new IllegalArgumentException("Invalid stream URL");
        URI u=new URI(raw);
        String host=u.getHost()==null?"":u.getHost().toLowerCase(Locale.ROOT);
        boolean allowed=host.endsWith(".bilivideo.com")||host.endsWith(".bilivideo.cn")||
            host.endsWith(".bilivideo.net")||host.endsWith(".hdslb.com")||
            host.endsWith(".biliapi.net")||host.matches("upos-[a-z0-9-]+\\.akamaized\\.net");
        if(!"https".equalsIgnoreCase(u.getScheme())||!allowed||u.getUserInfo()!=null||
            u.getFragment()!=null||(u.getPort()!=-1&&u.getPort()!=443))
            throw new IllegalArgumentException("Unsupported Bilibili CDN");
        return raw; // Preserve the validated signed URL byte-for-byte.
    }
    public static String cdnHost(String url){try{return new URI(url).getHost();}catch(Exception e){return "CDN";}}
    public boolean matches(double actual){if(isWeb&&duration==0){if(!Double.isFinite(actual)||actual<=0||actual>86400)return false;duration=actual;return true;}return Double.isFinite(actual)&&actual>0&&Math.abs(actual-duration)<=3;}
}

