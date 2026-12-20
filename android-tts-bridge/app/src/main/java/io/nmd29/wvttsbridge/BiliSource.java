package io.nmd29.wvttsbridge;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import okhttp3.*;
import org.json.*;

/** Resolves public Bilibili links into the same validated payload as /open. */
final class BiliSource implements AutoCloseable {
    private static final String API="https://api.bilibili.com/x/";
    private static final String UA="VoiceBridge/0.2.19";
    private static final Pattern LINK=Pattern.compile("https?://[^\\s<>\\u3000【】（）\\[\\]\"，。；、]+",Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO=Pattern.compile("^/(?:[a-z]{2}(?:-[A-Za-z]{2})?/)?video/(BV[0-9A-Za-z]{10}|av[0-9]{1,20})/?$");
    private static final Pattern BANGUMI=Pattern.compile("^/(?:[a-z]{2}(?:-[A-Za-z]{2})?/)?bangumi/play/(ss|ep)([1-9][0-9]{0,19})/?$");
    private static final Pattern SUB_ID=Pattern.compile("/ai_subtitle/prod/([0-9]+)[a-fA-F0-9]{32}(?:\\.json)?$");
    private final OkHttpClient client;
    private final long deadline;
    private static OkHttpClient client(boolean bounded){return new OkHttpClient.Builder().connectTimeout(bounded?2500:12000,TimeUnit.MILLISECONDS)
        .readTimeout(bounded?2500:15000,TimeUnit.MILLISECONDS).callTimeout(bounded?5000:25000,TimeUnit.MILLISECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();}
    private volatile boolean closed;
    private volatile Call activeCall;
    private final android.content.Context accountContext;
    private final SessionTrace trace;
    private String cookie=null,wbiKey="";
    private BiliPlaySession playSession;
    BiliSource(){accountContext=null;trace=SessionTrace.OFF;deadline=0;client=client(false);}
    BiliSource(android.content.Context c){this(c,SessionTrace.OFF);}
    BiliSource(android.content.Context c,SessionTrace trace){this(c,trace,0);}
    BiliSource(android.content.Context c,SessionTrace trace,long deadline){accountContext=c.getApplicationContext();this.trace=trace;this.deadline=deadline;client=client(deadline>0); }
    private String credential(){
        if(cookie==null){
            cookie="";
            if(accountContext!=null)try{cookie=BiliAccountStore.read(accountContext);}catch(Exception e){BridgeLog.add("Bilibili · không đọc được phiên, dùng khách");}
        }
        return cookie;
    }
    static final class Video {
        final String id; final int part;
        Video(String id,int part){this.id=id;this.part=part;}
    }
    static HttpUrl shareUrl(String input)throws IOException {
        if(input==null||input.length()>8192)throw new IOException("Link không hợp lệ");
        Matcher m=LINK.matcher(input.replace("\u200b", "").replace("\ufeff", ""));
        while(m.find()){
            String raw=m.group().replaceAll("[)\\]!,.;?]+$","");
            HttpUrl u=HttpUrl.parse(raw);
            if(u==null||!u.username().isEmpty()||!u.password().isEmpty()||u.port()!=(u.isHttps()?443:80))continue;
            if(!shortHost(u)&&!videoHost(u))continue;
            if(shortHost(u)&&!u.encodedPath().matches("/[A-Za-z0-9_-]{1,100}/?"))continue;
            if(videoHost(u)&&!VIDEO.matcher(u.encodedPath()).matches()&&!BANGUMI.matcher(u.encodedPath()).matches())continue;
            return u.newBuilder().scheme("https").port(443).fragment(null).build();
        }
        throw new IOException("Chỉ hỗ trợ link video Bilibili hoặc b23.tv");
    }
    static boolean shortHost(HttpUrl u){return "b23.tv".equals(u.host());}
    static boolean videoHost(HttpUrl u){return Arrays.asList("www.bilibili.com","m.bilibili.com","bilibili.com").contains(u.host());}
    static Video video(HttpUrl u)throws IOException {
        Matcher m=VIDEO.matcher(u.encodedPath());
        if(!videoHost(u)||!m.matches())throw new IOException("Link không dẫn tới video Bilibili");
        List<String> ps=u.queryParameterValues("p");
        if(ps.size()>1)throw new IOException("Phần video không hợp lệ");
        String p=ps.isEmpty()?"1":ps.get(0);
        if(p==null||!p.matches("[1-9][0-9]{0,5}"))throw new IOException("Phần video không hợp lệ");
        return new Video(m.group(1),Integer.parseInt(p));
    }
    private Response request(HttpUrl url,String auth,String referer)throws IOException{
        if(closed)throw new IOException("Đã hủy");
        if(!BiliCookie.api(url))auth="";
        Request.Builder req=new Request.Builder().url(url).header("User-Agent",BiliCookie.api(url)?BiliLogin.UA:UA)
            .header("Referer",referer).header("Accept",shortHost(url)?"text/html":"application/json");
        if(!auth.isEmpty())req.header("Cookie",auth);
        trace.inc(url.encodedPath().endsWith("/playurl")?SessionTrace.Count.PLAYURL:SessionTrace.Count.OTHER_HTTP);
        return execute(req.build());
    }
    interface RedirectFetcher { String location(HttpUrl url)throws IOException; }
    static HttpUrl expand(HttpUrl u,RedirectFetcher fetch)throws IOException{
        Set<HttpUrl> visited=new HashSet<>();
        for(int i=0;i<5&&shortHost(u);i++){
            if(!visited.add(u))throw new IOException("Vòng lặp chuyển hướng b23.tv");
            String location=fetch.location(u);
            HttpUrl next=location==null?null:u.resolve(location);
            if(next==null||!next.isHttps()||next.port()!=443||!next.username().isEmpty()||!next.password().isEmpty()||
                !(videoHost(next)||shortHost(next)))throw new IOException("Link chuyển hướng không được hỗ trợ");
            u=next.newBuilder().fragment(null).build();
        }
        if(shortHost(u))throw new IOException("Quá nhiều chuyển hướng b23.tv");
        if(!BANGUMI.matcher(u.encodedPath()).matches())video(u);return u;
    }
    HttpUrl expand(HttpUrl u)throws IOException{
        return expand(u,url->{
            if(closed)throw new IOException("Đã hủy");
            Request req=new Request.Builder().url(url)
                .header("User-Agent","Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
                .header("Accept","text/html,application/xhtml+xml,*/*;q=0.8").build();
            trace.inc(SessionTrace.Count.OTHER_HTTP);try(Response r=execute(req)){
                String location=r.header("Location");
                if(r.code()<300||r.code()>=400||location==null)
                    throw new IOException("b23.tv · HTTP "+r.code()+" · không có chuyển hướng video");
                return location;
            }
        });
    }
    private JSONObject json(HttpUrl url,int max)throws Exception{
        if(BiliPlaySession.isPlay(url)){
            if(playSession==null)playSession=new BiliPlaySession(credential(),this::rawJson,BridgeLog::add);
            return playSession.get(url,max);
        }
        return rawJson(url,max);
    }
    private JSONObject rawJson(HttpUrl url,int max)throws Exception{
        return rawJson(url,max,BiliCookie.api(url)?credential():"","https://www.bilibili.com/");
    }
    private JSONObject rawJson(HttpUrl url,int max,String auth,String referer)throws Exception{
        try(Response r=request(url,auth,referer)){
            if(!r.isSuccessful())throw new IOException(url.host()+" · HTTP "+r.code());
            ResponseBody b=r.body();
            if(b==null||b.contentLength()>max||b.source().request((long)max+1))throw new IOException("Phản hồi quá lớn hoặc rỗng");
            return new JSONObject(b.string());
        }
    }
    BiliFeed.Page feed(BiliFeed.Mode mode,String query,int page)throws Exception{
        if(mode==BiliFeed.Mode.FOLLOWING&&credential().isEmpty())throw new IOException("Đăng nhập Bilibili để xem video đang theo dõi");
        HttpUrl url=BiliFeed.endpoint(mode,query,page);
        if(mode==BiliFeed.Mode.RECOMMEND||mode==BiliFeed.Mode.SEARCH){
            if(wbiKey.isEmpty())wbiKey=BiliWbi.key(rawJson(BiliLogin.NAV,1024*1024));
            url=BiliWbi.sign(url,wbiKey,System.currentTimeMillis()/1000);
        }
        return BiliFeed.parse(mode,rawJson(url,2*1024*1024),page);
    }
    interface Fetcher {JSONObject get(HttpUrl url,int max)throws Exception;}
    static String id(Object raw)throws IOException{
        String id=String.valueOf(raw);if(!id.matches("[1-9][0-9]{0,19}"))throw new IOException("ID video không hợp lệ");return id;
    }
    static JSONObject data(JSONObject result,String step)throws Exception{
        if(result.optInt("code",-1)!=0||result.optJSONObject("data")==null)
            throw new IOException(step+" · API "+result.optInt("code",-1));
        return result.getJSONObject("data");
    }
    static String lang(String name){return name.toLowerCase(Locale.ROOT).replaceFirst("^ai-","").split("[-_]",2)[0];}
    static final class Track{
        final HttpUrl url;final String language,name,verification;
        Track(HttpUrl url,String name,String verification){this.url=url;this.name=name;this.language=lang(name);this.verification=verification;}
    }
    static final class NoTrack extends IOException { NoTrack(){super("Chưa có softsub vi/zh khả dụng");} }
    static Track track(JSONArray tracks,String aid,String cid)throws Exception{
        Track best=null;int score=-1;
        for(int i=0;i<tracks.length();i++){
            JSONObject t=tracks.optJSONObject(i);if(t==null)continue;
            String name=t.optString("lan"),language=lang(name),raw=t.optString("subtitle_url");
            if(!"vi".equals(language)&&!"zh".equals(language)||raw.isEmpty())continue;
            HttpUrl u=HttpUrl.parse(raw.startsWith("//")?"https:"+raw:raw);
            if(u==null||!u.username().isEmpty()||!u.password().isEmpty()||u.port()!=(u.isHttps()?443:80)||
                !(u.host().endsWith(".hdslb.com")||"subtitle.bilibili.com".equals(u.host())))continue;
            u=u.newBuilder().scheme("https").port(443).fragment(null).build();
            Matcher match=SUB_ID.matcher(u.encodedPath());boolean verified=match.find();
            if(verified&&!match.group(1).equals(aid+cid))continue;
            int rank=(verified?10:0)+("vi".equals(language)?2:1);
            if(rank>score){best=new Track(u,name,verified?"url":"query");score=rank;}
        }
        if(best==null)throw new NoTrack();
        return best;
    }
    static JSONArray cues(JSONArray body,double duration)throws Exception{
        List<JSONArray> list=new ArrayList<>();
        if(body==null||body.length()>50000)throw new IOException("Track phụ đề không hợp lệ");
        for(int i=0;i<body.length();i++){
            JSONObject cue=body.optJSONObject(i);if(cue==null)continue;
            double a=cue.optDouble("from",Double.NaN),b=cue.optDouble("to",Double.NaN);
            String text=cue.optString("content").replaceAll("<[^>]*>","").replaceAll("\\s+"," ").trim();
            if(!Double.isFinite(a)||!Double.isFinite(b)||a<0||b<=a||text.isEmpty())continue;
            if(b>duration+2||text.length()>3995)throw new IOException("Timeline hoặc nội dung phụ đề không hợp lệ");
            JSONArray item=new JSONArray().put(a).put(b).put(text);
            String kind=cue.optString("type","").toLowerCase(Locale.ROOT);
            if(MusicCue.isMusic(text)||cue.optBoolean("music",false)||"music".equals(kind)||"lyrics".equals(kind)||"singing".equals(kind))item.put(true);
            list.add(item);
        }
        if(list.isEmpty())throw new IOException("Track không có nội dung");
        list.sort(Comparator.comparingDouble(a->a.optDouble(0)));
        JSONArray result=new JSONArray();for(JSONArray cue:list)result.put(cue);
        return result;
    }
    static List<String> streamUrls(JSONObject o)throws Exception{
        LinkedHashSet<String> urls=new LinkedHashSet<>();
        String raw=o.optString("baseUrl",o.optString("base_url",o.optString("url")));
        addStream(urls,raw);
        for(String key:new String[]{"backupUrl","backup_url"}){
            JSONArray backups=o.optJSONArray(key);
            if(backups!=null)for(int i=0;i<Math.min(8,backups.length())&&urls.size()<4;i++)addStream(urls,backups.optString(i));
        }
        if(urls.isEmpty())throw new IOException("Không có CDN hợp lệ");
        return new ArrayList<>(urls);
    }
    private static void addStream(Set<String> urls,String raw){
        if(raw.startsWith("http://"))raw="https://"+raw.substring(7);
        try{urls.add(NativeMedia.cdn(raw));}catch(Exception ignored){}
    }
    static String stream(JSONObject o)throws Exception{return streamUrls(o).get(0);}
    static int quality(JSONObject o){
        int q=o.optInt("id",0);if(q>0&&q<=127)return q;
        int h=o.optInt("height",0);return h>=2160?120:h>=1440?112:h>=1080?80:h>=720?64:h>=480?32:h>=360?16:0;
    }
    static JSONObject chooseMedia(JSONObject d)throws Exception{
        JSONObject dash=d.optJSONObject("dash");
        if(dash!=null){
            JSONArray videos=dash.optJSONArray("video"), audios=dash.optJSONArray("audio");
            TreeMap<Integer,List<JSONObject>> choices=new TreeMap<>();int firstQuality=0;
            List<JSONObject> audioTracks=new ArrayList<>();
            if(videos!=null)for(int i=0;i<videos.length();i++){JSONObject x=videos.optJSONObject(i);if(x==null)continue;
                try{stream(x);}catch(Exception e){continue;}
                int q=quality(x);if(q<=0)continue;if(firstQuality==0)firstQuality=q;choices.computeIfAbsent(q,k->new ArrayList<>()).add(x);}
            if(audios!=null)for(int i=0;i<audios.length();i++){JSONObject x=audios.optJSONObject(i);if(x==null)continue;
                try{stream(x);}catch(Exception e){continue;}
                audioTracks.add(x);}
            if(choices.isEmpty()||audioTracks.isEmpty())throw new IOException("DASH thiếu video/audio khả dụng");
            // First valid API audio representation is the initial source; keep primary/backup order.
            LinkedHashMap<String,Long> audioRates=new LinkedHashMap<>();
            for(JSONObject a:audioTracks)for(String u:streamUrls(a))audioRates.putIfAbsent(u,a.optLong("bandwidth"));
            List<String> audioUrls=new ArrayList<>(audioRates.keySet());String audio=audioUrls.get(0);
            JSONObject rates=new JSONObject();for(Map.Entry<String,Long> a:audioRates.entrySet())rates.put(a.getKey(),a.getValue());
            JSONArray variants=new JSONArray();JSONObject chosen=null;
            int granted=d.optInt("quality",firstQuality);if(granted<=0)granted=firstQuality;
            Integer q=choices.floorKey(granted);if(q==null)q=choices.firstKey();
            for(Map.Entry<Integer,List<JSONObject>> entry:choices.descendingMap().entrySet()){
                JSONObject rendition=videoVariant(entry.getKey(),entry.getValue(),audio,audioUrls).put("audioRates",rates);
                variants.put(rendition);if(entry.getKey().equals(q))chosen=rendition;
            }
            return new JSONObject(chosen.toString()).put("variants",variants);
        }
        JSONArray durl=d.optJSONArray("durl");
        if(durl!=null&&durl.length()==1)return new JSONObject().put("video",stream(durl.getJSONObject(0))).put("audio","").put("videoUrls",new JSONArray(streamUrls(durl.getJSONObject(0)))).put("qn",d.optInt("quality",0));
        throw new IOException("Không có DASH hoặc MP4 nguyên video");
    }
    // One menu entry per quality, but preserve the server-returned codecs and CDN backups.
    static JSONObject videoVariant(int q,List<JSONObject> entries,String audio,List<String> audioUrls)throws Exception{
        // Do not rank codecs: use the first valid API representation and its backup URLs.
        JSONObject primary=entries.get(0);LinkedHashMap<String,String> sources=new LinkedHashMap<>();
        for(JSONObject v:entries){if(sources.size()>=4)break;for(String u:streamUrls(v)){
            sources.putIfAbsent(u,v.optString("codecs"));if(sources.size()>=4)break;
        }}
        JSONObject codecMap=new JSONObject();for(Map.Entry<String,String> e:sources.entrySet())codecMap.put(e.getKey(),e.getValue());
        return new JSONObject().put("qn",q).put("height",primary.optInt("height")).put("codec",primary.optString("codecs"))
            .put("video",sources.keySet().iterator().next()).put("audio",audio)
            .put("videoUrls",new JSONArray(sources.keySet())).put("videoCodecs",codecMap).put("audioUrls",new JSONArray(audioUrls));
    }
    static String qualityParams(int q,boolean mp4){
        if(q<1||q>127)throw new IllegalArgumentException("Chất lượng không hợp lệ");
        return "&qn="+q+"&fnver=0&fnval="+(mp4?0:16)+"&fourk="+(q>=120?1:0);
    }
    private static JSONObject playExact(Fetcher fetch,String path,boolean pgc,int qn,boolean mp4)throws Exception{
        String params=path+qualityParams(qn,mp4);
        return pgc?pgcResult(fetch.get(pgcApi(params),4*1024*1024),"Luồng Bangumi"):data(fetch.get(api(params),4*1024*1024),"Luồng video");
    }
    private static JSONObject playData(Fetcher fetch,String path,boolean pgc)throws Exception{
        try{return playExact(fetch,path,pgc,80,false);}
        catch(Exception ex){
            if(Thread.currentThread().isInterrupted())throw ex;
            return playExact(fetch,path,pgc,64,false);
        }
    }
    JSONObject refreshMedia(NativeMedia media)throws Exception{return refreshMedia(media,false,127);}
    JSONObject refreshMedia(NativeMedia media,boolean mp4Fallback)throws Exception{return refreshMedia(media,mp4Fallback,80);}
    JSONObject refreshMedia(NativeMedia media,boolean mp4Fallback,int qn)throws Exception{
        boolean pgc=media.route.startsWith("/bangumi/");
        String path=pgc?"player/web/playurl?ep_id="+media.route.substring("/bangumi/play/ep".length())+"&avid="+media.aid+"&cid="+media.cid:"player/playurl?bvid="+media.bvid+"&cid="+media.cid;
        JSONObject d;
        if(mp4Fallback){
            // Ask the ordinary authorized playurl API for a modest single-file stream.
            // Never rewrite signed CDN URLs or bypass account/region/preview restrictions.
            d=playExact(this::json,path,pgc,32,true);
        }else d=playExact(this::json,path,pgc,qn,false);
        if(d.optBoolean("is_drm")||d.optInt("is_drm",0)==1||d.optBoolean("is_preview")||d.optInt("is_preview",0)==1)throw new IOException("Luồng không khả dụng");
        double actual=d.optDouble("timelength",media.duration*1000)/1000;
        if(!media.matches(actual))throw new IOException("Luồng không khớp thời lượng");
        if(mp4Fallback){
            JSONArray parts=d.optJSONArray("durl");if(parts==null||parts.length()!=1)throw new IOException("MP4 nguyên video không khả dụng");
            return chooseMedia(new JSONObject().put("durl",parts).put("quality",d.optInt("quality",32)));
        }
        return chooseMedia(d);
    }
    JSONObject resolve(String share,Consumer<String> progress)throws Exception{
        JSONObject media=resolveMedia(share,progress);return resolveSubtitles(media,this::json,progress);
    }
    JSONObject resolveMedia(String share,Consumer<String> progress)throws Exception{
        HttpUrl u=shareUrl(share);
        if(shortHost(u))progress.accept("Đang mở link rút gọn b23.tv…");
        u=expand(u);
        Matcher pgc=BANGUMI.matcher(u.encodedPath());
        if(pgc.matches())return resolveBangumiMedia(pgc.group(1),pgc.group(2),this::json,progress);
        Video v=video(u);
        progress.accept("Đã xác định video · "+v.id+" · P"+v.part);
        return resolveVideoMedia(v,this::json,progress);
    }
    static JSONObject pgcResult(JSONObject root,String label)throws IOException{
        int code=root.optInt("code",-1);
        JSONObject result=root.optJSONObject("result");
        if(code!=0||result==null)throw new IOException(label+" · API "+code+" · "+root.optString("message","Không khả dụng"));
        return result;
    }
    static HttpUrl pgcApi(String endpoint){return Objects.requireNonNull(HttpUrl.parse("https://api.bilibili.com/pgc/"+endpoint));}
    static JSONObject episode(JSONArray episodes,String ep)throws Exception{
        if(episodes!=null)for(int i=0;i<episodes.length();i++){
            JSONObject item=episodes.optJSONObject(i);
            if(item==null)continue;
            if(ep==null||ep.equals(String.valueOf(item.opt("id"))))return item;
        }
        return null;
    }
    static JSONObject resolveBangumi(String kind,String requested,Fetcher fetch,Consumer<String> progress)throws Exception{
        return resolveSubtitles(resolveBangumiMedia(kind,requested,fetch,progress),fetch,progress);
    }
    static JSONObject resolveBangumiMedia(String kind,String requested,Fetcher fetch,Consumer<String> progress)throws Exception{
        if(!("ss".equals(kind)||"ep".equals(kind)))throw new IOException("Bangumi ID không hợp lệ");
        id(requested);
        progress.accept("Đang lấy danh sách tập Bangumi…");
        JSONObject season=pgcResult(fetch.get(pgcApi("view/web/season?"+("ss".equals(kind)?"season_id=":"ep_id=")+requested),4*1024*1024),"Thông tin Bangumi");
        if("ss".equals(kind)&&!requested.equals(id(season.get("season_id"))))throw new IOException("Bangumi season không khớp");
        String exact="ep".equals(kind)?requested:null;
        JSONObject e=episode(season.optJSONArray("episodes"),exact);
        if(e==null&&exact!=null){
            for(String key:new String[]{"section","sections"}){
                JSONArray groups=season.optJSONArray(key);if(groups==null)continue;
                for(int i=0;i<groups.length()&&e==null;i++){
                    JSONObject g=groups.optJSONObject(i);if(g!=null)e=episode(g.optJSONArray("episodes"),exact);
                }
            }
        }
        if(e==null)throw new IOException("Không tìm thấy tập phim Bangumi");
        String ep=id(e.get("id")),aid=id(e.get("aid")),cid=id(e.get("cid")),bvid=e.getString("bvid");
        if(!bvid.matches("BV[0-9A-Za-z]{10}"))throw new IOException("Bangumi BV không hợp lệ");
        double duration=e.optDouble("duration",-1)/1000.0;
        if(!Double.isFinite(duration)||duration<=0)throw new IOException("Thời lượng Bangumi không hợp lệ");
        progress.accept("Đang lấy luồng Bangumi · ep"+ep);
        JSONObject result=playData(fetch,"player/web/playurl?ep_id="+ep+"&avid="+aid+"&cid="+cid,true);
        if(result.optBoolean("is_drm")||result.optInt("is_drm",0)==1)throw new IOException("Tập có DRM · không hỗ trợ phát");
        if(result.optBoolean("is_preview")||result.optInt("is_preview",0)==1)throw new IOException("Tập chỉ có bản xem thử hoặc cần quyền xem");
        double actual=result.optDouble("timelength",duration*1000)/1000.0;
        if(!Double.isFinite(actual)||Math.abs(actual-duration)>3)throw new IOException("Luồng Bangumi không khớp thời lượng tập (có thể chỉ là bản xem thử)");
        JSONObject media=chooseMedia(result);
        String title=season.optString("title","Bangumi")+" · "+e.optString("title","")+" "+e.optString("long_title","");
        title=TitleRef.normalize(title);
        JSONObject meta=emptyMeta(bvid,aid,cid,1,duration,title).put("ep",ep).put("cover",BiliFeed.cover(e.optString("cover",season.optString("cover",""))));
        return mediaPayload("/bangumi/play/ep"+ep,meta,media);
    }
    static HttpUrl api(String endpoint){return Objects.requireNonNull(HttpUrl.parse(API+endpoint));}
    static JSONObject resolveVideo(Video v,Fetcher fetch,Consumer<String> progress)throws Exception{
        return resolveSubtitles(resolveVideoMedia(v,fetch,progress),fetch,progress);
    }
    static JSONObject resolveVideoMedia(Video v,Fetcher fetch,Consumer<String> progress)throws Exception{
        String selector=v.id.startsWith("av")?"aid="+v.id.substring(2):"bvid="+v.id;
        JSONObject info=data(fetch.get(api("web-interface/view?"+selector),2*1024*1024),"Thông tin video");
        String bvid=info.getString("bvid"),aid=id(info.get("aid"));
        if(!bvid.matches("BV[0-9A-Za-z]{10}")||!(v.id.startsWith("av")?aid.equals(v.id.substring(2)):bvid.equals(v.id)))
            throw new IOException("Video ID không khớp");
        JSONArray pages=info.getJSONArray("pages");
        if(v.part<1||v.part>pages.length())throw new IOException("Không có phần "+v.part);
        JSONObject page=pages.getJSONObject(v.part-1);
        String cid=id(page.get("cid"));double duration=page.getDouble("duration");
        if(!Double.isFinite(duration)||duration<=0)throw new IOException("Thời lượng không hợp lệ");
        String title=TitleRef.normalize(info.optString("title",bvid));
        progress.accept("Đang lấy video/audio · "+bvid+" · P"+v.part);
        JSONObject result=playData(fetch,"player/playurl?bvid="+bvid+"&cid="+cid,false);
        if(result.optBoolean("is_drm")||result.optInt("is_drm",0)==1||result.optBoolean("is_preview")||result.optInt("is_preview",0)==1)throw new IOException("Luồng không khả dụng");
        JSONObject media=chooseMedia(result);
        JSONObject meta=emptyMeta(bvid,aid,cid,v.part,duration,title).put("cover",BiliFeed.cover(info.optString("pic","")));
        return mediaPayload("/video/"+bvid+"/?p="+v.part,meta,media);
    }
    private static JSONObject emptyMeta(String bvid,String aid,String cid,int part,double duration,String title)throws Exception{
        return new JSONObject().put("bvid",bvid).put("aid",aid).put("cid",cid).put("part",part)
            .put("duration",duration).put("expected",duration).put("title",title).put("track","").put("method","none").put("verification","none").put("objectPath","");
    }
    private static JSONObject mediaPayload(String route,JSONObject meta,JSONObject media)throws Exception{
        new NativeMedia("",route,meta,media);
        return new JSONObject().put("route",route).put("source","none").put("metadata",meta).put("cues",new JSONArray()).put("media",media).put("subtitlePending",true);
    }
    JSONObject resolveSubtitles(JSONObject media,Consumer<String> progress)throws Exception{
        return resolveSubtitles(media,this::json,progress);
    }
    static JSONObject resolveSubtitles(JSONObject media,Fetcher fetch,Consumer<String> progress)throws Exception{
        String route=media.getString("route");JSONObject meta=new JSONObject(media.getJSONObject("metadata").toString());
        TrackInfo info=new TrackInfo(meta,route);
        progress.accept("Đang tải phụ đề nền");
        JSONObject dm=data(fetch.get(api("v2/dm/view?type=1&aid="+info.aid+"&oid="+info.cid),2*1024*1024),"Danh sách phụ đề");
        JSONObject subs=dm.optJSONObject("subtitle");JSONArray tracks=subs==null?null:subs.optJSONArray("subtitles");
        Track t=null;
        try{t=track(tracks==null?new JSONArray():tracks,info.aid,info.cid);}catch(NoTrack e){progress.accept("Không có phụ đề · phát nguyên bản");}
        JSONArray lines=t==null?new JSONArray():cues(fetch.get(t.url,8*1024*1024).optJSONArray("body"),info.duration);
        if(lines.length()==0)t=null;
        if(t!=null)meta.put("track",t.name).put("method","dm").put("verification",t.verification).put("objectPath",t.url.encodedPath());
        new TrackInfo(meta,route);
        return new JSONObject(media.toString()).put("source",t==null?"none":t.language).put("metadata",meta).put("cues",lines).put("subtitlePending",false);
    }
    private Response execute(Request req)throws IOException{
        Call call=client.newCall(req);activeCall=call;
        if(deadline>0){long remaining=deadline-android.os.SystemClock.elapsedRealtime();if(remaining<=0)throw new java.io.InterruptedIOException("API fallback quá hạn");call.timeout().timeout(remaining,TimeUnit.MILLISECONDS);}
        if(closed){call.cancel();throw new IOException("Đã hủy");}
        return call.execute();
    }
    @Override public synchronized void close(){if(closed)return;closed=true;NetworkCleanup.close(client,activeCall);}
}
