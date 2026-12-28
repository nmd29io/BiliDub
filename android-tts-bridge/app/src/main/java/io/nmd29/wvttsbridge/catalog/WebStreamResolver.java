package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.narration.CueContext;

import java.io.*;
import java.net.*;
import java.util.*;
import okhttp3.*;
import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;

/** Bounded public VOD discovery. No credentials, encryption keys, DRM, JS execution or URL persistence. */
public final class WebStreamResolver implements AutoCloseable {
    static final int MAX_EPISODES=200,MAX_CANDIDATES=WebMediaResolverV2.MAX_CANDIDATES;
    public static final String UA="BiliDub/0.12.62 (public media)";
    public static final class Episode {
        public final String page,title;
        public Episode(String page,String title){this.page=page;this.title=WebVideoMetadata.text(title,250);}
    }
    public static final class Page {
        public final WebVideoMetadata.Item item;public final List<Episode> episodes;public final List<String> candidates,frames;
        final Map<String,String> referrers;
        final Map<String,WebMediaResolverV2.Candidate> details;
        public Page(WebVideoMetadata.Item item,List<Episode> episodes,List<String> candidates,List<String> frames){this(item,episodes,candidates,frames,Collections.emptyMap());}
        Page(WebVideoMetadata.Item item,List<Episode> episodes,List<String> candidates,List<String> frames,Map<String,String> referrers){this(item,episodes,candidates,frames,referrers,Collections.emptyMap());}
        Page(WebVideoMetadata.Item item,List<Episode> episodes,List<String> candidates,List<String> frames,Map<String,String> referrers,Map<String,WebMediaResolverV2.Candidate> details){
            this.item=item;this.episodes=episodes;this.candidates=candidates;this.frames=frames;
            this.referrers=Collections.unmodifiableMap(new LinkedHashMap<>(referrers));this.details=Collections.unmodifiableMap(new LinkedHashMap<>(details));
        }
        String kind(String url){WebMediaResolverV2.Candidate c=details.get(url);return c==null?format(url):c.kind;}
        int depth(String url){WebMediaResolverV2.Candidate c=details.get(url);return c==null?0:c.depth;}
        String referrer(String candidate){return referrers.getOrDefault(candidate,"");}
    }
    public static final class Prepared {
        public final String page,media,title,cover,description,format,referrer;public final List<Episode> episodes;public final long at=System.currentTimeMillis();
        public Prepared(Page p,String media,String format){this(p,media,format,p.referrer(media));}
        private Prepared(Page p,String media,String format,String referrer){page=p.item.page;this.media=media;title=p.item.title;cover=p.item.cover;description=p.item.description;episodes=new ArrayList<>(p.episodes);this.format=format;this.referrer=checkedReferrer(referrer);}
        public JSONObject payload()throws Exception{
            JSONArray eps=new JSONArray();for(Episode e:episodes)eps.put(new JSONObject().put("route",route(e.page)).put("page",e.page).put("title",e.title).put("cover","").put("cid","").put("seconds",0));
            JSONObject meta=new JSONObject().put("platform","web").put("webRevision",CueContext.hash("web-stream-v1",media)).put("page",page).put("title",title).put("cover",cover).put("description",description).put("author",new URI(page).getHost()).put("duration",0).put("expected",0).put("part",1).put("method","none").put("verification","none").put("track","");
            if(eps.length()>0)meta.put("series",new JSONObject().put("title",title).put("episodes",eps));
            return new JSONObject().put("route",route(page)).put("source","none").put("metadata",meta).put("media",new JSONObject().put("video",media).put("audio","").put("qn",0).put("format",format).put("webReferrer",referrer)).put("cues",new JSONArray());
        }
    }
    private static final Map<String,Prepared> pending=new LinkedHashMap<>();
    public static synchronized void remember(Prepared p){pending.put(p.page,p);while(pending.size()>8)pending.remove(pending.keySet().iterator().next());}
    public static synchronized Prepared prepared(String raw){Prepared p=pending.get(raw);if(p!=null&&System.currentTimeMillis()-p.at>10*60*1000){pending.remove(raw);return null;}return p;}
    public static String route(String page){return "/web/"+CueContext.hash("web-page-v1",page);}
    public static String clean(String raw){return WebVideoMetadata.publicLink(raw,raw);}
    public static String checkedReferrer(String raw){return WebPlaybackContext.checked(raw);}
    static boolean sameOrigin(String a,String b){try{return new URI(a).getHost().equalsIgnoreCase(new URI(b).getHost());}catch(Exception e){return false;}}
    static boolean publicHost(String raw){try{String u=clean(raw);if(u.isEmpty())return false;for(InetAddress ip:InetAddress.getAllByName(new URI(u).getHost()))if(!WebSource.publicAddress(ip))return false;return true;}catch(Exception e){return false;}}
    public static String format(String u){return WebMediaResolverV2.format(u);}
    private final WebSource source=new WebSource();private volatile Call call;private volatile boolean closed;
    public static void candidate(Set<String> set,String base,String raw){if(set.size()>=MAX_CANDIDATES)return;String url=WebVideoMetadata.publicLink(base,raw);if(!url.isEmpty()&&!WebMediaResolverV2.segment(url))set.add(url);}
    public static Page parse(String html,String base,WebVideoMetadata.Item fallback){return parse(html,base,fallback,"");}
    static Page parse(String html,String base,WebVideoMetadata.Item fallback,String responsePolicy){
        Document d=Jsoup.parse(html,base);WebVideoMetadata.Item meta=WebVideoMetadata.detail(html,base);
        ArrayList<String> policies=new ArrayList<>();policies.add(responsePolicy);
        for(Element e:d.select("meta[name]"))if("referrer".equalsIgnoreCase(e.attr("name")))policies.add(e.attr("content"));
        String referrer=WebPlaybackContext.document(base,policies.toArray(new String[0]));
        // The chosen episode URL is the identity, not a canonical series page.
        WebVideoMetadata.Item item=new WebVideoMetadata.Item(base,meta.title.isEmpty()?fallback.title:meta.title,meta.cover.isEmpty()?fallback.cover:meta.cover,meta.description.isEmpty()?fallback.description:meta.description,meta.duration,meta.kind,meta.media);
        LinkedHashSet<String> c=new LinkedHashSet<>(),f=new LinkedHashSet<>();Map<String,String> refs=new LinkedHashMap<>();
        Map<String,String> hints=new LinkedHashMap<>();
        candidate(c,base,meta.media);for(String u:c)refs.put(u,referrer);
        candidate(c,base,fallback.media); // Feed-only fallback has no proven document context.
        for(Element e:d.select("video[src],video source[src],source[type][src]")){
            String u=WebVideoMetadata.publicLink(base,e.attr("src"));
            String kind=WebMediaResolverV2.hint(u,e.attr("type"));
            if(!e.tagName().equals("video")&&e.parents().stream().noneMatch(parent->parent.tagName().equals("video"))&&kind.isEmpty())continue;
            candidate(c,base,u);
            if(c.contains(u)){
                String candidateRef=referrer.isEmpty()?"":WebPlaybackContext.document(base,e.attr("referrerpolicy"));
                refs.merge(u,candidateRef,(old,next)->old.equals(next)?old:"");
                if(!kind.isEmpty())hints.merge(u,kind,(old,next)->old.equals(next)?old:"");
            }
        }
        for(Element e:d.select("iframe[src],iframe[data-src]")){
            String u=WebVideoMetadata.publicLink(base,e.hasAttr("src")?e.attr("src"):e.attr("data-src"));if(!u.isEmpty()&&f.size()<WebMediaResolverV2.MAX_FRAME_FETCHES)f.add(u);
        }
        LinkedHashMap<String,Episode> episodes=new LinkedHashMap<>();
        for(Element a:d.select("a[href]")){
            String label=WebVideoMetadata.text(a.text(),120),url=WebVideoMetadata.publicLink(base,a.attr("href"));
            if(url.isEmpty()||!sameOrigin(base,url)||!format(url).isEmpty())continue;
            String lower=label.toLowerCase(Locale.ROOT);
            boolean episode=lower.matches("(?iu)(?:tập|episode|ep|phần|part)\\s*[0-9]+(?:[ .:_-].*)?")||lower.matches("(?iu)(?:xem phim|watch now|play|xem ngay|full|trailer)");
            // Numeric labels are candidates only inside an explicitly episode-related list.
            if(!episode&&lower.matches("[0-9]{1,4}"))for(Element p=a.parent();p!=null;p=p.parent()){String marker=(p.id()+" "+p.className()).toLowerCase(Locale.ROOT);if(marker.matches(".*(?:episode|ep-list|list-ep|tap-phim|list-tap|server-list).*")){episode=true;break;}}
            if(episode&&episodes.size()<MAX_EPISODES)episodes.putIfAbsent(url,new Episode(url,label));
        }
        for(WebVideoMetadata.Item e:WebVideoMetadata.parse(html,base,new WebVideoMetadata.Selectors("","","","")).rows)
            if("TVEpisode".equals(e.kind)&&sameOrigin(base,e.page)&&episodes.size()<MAX_EPISODES)episodes.putIfAbsent(e.page,new Episode(e.page,e.title));
        Map<String,WebMediaResolverV2.Candidate> details=new LinkedHashMap<>();
        for(String u:c)details.put(u,new WebMediaResolverV2.Candidate(u,hints.getOrDefault(u,format(u)),refs.getOrDefault(u,""),0));
        return new Page(item,new ArrayList<>(episodes.values()),new ArrayList<>(c),new ArrayList<>(f),refs,details);
    }
    public Page discover(WebVideoMetadata.Item item)throws Exception{
        if(!format(item.page).isEmpty())return new Page(item,Collections.emptyList(),Collections.singletonList(item.page),Collections.emptyList());
        WebSource.Body b=source.fetch(item.page);Page p=parse(b.content,b.url,item,b.referrerPolicy);
        // Breadth-first same-origin traversal, bounded by both depth and total fetches.
        WebMediaResolverV2.Registry found=new WebMediaResolverV2.Registry();long epoch=found.epoch();
        for(WebMediaResolverV2.Candidate c:p.details.values())found.add(epoch,c);
        WebMediaResolverV2.FrameQueue queue=new WebMediaResolverV2.FrameQueue(b.url);queue.offer(p.frames,0);
        for(WebMediaResolverV2.Frame frame;(frame=queue.next())!=null&&!closed;)try{
            WebSource.Body child=source.fetchFrame(frame.url,b.url);
            queue.visited(child.url);
            WebVideoMetadata.Item empty=new WebVideoMetadata.Item(child.url,"","","","","Web","");
            Page q=parse(child.content,child.url,empty,child.referrerPolicy);
            for(WebMediaResolverV2.Candidate c:q.details.values())found.add(epoch,new WebMediaResolverV2.Candidate(c.url,c.kind,c.referrer,frame.depth));
            queue.offer(q.frames,frame.depth);
        }catch(Exception ignored){}
        Map<String,String> refs=new LinkedHashMap<>();Map<String,WebMediaResolverV2.Candidate> details=new LinkedHashMap<>();
        for(WebMediaResolverV2.Candidate c:found.snapshot()){refs.put(c.url,c.referrer);details.put(c.url,c);}
        return new Page(p.item,p.episodes,new ArrayList<>(details.keySet()),p.frames,refs,details);
    }
    private static class Probe{final String url,type,text;Probe(String url,String type,String text){this.url=url;this.type=type;this.text=text;}}
    static boolean manifestHint(String kind){return "HLS".equals(kind)||"DASH".equals(kind);}
    static Request mediaRequest(String url,String referrer){return mediaRequest(url,referrer,manifestHint(format(url)));}
    static Request mediaRequest(String url,String referrer,boolean manifest){
        String safe=checkedReferrer(referrer);
        Request.Builder request=new Request.Builder().url(url).header("User-Agent",UA).header("Accept-Encoding","identity");
        // A manifest is an entire document, not a random-access media prefix.
        // Both response paths are still bounded below; never retry denials.
        if(!manifest)request.header("Range","bytes=0-262143");
        if(!safe.isEmpty())request.header("Referer",safe);
        return request.build();
    }
    static boolean completeManifest(int code,String range){
        if(code==200)return true;
        if(code!=206||range==null)return false;
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("bytes 0-([0-9]+)/([0-9]+)").matcher(range.trim());
        if(!m.matches())return false;
        try{long end=Long.parseLong(m.group(1)),total=Long.parseLong(m.group(2));return total>0&&total<=262144L&&end==total-1;}catch(NumberFormatException e){return false;}
    }
    static String denial(int code,String url,boolean manifest,boolean child,boolean hasReferrer,int redirects){
        // Never include a path, query, credential, response body or actual referrer.
        String host="";try{host=new URI(url).getHost();}catch(Exception ignored){}
        if(host==null||host.isEmpty())host="không rõ";
        return "Nguồn từ chối truy cập (HTTP "+code+") · "+(child?"playlist con":manifest?"manifest chính":"media chính")+
            " · máy chủ "+host+" · Referer "+(hasReferrer?"có":"không")+" · chuyển hướng "+redirects+" · hãy phát trên trang gốc";
    }
    private Probe probe(String raw,String referrer,boolean manifest,boolean child)throws IOException{
        String url=clean(raw);for(int n=0;n<=3;n++){
            if(closed||url.isEmpty())throw new IOException("URL công khai không hợp lệ");
            boolean document=manifest||manifestHint(format(url));
            Call r=WebSource.HTTP.newCall(mediaRequest(url,referrer,document));call=r;if(closed){r.cancel();throw new IOException("Đã hủy");}
            try(Response response=r.execute()){
                if(response.isRedirect()){url=WebSource.next(url,response.header("Location",""));continue;}
                if(response.code()==401||response.code()==403)throw new IOException(denial(response.code(),url,document,child,!referrer.isEmpty(),n));
                if(response.code()==404||response.code()==410)throw new IOException("Luồng không còn khả dụng (HTTP "+response.code()+") · chọn lại nguồn");
                if(response.code()==429)throw new IOException("Nguồn giới hạn yêu cầu (HTTP 429) · thử lại sau");
                if(!response.isSuccessful()||response.body()==null)throw new IOException("Media không công khai (HTTP "+response.code()+")");
                String type=response.header("Content-Type","").toLowerCase(Locale.ROOT);
                okio.BufferedSource buf=response.body().source();String kind=format(url);
                boolean declaredManifest=type.contains("mpegurl")||type.contains("dash+xml")||manifestHint(kind);
                if(!declaredManifest){
                    buf.request(16);byte[] prefix=buf.buffer().clone().readByteArray(Math.min(16L,buf.buffer().size()));
                    // A request hint is not proof of a manifest; accept verified file signatures.
                    if(prefix.length>=8&&prefix[4]=='f'&&prefix[5]=='t'&&prefix[6]=='y'&&prefix[7]=='p'||prefix.length>=4&&(prefix[0]&255)==0x1a&&(prefix[1]&255)==0x45&&(prefix[2]&255)==0xdf&&(prefix[3]&255)==0xa3)return new Probe(url,"file","");
                }
                if(declaredManifest||document){
                    if(!completeManifest(response.code(),response.header("Content-Range")))throw new IOException("Manifest không đầy đủ");
                    if(buf.request(262145L))throw new IOException("Manifest quá lớn");
                    String body=buf.readUtf8();if(body.trim().isEmpty())throw new IOException("Manifest trống");
                    return new Probe(url,type,body);
                }
                throw new IOException("Không phải media video công khai");
            }finally{call=null;}
        }throw new IOException("Quá nhiều chuyển hướng");
    }
    /** Manifests must be finite and unencrypted; same-origin resource references only. */
    static List<String> hls(String url,String manifest)throws IOException{
        if(!manifest.startsWith("#EXTM3U"))throw new IOException("HLS không hợp lệ");
        if(manifest.matches("(?is).*#EXT-X-(?:KEY|SESSION-KEY|DEFINE):.*")||manifest.contains("{$"))throw new IOException("HLS mã hóa không hỗ trợ");
        LinkedHashSet<String> playlists=new LinkedHashSet<>();boolean master=manifest.contains("#EXT-X-STREAM-INF");
        if(!master&&!manifest.contains("#EXT-X-ENDLIST"))throw new IOException("Chỉ hỗ trợ HLS VOD");
        for(String line:manifest.split("\n")){
            String l=line.trim();if(l.isEmpty())continue;
            if(l.startsWith("#")){
                java.util.regex.Matcher m=java.util.regex.Pattern.compile("URI=\"([^\"]+)\"").matcher(l);
                while(m.find()){String u=reference(url,m.group(1));if(l.startsWith("#EXT-X-MEDIA")||l.startsWith("#EXT-X-I-FRAME-STREAM-INF"))playlists.add(u);}
            }else{String u=reference(url,l);if(master)playlists.add(u);}
        }
        if(playlists.size()>8)throw new IOException("Quá nhiều playlist");
        return new ArrayList<>(playlists);
    }
    private static String reference(String base,String raw)throws IOException{
        String url=WebVideoMetadata.publicLink(base,raw);if(url.isEmpty()||!sameOrigin(base,url))throw new IOException("Manifest chứa nguồn ngoài phạm vi công khai");return url;
    }
    static void dash(String url,String manifest)throws IOException{
        if(manifest.contains("<!DOCTYPE")||manifest.contains("<!ENTITY"))throw new IOException("XML không an toàn");
        Document d=Jsoup.parse(manifest,url,Parser.xmlParser());Element root=d.selectFirst("MPD");if(root==null||"dynamic".equalsIgnoreCase(root.attr("type")))throw new IOException("Chỉ hỗ trợ DASH VOD");
        for(Element e:root.getAllElements()){
            String tag=e.tagName().toLowerCase(Locale.ROOT);
            if(tag.endsWith("contentprotection")||tag.endsWith("pssh")||tag.endsWith("license"))throw new IOException("DASH DRM không hỗ trợ");
            if(tag.endsWith("location")||tag.endsWith("utctiming"))throw new IOException("DASH tham chiếu ngoài không hỗ trợ");
            if(tag.endsWith("baseurl")&&!e.text().isEmpty())reference(url,e.text());
            for(org.jsoup.nodes.Attribute a:e.attributes()){
                String k=a.getKey().toLowerCase(Locale.ROOT);if(k.contains("href")||k.equals("xml:base"))throw new IOException("DASH tham chiếu ngoài không hỗ trợ");
                if(k.equals("media")||k.equals("initialization")||k.equals("sourceurl")||k.equals("index")){String v=a.getValue().replaceAll("\\$[^$]+\\$","1");if(!v.isEmpty())reference(url,v);}
            }
        }
    }
    private void checkHls(Probe p,int depth,Set<String> visited,String referrer)throws IOException{
        if(depth>2||visited.size()>12||!visited.add(p.url))throw new IOException("HLS quá phức tạp");
        for(String u:hls(p.url,p.text)){Probe child=probe(u,referrer,true,true);if(!sameOrigin(p.url,child.url))throw new IOException("HLS chuyển hướng ngoài nguồn");checkHls(child,depth+1,visited,referrer);}
    }
    public Prepared validate(Page page,String candidate)throws IOException{return validate(page,candidate,page.referrer(candidate));}
    Prepared validate(Page page,String candidate,String observedReferrer)throws IOException{return validate(page,candidate,observedReferrer,page.kind(candidate));}
    Prepared validate(Page page,String candidate,String observedReferrer,String hint)throws IOException{
        String referrer=checkedReferrer(observedReferrer);
        Probe p=probe(candidate,referrer,manifestHint(hint),false);String kind="file";
        if(p.text.startsWith("#EXTM3U")){checkHls(p,0,new HashSet<>(),referrer);kind="HLS";}
        else if(!p.text.isEmpty()){dash(p.url,p.text);kind="DASH";}
        if(page.item.page.isEmpty()||!clean(page.item.page).equals(page.item.page))throw new IOException("Trang không hợp lệ");
        return new Prepared(page,p.url,kind,referrer);
    }
    public void close(){closed=true;source.close();Call c=call;if(c!=null)c.cancel();}
}


