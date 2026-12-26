package io.nmd29.wvttsbridge;

import java.io.*;
import java.net.*;
import javax.net.ssl.SSLException;
import java.util.*;
import java.util.regex.*;
import java.util.function.Consumer;
import okhttp3.HttpUrl;
import org.json.*;

/** Independent, bounded subtitle discovery. No playback or translation side effects. */
final class BiliSubtitle {
    interface Fetcher { JSONObject get(HttpUrl url,int max)throws Exception; }
    static final int MAX_BODY=8*1024*1024;
    static final int MAX_DOWNLOADS=3;
    static final long NETWORK_BUDGET_MS=22000, API_TIMEOUT_MS=5000, CDN_TIMEOUT_MS=12000;
    private static final Pattern SUB_ID=Pattern.compile("/ai_subtitle/prod/([0-9]+)[a-fA-F0-9]{32}(?:\\.json)?$");
    private static final Pattern TAGS=Pattern.compile("<[^>]*>"), SPACE=Pattern.compile("\\s+");
    static String lang(String name){return name.toLowerCase(Locale.ROOT).replaceFirst("^ai-","").split("[-_]",2)[0];}
    static boolean cdn(HttpUrl u){return u!=null&&u.isHttps()&&u.port()==443&&u.username().isEmpty()&&u.password().isEmpty()&&
        (u.host().endsWith(".hdslb.com")||"subtitle.bilibili.com".equals(u.host()));}
    static final class Status extends IOException {
        final String label;
        Status(String label){super(label);this.label=label;}
    }
    static String error(Throwable e){
        for(Throwable c=e;c!=null;c=c.getCause()){
            if(c instanceof Status)return ((Status)c).label;
            if(c instanceof UnknownHostException)return "DNS";
            if(c instanceof SSLException)return "TLS";
            if(c instanceof SocketTimeoutException||c instanceof InterruptedIOException)return "timeout/hủy";
            if(c instanceof ConnectException)return "kết nối";
            if(c instanceof JSONException)return "JSON không hợp lệ";
        }
        return e instanceof IllegalArgumentException?"dữ liệu không hợp lệ":e instanceof IOException?"I/O":e.getClass().getSimpleName();
    }
    static final class Track{
        final HttpUrl url;final String language,name,verification;
        Track(HttpUrl url,String name,String verification){this.url=url;this.name=name;this.language=lang(name);this.verification=verification;}
    }
    static List<Track> tracks(JSONArray tracks,String aid,String cid)throws Exception{
        List<Track> found=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<tracks.length();i++){
            JSONObject t=tracks.optJSONObject(i);if(t==null)continue;
            String name=t.optString("lan"),language=lang(name);
            if(!"vi".equals(language)&&!"zh".equals(language))continue;
            for(String field:new String[]{"subtitle_url","subtitle_url_v2"}){
            String raw=t.optString(field);if(raw.isEmpty())continue;
            HttpUrl u=HttpUrl.parse(raw.startsWith("//")?"https:"+raw:raw);
            if(u==null||!u.username().isEmpty()||!u.password().isEmpty()||u.port()!=(u.isHttps()?443:80)||
                !(u.host().endsWith(".hdslb.com")||"subtitle.bilibili.com".equals(u.host())))continue;
            u=u.newBuilder().scheme("https").port(443).fragment(null).build();
            Matcher match=SUB_ID.matcher(u.encodedPath());boolean verified=match.find();
            if(verified&&!match.group(1).equals(aid+cid))continue;
            if(name.length()<=100&&u.encodedPath().length()<=1000&&seen.add(name+"\n"+u))found.add(new Track(u,name,verified?"url":"query"));
        }
        }
        found.sort(Comparator.comparingInt((Track t)->(t.verification.equals("url")?10:0)+("vi".equals(t.language)?2:1)).reversed());
        return found;
    }
    static JSONArray cues(JSONArray body,double duration)throws Exception{
        return cues(body,duration,x->{});
    }
    static JSONArray cues(JSONArray body,double duration,Consumer<String> log)throws Exception{
        List<JSONArray> list=new ArrayList<>();
        if(body==null||body.length()>50000)throw new Status("body phụ đề thiếu/quá lớn");
        if(!Double.isFinite(duration)||duration<=0)throw new Status("thời lượng video không hợp lệ");
        int dropped=0,clamped=0,outside=0;
        for(int i=0;i<body.length();i++){
            JSONObject cue=body.optJSONObject(i);if(cue==null){dropped++;continue;}
            double a=cue.optDouble("from",Double.NaN),b=cue.optDouble("to",Double.NaN);
            Object content=cue.opt("content");if(!(content instanceof String)){dropped++;continue;}
            String text=SPACE.matcher(TAGS.matcher((String)content).replaceAll("")).replaceAll(" ").trim();
            if(!Double.isFinite(a)||!Double.isFinite(b)||a<0||b<=a||text.isEmpty()||text.length()>3995){dropped++;continue;}
            if(a>=duration){dropped++;outside++;continue;}
            if(b>duration){b=duration;clamped++;}
            JSONArray item=new JSONArray().put(a).put(b).put(text);
            String kind=cue.optString("type","").toLowerCase(Locale.ROOT);
            if(cue.optBoolean("music",false)||"music".equals(kind)||"lyrics".equals(kind)||"singing".equals(kind))item.put(true);
            list.add(item);
        }
        log.accept("Phụ đề cue · "+body.length()+" gốc · "+list.size()+" hợp lệ · "+dropped+" bỏ ("+outside+" ngoài video) · "+clamped+" clamp");
        if(list.isEmpty())throw new Status("track rỗng");
        list.sort(Comparator.comparingDouble(a->a.optDouble(0)));
        JSONArray result=new JSONArray();for(JSONArray cue:list)result.put(cue);
        return result;
    }
    private static HttpUrl api(String path){return Objects.requireNonNull(HttpUrl.parse("https://api.bilibili.com/x/"+path));}
    private static JSONObject data(JSONObject root)throws Exception{
        int code=root.optInt("code",-1);
        if(code!=0)throw new Status("API "+code);
        JSONObject data=root.optJSONObject("data");
        if(data==null)throw new Status("thiếu data");
        return data;
    }
    private static JSONArray catalogue(JSONObject data)throws Exception{
        JSONObject sub=data.optJSONObject("subtitle");
        if(sub==null)return new JSONArray();
        JSONArray tracks=sub.optJSONArray("subtitles");
        if(tracks==null&&sub.has("subtitles")&&!sub.isNull("subtitles"))throw new Status("catalogue sai cấu trúc");
        return tracks==null?new JSONArray():tracks;
    }
    static JSONObject result(JSONObject media,JSONObject evidence,String source,JSONArray lines)throws Exception{
        JSONObject meta=new JSONObject(media.getJSONObject("metadata").toString());
        for(String key:new String[]{"track","method","verification","objectPath"})meta.put(key,evidence.getString(key));
        new TrackInfo(meta,media.getString("route"));
        return new JSONObject(media.toString()).put("source",source).put("metadata",meta).put("cues",lines).put("subtitlePending",false);
    }
    private static HttpUrl catalogueUrl(String method,TrackInfo info,JSONObject meta,Fetcher fetch,String knownKey)throws Exception{
        if(method.equals("dm"))return api("v2/dm/view?type=1&aid="+info.aid+"&oid="+info.cid);
        HttpUrl.Builder b=api(method.equals("wbi")?"player/wbi/v2":"player/v2").newBuilder()
            .addQueryParameter("bvid",info.bvid).addQueryParameter("cid",info.cid);
        String ep=meta.optString("ep","");
        if(!ep.isEmpty())b.addQueryParameter("aid",info.aid).addQueryParameter("ep_id",ep);
        HttpUrl url=b.build();
        if(method.equals("wbi")){
            String key=knownKey.length()==32?knownKey:BiliWbi.key(fetch.get(api("web-interface/nav"),1024*1024));
            url=BiliWbi.sign(url,key,System.currentTimeMillis()/1000);
        }
        return url;
    }
    /** Explicit diagnostics: every catalogue tested independently; never writes cache. */
    static void probe(JSONObject media,Fetcher fetch,Consumer<String> log)throws Exception{probe(media,fetch,log,false);}
    static void probe(JSONObject media,Fetcher fetch,Consumer<String> log,boolean download)throws Exception{
        Map<String,Track> urls=new LinkedHashMap<>();
        JSONObject meta=media.getJSONObject("metadata");
        TrackInfo info=new TrackInfo(meta,media.getString("route"));
        log.accept(info.bvid+" · P"+info.part+" · CID "+info.cid);
        String key="";
        long start=System.nanoTime();
        try{
            JSONObject nav=fetch.get(api("web-interface/nav"),1024*1024);
            key=BiliWbi.key(nav);
            log.accept("nav · API "+nav.optInt("code",-1)+" · khóa WBI hợp lệ · "+ms(start)+" ms");
        }catch(Exception e){log.accept("nav · "+error(e)+" · "+ms(start)+" ms");}
        for(String method:new String[]{"wbi","player","dm"}){
            String name=method.equals("wbi")?"/x/player/wbi/v2":method.equals("player")?"/x/player/v2":"/x/v2/dm/view";
            start=System.nanoTime();
            if(method.equals("wbi")&&key.isEmpty()){
                log.accept(name+" · bỏ qua: thiếu khóa WBI");
                continue;
            }
            try{
                JSONObject player=data(fetch.get(catalogueUrl(method,info,meta,fetch,key),2*1024*1024));
                JSONArray catalog=catalogue(player);
                boolean login=player.optBoolean("need_login_subtitle",false)||player.optInt("need_login_subtitle",0)==1;
                boolean present=player.optJSONObject("subtitle")!=null&&player.getJSONObject("subtitle").optJSONArray("subtitles")!=null;
                List<Track> valid=tracks(catalog,info.aid,info.cid);
                Set<String> languages=new TreeSet<>();
                for(Track track:valid){languages.add(track.language);urls.putIfAbsent(track.url.toString(),track);}
                log.accept(name+" · API 0 · "+ms(start)+" ms\n"+
                    (present?catalog.length()+" track · "+valid.size()+" URL vi/zh hợp lệ"+(languages.isEmpty()?"":" ("+String.join(", ",languages)+")"):"Thiếu catalogue phụ đề")+
                    (login?" · cần đăng nhập":""));
            }catch(Exception e){log.accept(name+" · "+error(e)+" · "+ms(start)+" ms");}
        }
        if(download){
            int count=0;
            for(Track t:urls.values()){
                if(count++>=MAX_DOWNLOADS)break;
                start=System.nanoTime();
                try{
                    JSONObject json=fetch.get(t.url,MAX_BODY);
                    JSONArray body=json.optJSONArray("body");
                    if(body==null&&json.optJSONObject("data")!=null)body=json.getJSONObject("data").optJSONArray("body");
                    JSONArray lines=cues(body,info.duration);
                    log.accept("CDN · "+t.language+" · "+lines.length()+" cue hợp lệ · "+ms(start)+" ms");
                }catch(Exception e){log.accept("CDN · "+t.language+" · "+error(e)+" · "+ms(start)+" ms");}
            }
            log.accept("Hoàn tất · đã thử tải CDN (tối đa 3 URL) · không ghi cache.");
        }else log.accept("Hoàn tất · chỉ kiểm tra API và URL phụ đề, chưa tải nội dung CDN.");
    }
    static JSONObject resolve(JSONObject media,Fetcher fetch,Consumer<String> log)throws Exception{return resolve(media,fetch,log,"");}
    static JSONObject resolve(JSONObject media,Fetcher fetch,Consumer<String> log,String knownKey)throws Exception{
        JSONObject meta=new JSONObject(media.getJSONObject("metadata").toString());
        TrackInfo info=new TrackInfo(meta,media.getString("route"));
        log.accept("Phụ đề · CID "+info.cid+" · P"+info.part);
        boolean empty=false,login=false,failedTrack=false,wbiCatalogue=false;
        String failure="không có catalogue hợp lệ",trackFailure="track không khả dụng";
        Set<String> tried=new HashSet<>();
        int downloads=0;
        for(String method:new String[]{"wbi","player","dm"}){
            // Legacy player is a compatibility path for WBI API/schema errors, not a second
            // copy of an already valid catalogue. Public DM can expose additional AI tracks.
            if(method.equals("player")&&wbiCatalogue){log.accept("Phụ đề player · bỏ qua (WBI đã có catalogue)");continue;}
            long start=System.nanoTime();
            try{
                HttpUrl url=catalogueUrl(method,info,meta,fetch,knownKey);
                JSONObject player=data(fetch.get(url,2*1024*1024));
                JSONArray catalog=catalogue(player);
                boolean needsLogin=player.optBoolean("need_login_subtitle",false)||player.optInt("need_login_subtitle",0)==1;
                login|=needsLogin;
                List<Track> candidates=tracks(catalog,info.aid,info.cid);
                boolean present=player.optJSONObject("subtitle")!=null&&player.getJSONObject("subtitle").optJSONArray("subtitles")!=null;
                if(method.equals("wbi"))wbiCatalogue=present;
                log.accept("Phụ đề "+method+" · API 0 · "+catalog.length()+" track / "+candidates.size()+" vi/zh · "+ms(start)+" ms"+(needsLogin?" · cần đăng nhập":""));
                if(candidates.isEmpty()){
                    // An advertised vi/zh track with an unusable URL is not authoritative absence.
                    boolean advertised=false;
                    for(int i=0;i<catalog.length();i++){JSONObject t=catalog.optJSONObject(i);if(t!=null&&Arrays.asList("vi","zh").contains(lang(t.optString("lan"))))advertised=true;}
                    if(advertised){failedTrack=true;trackFailure="track vi/zh thiếu URL hợp lệ";}
                    else if(!needsLogin&&present)empty=true;
                }
                for(Track t:candidates){
                    // Limit worst-case requests; don't retry exactly the same failed signed URL from another catalogue.
                    if(downloads>=MAX_DOWNLOADS||!tried.add(t.url.toString()))continue;
                    downloads++;long dl=System.nanoTime();
                    try{
                        JSONObject json=fetch.get(t.url,MAX_BODY);
                        JSONArray body=json.optJSONArray("body");
                        if(body==null&&json.optJSONObject("data")!=null)body=json.getJSONObject("data").optJSONArray("body");
                        JSONArray lines=cues(body,info.duration,log);
                        meta.put("track",t.name).put("method",method).put("verification",t.verification).put("objectPath",t.url.encodedPath());
                        JSONObject result=result(media,meta,t.language,lines);
                        log.accept("Phụ đề CDN · "+t.language+" · "+lines.length()+" cue · "+ms(dl)+" ms");
                        return result;
                    }catch(Exception e){failedTrack=true;trackFailure=error(e);log.accept("Phụ đề CDN · "+t.language+" · "+trackFailure+" · "+ms(dl)+" ms");}
                }
            }catch(Exception e){failure=error(e);log.accept("Phụ đề "+method+" · "+failure+" · "+ms(start)+" ms");}
        }
        if(failedTrack||login||!empty)throw new Status(login?"cần đăng nhập hoặc track không khả dụng":failedTrack?trackFailure:failure);
        log.accept("Không có phụ đề vi/zh · phát nguyên bản");
        return result(media,media.getJSONObject("metadata"),"none",new JSONArray());
    }
    private static long ms(long start){return (System.nanoTime()-start)/1000000;}
}
