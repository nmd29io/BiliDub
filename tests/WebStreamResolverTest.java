package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.playback.NativeMedia;

import java.util.*;
import java.io.IOException;
import org.json.JSONObject;

public final class WebStreamResolverTest {
    static void check(boolean x,String label){if(!x)throw new AssertionError(label);}
    interface Run{void run()throws Exception;}
    static void rejects(Run r,String label)throws Exception{try{r.run();}catch(IllegalArgumentException|IOException expected){return;}throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        String base="https://example.com/show";
        String html="<html><head><title>Demo</title><meta property='og:video' content='https://example.com/video.mp4'></head><body>"+
            "<a href='/watch'>Xem phim</a><a href='/ep1'>Tập 1</a><a href='/ep1'>Tập 1</a><div class='episode-list'><a href='/ep2'>2</a></div>"+
            "<a href='/other'>2</a><a href='https://other.example/ep'>Episode 3</a><video><source src='/video.mp4'><source src='/alternative.webm'></video><iframe src='/player'></iframe></body></html>";
        WebVideoMetadata.Item item=new WebVideoMetadata.Item(base,"Demo","","","","Web","");
        WebStreamResolver.Page page=WebStreamResolver.parse(html,base,item);
        check(page.episodes.size()==3,"episode links, watch link, dedup and unrelated link");
        check(page.candidates.size()==2&&page.frames.size()==1,"direct candidates / iframe");
        WebStreamResolver.Page mime=WebStreamResolver.parse("<video><source src='/stream' type='application/vnd.apple.mpegurl'><source src='/part.m4s' type='video/mp4'></video><source src='/dash' type='application/dash+xml'>",base,item);
        check(mime.candidates.size()==2&&mime.kind("https://example.com/stream").equals("HLS")&&mime.kind("https://example.com/dash").equals("DASH"),"declared MIME and fragment filter");
        String video="https://example.com/video.mp4";
        check("https://example.com/".equals(page.referrer(video)),"HTML media uses actual public document origin");
        WebStreamResolver.Page privacy=WebStreamResolver.parse(html,base,item,"no-referrer");
        check(privacy.referrer(video).isEmpty(),"HTTP Referrer-Policy respected");
        check(WebStreamResolver.parse("<meta name='referrer' content='same-origin'>"+html,base,item).referrer(video).isEmpty(),"no widening same-origin policy");
        check(WebStreamResolver.parse(html.replace("<source src='/video.mp4'>","<source referrerpolicy='no-referrer' src='/video.mp4'>"),base,item).referrer(video).isEmpty(),"restrictive duplicate declaration wins");
        check(WebStreamResolver.parse(html,base+"?id=123",item).referrer(video).equals("https://example.com/"),"no URL path or query in referrer");
        WebVideoMetadata.Item feedOnly=new WebVideoMetadata.Item(base,"Demo","","","","Web",video);
        check(WebStreamResolver.parse("<title>Demo</title>",base,feedOnly).referrer(video).isEmpty(),"feed-only URL has no proven referrer");
        check(new WebStreamResolver.Page(item,Collections.emptyList(),Collections.singletonList(video),Collections.emptyList()).referrer(video).isEmpty(),"no referrer synthesized for direct URL");
        Map<String,String> observed=new LinkedHashMap<>();observed.put("Cookie","private");observed.put("Authorization","private");observed.put("rEfErEr","https://frame.example.net/player?secret=private#fragment");
        check(WebPlaybackContext.observed(observed).equals("https://frame.example.net/"),"WebView retains only observed origin");
        observed.remove("rEfErEr");check(WebPlaybackContext.observed(observed).isEmpty(),"missing referrer stays missing");
        rejects(()->WebStreamResolver.checkedReferrer("https://example.com/path?secret=private"),"no raw header");
        rejects(()->WebStreamResolver.checkedReferrer("https://127.0.0.1/"),"no local referrer");
        rejects(()->WebStreamResolver.checkedReferrer("https://example.com/\r\nCookie: private"),"no header injection");

        check(WebStreamResolver.clean("https://127.0.0.1/test.mp4").isEmpty(),"private URL");
        check(WebStreamResolver.clean("https://example.com/video.mp4?token=secret").isEmpty(),"credential URL");
        okhttp3.Request request=WebStreamResolver.mediaRequest(video,page.referrer(video));
        check("https://example.com/".equals(request.header("Referer"))&&WebStreamResolver.UA.equals(request.header("User-Agent")),"probe request sends scoped origin and app UA");
        check(request.header("Cookie")==null&&request.header("Authorization")==null&&request.header("Origin")==null,"no credential or fabricated Origin headers");
        check(WebStreamResolver.mediaRequest(video,"").header("Referer")==null,"no referrer on direct input");
        check("bytes=0-262143".equals(request.header("Range")),"file prefix request remains bounded");
        check(WebStreamResolver.mediaRequest("https://example.com/m.m3u8","").header("Range")==null,"HLS manifest whole document");
        check(WebStreamResolver.mediaRequest("https://example.com/m.mpd","").header("Range")==null,"DASH manifest whole document");
        check(WebStreamResolver.mediaRequest("https://example.com/stream","",true).header("Range")==null,"manifest MIME hint");
        check(WebStreamResolver.completeManifest(200,null)&&WebStreamResolver.completeManifest(206,"bytes 0-99/100"),"complete manifest only");
        check(!WebStreamResolver.completeManifest(206,"bytes 0-262143/300000")&&!WebStreamResolver.completeManifest(206,"bytes 0-99/*")&&!WebStreamResolver.completeManifest(403,null),"partial or denied manifest rejected");
        String denial=WebStreamResolver.denial(403,"https://example.com/private/path?token=secret",true,true,true,1);
        check(denial.contains("HTTP 403")&&denial.contains("playlist con")&&denial.contains("example.com")&&denial.contains("Referer có")&&!denial.contains("private")&&!denial.contains("secret"),"sanitized stage diagnostics");
        String h="https://example.com/v/master.m3u8";
        check(WebStreamResolver.hls(h,"#EXTM3U\n#EXTINF:5,\nsegment.ts\n#EXT-X-ENDLIST\n").isEmpty(),"plain VOD");
        check(WebStreamResolver.hls(h,"#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=500000\nlow.m3u8\n").equals(Collections.singletonList("https://example.com/v/low.m3u8")),"master playlist");
        rejects(()->WebStreamResolver.hls(h,"#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key\"\n#EXT-X-ENDLIST"),"encrypted HLS");
        rejects(()->WebStreamResolver.hls(h,"#EXTM3U\nsegment.ts"),"live HLS");
        rejects(()->WebStreamResolver.hls(h,"#EXTM3U\nhttps://other.example/segment.ts\n#EXT-X-ENDLIST"),"other origin");
        rejects(()->WebStreamResolver.hls(h,"#EXTM3U\n#EXT-X-DEFINE:NAME=\"u\",VALUE=\"x\"\n#EXT-X-ENDLIST"),"substitution");
        String dash="<MPD type='static'><Period><AdaptationSet><Representation><BaseURL>video.mp4</BaseURL></Representation></AdaptationSet></Period></MPD>";
        WebStreamResolver.dash("https://example.com/v/movie.mpd",dash);
        rejects(()->WebStreamResolver.dash(h,dash.replace("<BaseURL>","<ContentProtection/><BaseURL>")),"DRM");
        rejects(()->WebStreamResolver.dash(h,dash.replace("static","dynamic")),"live DASH");
        rejects(()->WebStreamResolver.dash(h,dash.replace("video.mp4","https://other.example/video.mp4")),"other origin DASH");
        WebStreamResolver.Prepared p=new WebStreamResolver.Prepared(page,"https://example.com/video.mp4","file");
        JSONObject payload=p.payload(), meta=payload.getJSONObject("metadata"), media=payload.getJSONObject("media");
        NativeMedia n=new NativeMedia("test",payload.getString("route"),meta,media);
        check(n.isWeb&&!n.isX&&n.duration==0&&n.matches(123.4)&&n.duration==123.4&&!n.matches(200),"MPV timeline adoption");
        check(n.videoId.url().equals(base)&&n.series.episodes.size()==3,"page identity and series");
        check(n.webReferrer.equals("https://example.com/"),"public context retained through payload");
        media.put("webReferrer","https://example.com/path?token=secret");
        rejects(()->new NativeMedia("test",payload.getString("route"),meta,media),"unsafe referrer rejected at playback boundary");
        media.remove("webReferrer");
        check(new NativeMedia("test",payload.getString("route"),meta,media).webReferrer.isEmpty(),"legacy payload without context");

        rejects(()->new NativeMedia("test",WebStreamResolver.route("https://example.com/other"),meta,media),"wrong route");
        media.put("video","https://example.com/other.mp4");
        rejects(()->new NativeMedia("test",payload.getString("route"),meta,media),"wrong stream revision");
        System.out.println("PASS web direct metadata, episodes, iframe, URL guards, public VOD HLS/DASH, stream identity and timeline");
    }
}


