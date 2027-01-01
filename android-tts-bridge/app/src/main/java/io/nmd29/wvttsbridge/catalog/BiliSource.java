package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.subtitle_asr.BiliSubtitle;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.infrastructure.NetworkCleanup;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import io.nmd29.wvttsbridge.playback.StreamQuality;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleCache;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleStatus;
import io.nmd29.wvttsbridge.history_storage.TitleRef;
import io.nmd29.wvttsbridge.subtitle_asr.TrackInfo;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import okhttp3.*;
import org.json.*;

/** Resolves public Bilibili links into the same validated payload as /open. */
public final class BiliSource implements AutoCloseable {
    private static final String API="https://api.bilibili.com/x/";
    private static final String WEB_UA="Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    
    private static final Pattern LINK=Pattern.compile("https?://[^\\s<>\\u3000【】（）\\[\\]\"，。；、]+",Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO=Pattern.compile("^/(?:[a-z]{2}(?:-[A-Za-z]{2})?/)?video/(BV[0-9A-Za-z]{10}|av[0-9]{1,20})/?$");
    private static final Pattern BANGUMI=Pattern.compile("^/(?:[a-z]{2}(?:-[A-Za-z]{2})?/)?bangumi/play/(ss|ep)([1-9][0-9]{0,19})/?$");
    private final OkHttpClient client;
    private final long deadline;
    private long subtitleDeadline;
    private boolean subtitleProbe;
    private static final OkHttpClient POOL_CLIENT=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
    private static OkHttpClient client(boolean bounded){return POOL_CLIENT.newBuilder().dispatcher(new Dispatcher()).connectTimeout(bounded?2500:12000,TimeUnit.MILLISECONDS)
        .readTimeout(bounded?2500:15000,TimeUnit.MILLISECONDS).callTimeout(bounded?5000:25000,TimeUnit.MILLISECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();}
    private volatile boolean closed;
    private volatile Call activeCall;
    private final android.content.Context accountContext;
    private final SessionTrace trace;
    private String cookie=null,wbiKey="";
    private static volatile GuestIdentity guestIdentity;
    private static final class GuestIdentity {
        final String header;final long until;
        GuestIdentity(String h,long now){header=h;until=now+24L*60*60*1000;}
    }
    private String deviceCookie(String auth)throws Exception{
        if(BiliCookie.hasDevice(auth))return auth;
        long now=System.currentTimeMillis();GuestIdentity guest=guestIdentity;
        if(guest==null||guest.until<=now){
            HttpUrl finger=Objects.requireNonNull(HttpUrl.parse("https://api.bilibili.com/x/frontend/finger/spi"));
            JSONObject body=readJsonResponse(finger,1024*1024,"",BiliPlaySession.REFERER);
            JSONObject d=data(body,"Phiên khách Bilibili");
            guest=new GuestIdentity(BiliCookie.guest(d.optString("b_3"),d.optString("b_4"),now/1000),now);
            guestIdentity=guest;
            BridgeLog.add("Bilibili · đã khởi tạo phiên khách BUVID");
        }
        return BiliCookie.withDevice(auth,guest.header);
    }
    private BiliPlaySession session(){
        if(playSession==null)playSession=new BiliPlaySession(credential(),this::rawJson,BridgeLog::add);
        return playSession;
    }
    private BiliPlaySession playSession;
    public BiliSource(){accountContext=null;trace=SessionTrace.OFF;deadline=0;client=client(false);}
    public BiliSource(android.content.Context c){this(c,SessionTrace.OFF);}
    public BiliSource(android.content.Context c,SessionTrace trace){this(c,trace,0);}
    public BiliSource(android.content.Context c,SessionTrace trace,long deadline){accountContext=c.getApplicationContext();this.trace=trace;this.deadline=deadline;client=client(deadline>0); }
    private String credential(){
        if(cookie==null){
            cookie="";
            if(accountContext!=null)try{cookie=BiliAccountStore.read(accountContext);}catch(Exception e){BridgeLog.add("Bilibili · không đọc được phiên, dùng khách");}
        }
        return cookie;
    }
    public static final class Video {
        public final String id; public final int part;
        public Video(String id,int part){this.id=id;this.part=part;}
    }
    public static HttpUrl shareUrl(String input)throws IOException {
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
    public static boolean videoHost(HttpUrl u){return Arrays.asList("www.bilibili.com","m.bilibili.com","bilibili.com").contains(u.host());}
    public static Video video(HttpUrl u)throws IOException {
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
        boolean space=BiliCookie.api(url)&&"/x/space/wbi/arc/search".equals(url.encodedPath());
        boolean community=space||BiliLibrary.isEndpoint(url)||BiliCookie.api(url)&&(url.encodedPath().equals("/x/relation")||url.encodedPath().equals("/x/relation/stat")||url.encodedPath().equals("/x/relation/followings")||url.encodedPath().startsWith("/x/v2/reply"));
        Request.Builder req=new Request.Builder().url(url).header("User-Agent",community?WEB_UA:BiliCookie.api(url)?BiliPlaySession.API_UA:BiliLogin.UA)
            .header("Referer",referer).header("Accept",BiliCookie.api(url)?"*/*":shortHost(url)?"text/html":"application/json");
        if(space){req.header("Origin","https://space.bilibili.com");req.header("Referer","https://space.bilibili.com/"+BiliCommunity.mid(url.queryParameter("mid"))+"/");}
        else if(BiliCookie.api(url)&&!community)req.header("env","prod").header("app-key","android64").header("x-bili-aurora-zone","sh001");
        if(!auth.isEmpty())req.header("Cookie",auth);
        trace.inc(url.encodedPath().endsWith("/playurl")?SessionTrace.Count.PLAYURL:SessionTrace.Count.OTHER_HTTP);
        return execute(req.build());
    }
    public interface RedirectFetcher { String location(HttpUrl url)throws IOException; }
    public static HttpUrl expand(HttpUrl u,RedirectFetcher fetch)throws IOException{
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
    public HttpUrl expand(HttpUrl u)throws IOException{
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
            return session().get(url,max);
        }
        if(playSession!=null&&BiliCookie.api(url))return rawJson(url,max,playSession.auth(),BiliPlaySession.REFERER);
        return rawJson(url,max);
    }
    private JSONObject rawJson(HttpUrl url,int max)throws Exception{
        return rawJson(url,max,BiliCookie.api(url)?credential():"",BiliPlaySession.REFERER);
    }
    private JSONObject rawJson(HttpUrl url,int max,String auth,String referer)throws Exception{
        return readJsonResponse(url,max,BiliCookie.api(url)?deviceCookie(auth):"",referer);
    }
    private JSONObject readJsonResponse(HttpUrl url,int max,String auth,String referer)throws Exception{
        try(Response r=request(url,auth,referer)){
            if(!r.isSuccessful())throw new IOException(url.host()+" · HTTP "+r.code());
            ResponseBody b=r.body();
            if(b==null||b.contentLength()>max||b.source().request((long)max+1))throw new IOException("Phản hồi quá lớn hoặc rỗng");
            return new JSONObject(b.string());
        }
    }
    public BiliFeed.Page feed(BiliFeed.Mode mode,String query,int page)throws Exception{
        if(mode==BiliFeed.Mode.FOLLOWING&&credential().isEmpty())throw new IOException("Đăng nhập Bilibili để xem video đang theo dõi");
        HttpUrl url=BiliFeed.endpoint(mode,query,page);
        if(mode==BiliFeed.Mode.RECOMMEND||mode==BiliFeed.Mode.SEARCH){
            if(wbiKey.isEmpty())wbiKey=feedKey();
            url=BiliWbi.sign(url,wbiKey,System.currentTimeMillis()/1000);
        }
        return BiliFeed.parse(mode,rawJson(url,2*1024*1024),page);
    }
    private String libraryUid()throws IOException{
        String uid=BiliCookie.value(credential(),"DedeUserID");if(!uid.matches("[1-9][0-9]{0,19}"))throw new IOException("Bilibili · cần đăng nhập");
        return uid;
    }
    List<BiliLibrary.Folder> libraryFolders()throws Exception{
        return BiliLibrary.parseFolders(rawJson(BiliLibrary.folders(libraryUid()),1024*1024));
    }
    public BiliFeed.Page library(BiliLibrary.Mode mode,String folder,int page)throws Exception{
        return BiliLibrary.parse(mode,folder,rawJson(BiliLibrary.videos(mode,libraryUid(),folder,page),2*1024*1024),page);
    }
    String resolveSocialAid(String bvid)throws Exception{
        if(!bvid.matches("BV[0-9A-Za-z]{10}"))throw new IOException("Video không hợp lệ");
        JSONObject info=data(json(api("web-interface/view?bvid="+bvid),2*1024*1024),"Thông tin video");
        if(!bvid.equals(info.getString("bvid")))throw new IOException("Video ID không khớp");
        return id(info.get("aid"));
    }
    void addWatchLater(String bvid,String expected)throws Exception{
        if(accountContext==null||!expected.equals(BiliAccountStore.feedScope(accountContext)))throw new IOException("Phiên thay đổi");
        String auth=credential(),csrf=BiliCookie.value(auth,"bili_jct");
        if(auth.isEmpty()||csrf.isEmpty())throw new IOException("Cần đăng nhập lại");
        Request req=BiliLibrary.watchLaterAdd(bvid,csrf).newBuilder().header("Cookie",deviceCookie(auth)).header("User-Agent",WEB_UA)
            .header("Origin","https://www.bilibili.com").header("Referer","https://www.bilibili.com/video/"+bvid+"/").build();
        if(!expected.equals(BiliAccountStore.feedScope(accountContext)))throw new IOException("Phiên thay đổi");
        socialResponse(req);
        if(!expected.equals(BiliAccountStore.feedScope(accountContext)))throw new IOException("Phiên thay đổi");
    }
    SocialProvider.Post socialPost(String aid)throws Exception{
        aid=id(aid);String uid=libraryUid();
        Boolean liked=null,saved=null;
        List<SocialProvider.Folder> folders=new ArrayList<>();
        try{
            JSONObject state=rawJson(BiliCommunity.api("/x/web-interface/archive/has/like").addQueryParameter("aid",aid).build(),65536);
            int value=state.optInt("data",-1);if(state.optInt("code",-1)==0&&(value==0||value==1))liked=value==1;
        }catch(Exception ignored){}
        try{
            JSONObject state=data(rawJson(BiliCommunity.api("/x/v3/fav/folder/created/list-all").addQueryParameter("up_mid",uid)
                .addQueryParameter("type","2").addQueryParameter("rid",aid).build(),1024*1024),"Thư mục");
            JSONArray list=state.optJSONArray("list");Set<String> seen=new HashSet<>();
            if(list!=null&&list.length()<=200){
                boolean valid=true;for(int i=0;i<list.length();i++){
                    JSONObject row=list.optJSONObject(i);if(row==null){valid=false;break;}
                    String folder=row.optString("id"),title=BiliFeed.clean(row.optString("title"));int flag=row.optInt("fav_state",-1);
                    if(!folder.matches("[1-9][0-9]{0,19}")||!uid.equals(row.optString("mid",uid))||title.isEmpty()||!seen.add(folder)||(flag!=0&&flag!=1)){valid=false;break;}
                    folders.add(new SocialProvider.Folder(folder,title,flag==1));
                }
                if(valid){saved=false;for(SocialProvider.Folder folder:folders)if(folder.selected)saved=true;}else folders.clear();
            }else if(state.optInt("count",-1)==0)saved=false;
        }catch(Exception ignored){}
        return new SocialProvider.Post(liked,saved,folders);
    }
    SocialProvider.Post changeSocialPost(SocialProvider.Kind kind,String aid,boolean on,String folder,String expected)throws Exception{
        aid=id(aid);if(accountContext==null||!expected.equals(BiliAccountStore.feedScope(accountContext)))throw new IOException("Phiên thay đổi");
        String auth=credential(),csrf=BiliCookie.value(auth,"bili_jct");if(auth.isEmpty()||csrf.isEmpty())throw new IOException("Cần đăng nhập lại");
        SocialProvider.Post before=socialPost(aid);
        FormBody.Builder form=new FormBody.Builder().add("csrf",csrf);String path;
        if(kind==SocialProvider.Kind.LIKE){
            if(before.liked==null)throw new IOException("Chưa xác minh trạng thái");
            if(before.liked==on)return before;
            path="/x/web-interface/archive/like";form.add("aid",aid).add("like",on?"1":"2");
        }else if(kind==SocialProvider.Kind.SAVE){
            SocialProvider.Folder choice=null;for(SocialProvider.Folder item:before.folders)if(item.id.equals(folder))choice=item;
            if(choice==null)throw new IOException("Thư mục không hợp lệ");if(choice.selected==on)return before;
            path="/x/v3/fav/resource/deal";form.add("rid",aid).add("type","2").add(on?"add_media_ids":"del_media_ids",folder);
        }else throw new IOException("Thao tác không hỗ trợ");
        HttpUrl url=BiliCommunity.api(path).build();if(!BiliCookie.api(url)||!expected.equals(BiliAccountStore.feedScope(accountContext)))throw new IOException("Phiên thay đổi");
        Request req=new Request.Builder().url(url).post(form.build()).header("Cookie",deviceCookie(auth)).header("User-Agent",WEB_UA)
            .header("Origin","https://www.bilibili.com").header("Referer","https://www.bilibili.com/video/av"+aid+"/").build();
        socialResponse(req);
        if(!expected.equals(BiliAccountStore.feedScope(accountContext)))throw new IOException("Phiên thay đổi");
        SocialProvider.Post after=socialPost(aid);
        if(kind==SocialProvider.Kind.LIKE&&Boolean.valueOf(on).equals(after.liked))return after;
        if(kind==SocialProvider.Kind.SAVE)for(SocialProvider.Folder item:after.folders)if(item.id.equals(folder)&&item.selected==on)return after;
        throw new IOException("Chưa xác nhận tương tác");
    }
    private void socialResponse(Request req)throws Exception{
        try(Response r=execute(req)){
            if(!r.isSuccessful())throw new IOException("Tương tác · HTTP "+r.code());
            ResponseBody b=r.body();if(b==null||b.contentLength()>1024*1024||b.source().request(1024*1024+1L))throw new IOException("Phản hồi không hợp lệ");
            JSONObject result=new JSONObject(b.string());if(result.optInt("code",-1)!=0)throw new IOException("Tương tác · API "+result.optInt("code",-1));
        }
    }
    long followers(String mid)throws Exception{
        HttpUrl url=BiliCommunity.api("/x/relation/stat").addQueryParameter("vmid",BiliCommunity.mid(mid)).build();
        return BiliCommunity.followers(rawJson(url,65536,"",BiliPlaySession.REFERER),mid);
    }
    CatalogPort.Page followedChannels(int page)throws Exception{
        String auth=credential(),uid=BiliCookie.value(auth,"DedeUserID");
        if(auth.isEmpty()||!uid.matches("[1-9][0-9]{0,19}"))throw new IOException("Bilibili · cần đăng nhập");
        return BiliCommunity.followingPage(rawJson(BiliCommunity.following(uid,page),1024*1024,auth,
            "https://space.bilibili.com/"+uid+"/fans/follow"),uid,page);
    }
    BiliFeed.Page channelVideos(String mid,int page)throws Exception{
        HttpUrl url=BiliCommunity.channel(mid,page);
        if(wbiKey.isEmpty())wbiKey=BiliWbi.key(rawJson(BiliLogin.NAV,1024*1024));
        return BiliCommunity.channelPage(rawJson(BiliWbi.sign(url,wbiKey,System.currentTimeMillis()/1000),2*1024*1024),page,mid);
    }
    public BiliCommunity.Comments replies(String aid,String root,int page)throws Exception{
        return BiliCommunity.replyPage(rawJson(BiliCommunity.replies(aid,root,page),2*1024*1024),aid,root,page);
    }
    public BiliCommunity.Comments comments(String aid,int page,String cursor,boolean newest)throws Exception{
        boolean loggedIn=!credential().isEmpty();
        return BiliCommunity.commentPage(rawJson(BiliCommunity.comments(aid,page,cursor,loggedIn,newest),2*1024*1024),aid,page,cursor,loggedIn);
    }
    int followStatus(String mid)throws Exception{
        if(credential().isEmpty())throw new IOException("Đăng nhập Bilibili để theo dõi");
        if(mid.equals(BiliCookie.value(credential(),"DedeUserID")))return -2;
        return BiliCommunity.relationState(rawJson(BiliCommunity.relation(mid),1024*1024,credential(),"https://space.bilibili.com/"+BiliCommunity.mid(mid)+"/dynamic"),mid);
    }
    void followChannel(String mid,boolean follow,String expectedScope)throws Exception{
        if(accountContext==null||!expectedScope.equals(BiliAccountStore.feedScope(accountContext)))throw new IOException("Phiên đã thay đổi");
        String auth=credential(),csrf=BiliCookie.value(auth,"bili_jct");
        if(auth.isEmpty()||csrf.isEmpty())throw new IOException("Cần đăng nhập lại Bilibili (thiếu CSRF)");
        if(mid.equals(BiliCookie.value(auth,"DedeUserID")))throw new IOException("Đây là kênh của bạn");
        HttpUrl url=BiliCommunity.modify();
        if(!BiliCookie.api(url))throw new IOException("API không hợp lệ");
        FormBody body=new FormBody.Builder().add("fid",BiliCommunity.mid(mid)).add("act",follow?"1":"2")
            .add("re_src","11").add("gaia_source","web_main").add("spmid","333.1387")
            .add("extend_content",new JSONObject().put("entity","user").put("entity_id",new java.math.BigInteger(mid)).put("fp",WEB_UA).toString())
            .add("csrf",csrf).build();
        Request req=new Request.Builder().url(url).post(body).header("Cookie",deviceCookie(auth))
            .header("User-Agent",WEB_UA).header("Origin","https://space.bilibili.com")
            .header("Referer","https://space.bilibili.com/"+mid+"/dynamic").build();
        if(!expectedScope.equals(BiliAccountStore.feedScope(accountContext)))throw new IOException("Phiên đã thay đổi");
        try(Response r=execute(req)){
            if(!r.isSuccessful())throw new IOException("Theo dõi · HTTP "+r.code());
            ResponseBody b=r.body();if(b==null||b.contentLength()>1024*1024||b.source().request(1024*1024+1L))throw new IOException("Phản hồi theo dõi không hợp lệ");
            JSONObject result=new JSONObject(b.string());if(result.optInt("code",-1)!=0)throw new IOException("Theo dõi · API "+result.optInt("code",-1));
            FeedCache.markFollowingChanged(accountContext,expectedScope);
        }
    }
    public interface Fetcher {JSONObject get(HttpUrl url,int max)throws Exception;}
    public static String id(Object raw)throws IOException{
        String id=String.valueOf(raw);if(!id.matches("[1-9][0-9]{0,19}"))throw new IOException("ID video không hợp lệ");return id;
    }
    public static JSONObject data(JSONObject result,String step)throws Exception{
        if(result.optInt("code",-1)!=0||result.optJSONObject("data")==null)
            throw new IOException(step+" · API "+result.optInt("code",-1));
        return result.getJSONObject("data");
    }
    public static String lang(String name){return name.toLowerCase(Locale.ROOT).replaceFirst("^ai-","").split("[-_]",2)[0];}
    public static final class Track{
        public final HttpUrl url;public final String language,name,verification;
        public Track(HttpUrl url,String name,String verification){this.url=url;this.name=name;this.language=lang(name);this.verification=verification;}
    }
    public static final class NoTrack extends IOException { public NoTrack(){super("Chưa có softsub vi/zh khả dụng");} }
    public static Track track(JSONArray tracks,String aid,String cid)throws Exception{
        List<BiliSubtitle.Track> found=BiliSubtitle.tracks(tracks,aid,cid);
        if(found.isEmpty())throw new NoTrack();
        BiliSubtitle.Track t=found.get(0);return new Track(t.url,t.name,t.verification);
    }
    public static JSONArray cues(JSONArray body,double duration)throws Exception{return BiliSubtitle.cues(body,duration);}
    /** 0.8.1: exactly one primary URL from a representation, never a CDN backup. */
    public static String stream(JSONObject o)throws Exception{
        String raw=o.optString("baseUrl",o.optString("base_url",o.optString("url")));
        if(raw.startsWith("http://"))raw="https://"+raw.substring(7);
        return NativeMedia.cdn(raw);
    }
    public static int quality(JSONObject o){
        int q=o.optInt("id",0);return q>0&&q<=127?q:0;
    }
    static boolean prefer(JSONObject x,JSONObject y){
        boolean avc=x.optString("codecs").startsWith("avc"),old=y.optString("codecs").startsWith("avc");
        return avc!=old?avc:x.optLong("bandwidth")<y.optLong("bandwidth");
    }
    private static boolean multiDurl(JSONObject result){
        JSONArray parts=result.optJSONArray("durl");return parts!=null&&parts.length()>1;
    }
    /** API order is authoritative when supplied; never silently skip or duplicate a segment. */
    private static JSONArray orderedDurl(JSONArray input)throws IOException{
        if(input.length()>128)throw new IOException("Quá nhiều đoạn DURL");
        boolean numbered=false;for(int i=0;i<input.length();i++){JSONObject item=input.optJSONObject(i);if(item==null)throw new IOException("Đoạn DURL không hợp lệ");numbered|=item.has("order");}
        if(!numbered)return input;
        JSONObject[] ordered=new JSONObject[input.length()];
        for(int i=0;i<input.length();i++){
            JSONObject item=input.optJSONObject(i);int order=item.optInt("order",0);
            if(order<1||order>ordered.length||ordered[order-1]!=null)throw new IOException("Thứ tự DURL thiếu hoặc trùng");
            ordered[order-1]=item;
        }
        JSONArray result=new JSONArray();for(JSONObject item:ordered)result.put(item);return result;
    }
    private static double segmentDuration(JSONObject part)throws IOException{
        double length=part.optDouble("length",Double.NaN)/1000;
        if(!Double.isFinite(length)||length<=0||length>86400)throw new IOException("DURL thiếu thời lượng đoạn");
        return length;
    }
    public static JSONObject chooseMedia(JSONObject d)throws Exception{return chooseMedia(d,StreamQuality.requestQn(StreamQuality.AUTO));}
    public static JSONObject chooseMedia(JSONObject d,int requested)throws Exception{
        JSONObject dash=d.optJSONObject("dash");
        if(dash!=null&&!multiDurl(d)){
            JSONArray videos=dash.optJSONArray("video"),audios=dash.optJSONArray("audio");
            TreeMap<Integer,JSONObject> choices=new TreeMap<>();JSONObject audioTrack=null;
            if(videos!=null)for(int i=0;i<videos.length();i++){
                JSONObject x=videos.optJSONObject(i);if(x==null)continue;
                try{stream(x);}catch(Exception ex){continue;}
                int q=quality(x);if(q<=0)continue;JSONObject old=choices.get(q);
                if(old==null||prefer(x,old))choices.put(q,x);
            }
            if(audios!=null)for(int i=0;i<audios.length();i++){
                JSONObject x=audios.optJSONObject(i);if(x==null)continue;
                try{stream(x);}catch(Exception ex){continue;}
                if(audioTrack==null||x.optLong("bandwidth")>audioTrack.optLong("bandwidth"))audioTrack=x;
            }
            if(choices.isEmpty()||audioTrack==null)throw new IOException("DASH thiếu video/audio khả dụng");
            String audio=stream(audioTrack);long rate=audioTrack.optLong("bandwidth");
            JSONArray variants=new JSONArray();JSONObject chosen=null;
            int granted=d.optInt("quality",requested);int cap=granted>0?Math.min(requested,granted):requested;
            Integer q=choices.floorKey(cap);if(q==null)throw new IOException("Không có chất lượng video được cấp phù hợp");
            for(Map.Entry<Integer,JSONObject> entry:choices.descendingMap().entrySet()){
                JSONObject v=entry.getValue();JSONObject rendition=new JSONObject().put("qn",entry.getKey()).put("height",v.optInt("height")).put("codec",v.optString("codecs"))
                    .put("video",stream(v)).put("audio",audio).put("audioBandwidth",rate);
                variants.put(rendition);if(entry.getKey().equals(q))chosen=rendition;
            }
            return new JSONObject(chosen.toString()).put("variants",variants);
        }
        JSONArray durl=d.optJSONArray("durl");
        if(durl!=null&&durl.length()>0){
            durl=orderedDurl(durl);
            JSONObject result=new JSONObject().put("video",stream(durl.getJSONObject(0))).put("audio","").put("qn",d.optInt("quality",0));
            if(durl.length()>1){
                JSONArray segments=new JSONArray();
                for(int i=0;i<durl.length();i++){
                    JSONObject part=durl.getJSONObject(i);double length=segmentDuration(part);
                    segments.put(new JSONObject().put("url",stream(part)).put("duration",length));
                }
                result.put("segments",segments);
            }
            return result;
        }
        throw new IOException("Không có DASH hoặc MP4 nguyên video");
    }
    static String qualityParams(int q,boolean mp4){
        if(q<1||q>127)throw new IllegalArgumentException("Chất lượng không hợp lệ");
        return "&qn="+q+"&fnver=0&fnval="+(mp4?1:16)+"&fourk="+(q>=120?1:0);
    }
    private static JSONObject playExact(Fetcher fetch,String path,boolean pgc,int qn,boolean mp4)throws Exception{
        String params=path+qualityParams(qn,mp4);
        if(pgc)return pgcResult(fetch.get(pgcApi(params),4*1024*1024),"Luồng Bangumi");
        HttpUrl request=api(params);
        JSONObject result=data(fetch.get(request,4*1024*1024),"Luồng video");
        for(String field:new String[]{"bvid","cid","avid"}){
            String expected=request.queryParameter(field);
            if(expected!=null&&result.has(field)&&!result.isNull(field)&&!expected.equals(result.optString(field)))
                throw (multiDurl(result)||flag(result,"is_preview")?new IOException("Luồng API trả về sai "+field):new TimelineMismatch("Luồng API trả về sai "+field));
        }
        return result;
    }
    private static JSONObject playComplete(Fetcher fetch,String path,boolean pgc,int qn,double duration,Consumer<String> progress)throws Exception{
        return playComplete(fetch,path,pgc,qn,duration,progress,true);
    }
    private static JSONObject playComplete(Fetcher fetch,String path,boolean pgc,int qn,double duration,Consumer<String> progress,boolean retryTimeline)throws Exception{
        JSONObject result=playExact(fetch,path,pgc,qn,false);
        requirePlayable(result);
        try{validateTimeline(result,duration,progress);return chooseMedia(result,qn);}
        catch(IOException first){
            // A segmented response is already one complete manifest; requesting DASH again cannot repair it.
            if(multiDurl(result))throw first instanceof TimelineMismatch?new IOException(first.getMessage(),first):first;
            if(first instanceof TimelineMismatch&&!retryTimeline)throw first;
            progress.accept("Timeline hoặc luồng thiếu · yêu cầu lại DASH");
            JSONObject retry=playExact(fetch,path,pgc,qn,false);
            requirePlayable(retry);
            validateTimeline(retry,duration,progress);return chooseMedia(retry,qn);
        }
    }
    private static boolean flag(JSONObject data,String key){return data!=null&&(data.optBoolean(key)||data.optInt(key,0)==1);}
    /** Exclusive metadata is account-specific. Never treat a short, unmarked
     * ordinary video as a preview or try alternative access endpoints. */
    private static JSONObject playExclusive(Fetcher fetch,String path,int qn,JSONObject meta,Consumer<String> progress)throws Exception{
        boolean full=meta.optBoolean("exclusiveFull"),trial=meta.optBoolean("exclusivePreview");
        if(!full&&!trial)throw new IOException("Video độc quyền · tài khoản chưa có quyền xem hoặc bản xem thử");
        JSONObject result=playExact(fetch,path,false,qn,false);
        if(flag(result,"is_drm"))throw new IOException("Luồng không khả dụng");
        boolean preview=flag(result,"is_preview")||!full&&trial;
        double duration=meta.getDouble("duration");
        if(!preview){
            if(!full)throw new IOException("Video độc quyền · không có bản xem thử");
            requirePlayable(result);validateTimeline(result,duration,progress);return chooseMedia(result,qn);
        }
        // A positive preview flag or account-scoped view preview permission is
        // required, and the returned timeline must be independently shorter.
        double length=previewLength(result,duration);
        progress.accept(String.format(Locale.ROOT,"Video độc quyền · xem thử %.2fs / %.2fs",length,duration));
        return chooseMedia(result,qn).put("previewDuration",length);
    }
    static double previewLength(JSONObject result,double full)throws Exception{
        double length=Double.NaN;
        JSONObject dash=result.optJSONObject("dash");JSONArray durl=result.optJSONArray("durl");
        if(result.has("timelength"))length=checkedPreviewLength(length,result.optDouble("timelength",Double.NaN)/1000,full);
        if(dash!=null&&dash.has("duration"))length=checkedPreviewLength(length,dash.optDouble("duration",Double.NaN),full);
        if(durl!=null&&durl.length()>0){
            JSONArray parts=orderedDurl(durl);double total=0;
            for(int i=0;i<parts.length();i++)total+=segmentDuration(parts.getJSONObject(i));
            length=checkedPreviewLength(length,total,full);
        }
        if(!Double.isFinite(length))throw new IOException("Bản xem thử thiếu thời lượng xác minh");
        return length;
    }
    private static double checkedPreviewLength(double existing,double next,double full)throws IOException{
        if(!Double.isFinite(next)||next<=0||!Double.isFinite(full)||next>=full-3||
            Double.isFinite(existing)&&Math.abs(existing-next)>3)throw new IOException("Timeline bản xem thử không hợp lệ");
        return Double.isFinite(existing)?existing:next;
    }
    private static void requirePlayable(JSONObject result)throws IOException{
        if(result.optBoolean("is_drm")||result.optInt("is_drm",0)==1||result.optBoolean("is_preview")||result.optInt("is_preview",0)==1)throw new IOException("Luồng không khả dụng");
    }
    private static final class TimelineMismatch extends IOException {
        TimelineMismatch(String message){super(message);}
    }
    /** Compare known API timeline fields; absent fields are not evidence of a mismatch. */
    static boolean validateTimeline(JSONObject result,double expected,Consumer<String> progress)throws IOException{
        double play=result.has("timelength")?result.optDouble("timelength",Double.NaN)/1000:Double.NaN;
        JSONObject dash=result.optJSONObject("dash");double dashSeconds=dash!=null&&dash.has("duration")?dash.optDouble("duration",Double.NaN):Double.NaN;
        JSONArray durl=result.optJSONArray("durl");double segment=Double.NaN;
        if(multiDurl(result)){
            JSONArray ordered=orderedDurl(durl);double total=0;
            for(int i=0;i<ordered.length();i++)total+=segmentDuration(ordered.optJSONObject(i));
            progress.accept(String.format(Locale.ROOT,"Timeline DURL · %d đoạn · tổng %.2fs · CID %.2fs · playurl %s",ordered.length(),total,expected,timelineValue(play)));
            // timelength and DASH may describe only the first piece. All ordered DURL
            // lengths must match the independently verified CID; never shorten that CID.
            if(!Double.isFinite(expected)||expected<=0||Math.abs(total-expected)>3)
                throw new IOException(String.format(Locale.ROOT,"Tổng DURL %.2fs không khớp CID %.2fs",total,expected));
            return true;
        }
        if(dash==null&&durl!=null&&durl.length()>0){
            double total=0;boolean complete=true;
            for(int i=0;i<durl.length();i++){
                JSONObject item=durl.optJSONObject(i);double seconds=item==null?Double.NaN:item.optDouble("length",Double.NaN)/1000;
                if(!Double.isFinite(seconds)||seconds<=0){complete=false;break;}total+=seconds;
            }
            if(complete)segment=total;
            else if(durl.length()>1)throw new IOException("DURL nhiều đoạn thiếu metadata thời lượng");
        }
        progress.accept(String.format(Locale.ROOT,"Timeline API · CID %.2fs · playurl %s · DASH %s · DURL %s",expected,timelineValue(play),timelineValue(dashSeconds),timelineValue(segment)));
        if(result.has("timelength")&&(!Double.isFinite(play)||play<=0))throw new IOException("Thời lượng playurl không hợp lệ");
        // A single progressive URL may advertise a piece length even though playurl
        // reports the complete CID. Let MPV inspect the actual container before
        // declaring a mismatch; never weaken the independent playurl/CID check.
        if(dash==null&&durl!=null&&durl.length()==1&&Double.isFinite(play)&&play>0
                &&Double.isFinite(expected)&&expected>0&&Math.abs(play-expected)<=3
                &&Double.isFinite(segment)&&Math.abs(segment-expected)>3){
            progress.accept("Timeline DURL đơn · metadata đoạn lệch · kiểm tra thời lượng thực tế bằng MPV");
            segment=Double.NaN;
        }
        boolean known=false;
        for(double seconds:new double[]{play,dashSeconds,segment})if(Double.isFinite(seconds)&&seconds>0){
            known=true;
            if(Math.abs(seconds-expected)>3)
                throw new TimelineMismatch(String.format(Locale.ROOT,"Luồng API %.2fs không khớp CID %.2fs",seconds,expected));
        }
        return known;
    }
    private static JSONObject playRecovery(Fetcher fetch,String bvid,String aid,String cid,int qn,double duration,Consumer<String> progress)throws Exception{
        return playRecovery(fetch,bvid,aid,cid,qn,duration,progress,null,false);
    }
    static JSONObject playRecovery(Fetcher fetch,String bvid,String aid,String cid,int qn,double duration,Consumer<String> progress,StreamQuality failed,boolean mp4)throws Exception{
        if(failed!=null&&!failed.segments.isEmpty())throw new IOException("Không yêu cầu lại timeline DURL nhiều đoạn");
        JSONObject result=playExact(fetch,exactVideoPath(bvid,aid,cid),false,qn,mp4);
        requirePlayable(result);
        // Some responses also return identifiers; reject a contradictory explicit identity.
        for(String field:new String[]{"bvid","aid","avid","cid"}){
            String expected="bvid".equals(field)?bvid:"cid".equals(field)?cid:aid;
            if(result.has(field)&&!result.isNull(field)&&!expected.equals(result.optString(field)))throw new IOException("Luồng API trả về sai ID video");
        }
        if(!validateTimeline(result,duration,progress))throw new IOException("Luồng phục hồi thiếu bằng chứng thời lượng");
        JSONObject dash=result.optJSONObject("dash");
        if(failed!=null&&dash!=null&&!multiDurl(result)){
            if(mp4)throw new IOException("Không có MP4 thay thế");
            JSONArray videos=dash.getJSONArray("video"),eligible=new JSONArray();
            for(int i=0;i<videos.length();i++){
                JSONObject v=videos.optJSONObject(i);
                if(v==null||quality(v)==failed.qn&&failed.codec.equals(v.optString("codecs")))continue;
                try{if(!failed.video.equals(stream(v)))eligible.put(v);}catch(Exception ignored){continue;}
            }
            dash.put("video",eligible);
            try{return chooseMedia(result,qn);}
            catch(IOException unavailable){
                if(failed.audio.isEmpty())throw unavailable;
                return playRecovery(fetch,bvid,aid,cid,qn,duration,progress,failed,true);
            }
        }
        return chooseMedia(result,qn);
    }
    private static String timelineValue(double seconds){return Double.isFinite(seconds)&&seconds>0?String.format(Locale.ROOT,"%.2fs",seconds):"—";}
    /** User-requested quality menu refresh, never called after a playback failure. */
    public JSONObject refreshMedia(NativeMedia media,int preference)throws Exception{
        int qn=StreamQuality.requestQn(preference);
        boolean pgc=media.route.startsWith("/bangumi/");
        String path=pgc?"player/web/playurl?ep_id="+media.route.substring("/bangumi/play/ep".length())+"&avid="+media.aid+"&cid="+media.cid:"player/wbi/playurl?bvid="+media.bvid+"&cid="+media.cid;
        if(media.preview()){
            JSONObject meta=new JSONObject().put("duration",media.fullDuration()).put("exclusivePreview",true);
            JSONObject result=playExclusive(this::json,path+"&avid="+media.aid,qn,meta,x->{});
            if(Math.abs(result.getDouble("previewDuration")-media.duration)>0.01)throw new IOException("Timeline xem thử thay đổi · mở lại video");
            return result;
        }
        try{return playComplete(this::json,path,pgc,qn,media.duration,x->{},pgc);}
        catch(TimelineMismatch mismatch){
            // A live session cannot change CID or duration; retry only its exact identity.
            if(pgc)throw mismatch;
            return playRecovery(this::json,media.bvid,media.aid,media.cid,qn,media.duration,x->{});
        }
    }
    /** MPV startup mismatch: request a fresh stream for the already verified identity. */
    public JSONObject refreshTimelineMedia(NativeMedia media,int preference,StreamQuality failed,boolean mp4)throws Exception{
        if(media.preview())throw new IOException("Không yêu cầu lại nguồn xem thử");
        if(!failed.segments.isEmpty())throw new IOException("Không yêu cầu lại timeline DURL nhiều đoạn");
        if(media.route.startsWith("/bangumi/"))return refreshMedia(media,preference);
        return playRecovery(this::json,media.bvid,media.aid,media.cid,StreamQuality.requestQn(preference),media.duration,BridgeLog::add,failed,mp4);
    }
    public JSONObject resolve(String share,Consumer<String> progress)throws Exception{
        JSONObject media=resolveMedia(share,progress);return resolveSubtitles(media,progress);
    }
    JSONObject resolveMedia(String share,Consumer<String> progress)throws Exception{return resolveMedia(share,progress,StreamQuality.AUTO);}
    JSONObject resolveMedia(String share,Consumer<String> progress,int preference)throws Exception{return resolveMedia(share,progress,preference,(meta,key)->{});}
    JSONObject resolveMedia(String share,Consumer<String> progress,int preference,BiConsumer<JSONObject,String> subtitles)throws Exception{
        int qn=StreamQuality.requestQn(preference);
        HttpUrl u=shareUrl(share);
        if(shortHost(u))progress.accept("Đang mở link rút gọn b23.tv…");
        u=expand(u);
        Matcher pgc=BANGUMI.matcher(u.encodedPath());
        session().auth(); // Establish the same validated API session before view/playurl.
        Consumer<JSONObject> early=meta->subtitles.accept(meta,session().wbiKey());
        if(pgc.matches())return resolveBangumiMedia(pgc.group(1),pgc.group(2),this::json,progress,qn,early);
        Video v=video(u);
        progress.accept("Đã xác định video · "+v.id+" · P"+v.part);
        return resolveVideoMedia(v,this::json,progress,qn,early);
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
    public static JSONObject resolveBangumi(String kind,String requested,Fetcher fetch,Consumer<String> progress)throws Exception{
        return resolveSubtitles(resolveBangumiMedia(kind,requested,fetch,progress),fetch,progress);
    }
    public static JSONObject resolveBangumiMedia(String kind,String requested,Fetcher fetch,Consumer<String> progress)throws Exception{return resolveBangumiMedia(kind,requested,fetch,progress,StreamQuality.requestQn(StreamQuality.AUTO));}
    public static JSONObject resolveBangumiMedia(String kind,String requested,Fetcher fetch,Consumer<String> progress,int qn)throws Exception{return resolveBangumiMedia(kind,requested,fetch,progress,qn,x->{});}
    public static JSONObject resolveBangumiMedia(String kind,String requested,Fetcher fetch,Consumer<String> progress,int qn,Consumer<JSONObject> early)throws Exception{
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
        String title=season.optString("title","Bangumi")+" · "+e.optString("title","")+" "+e.optString("long_title","");
        title=TitleRef.normalize(title);
        JSONObject meta=emptyMeta(bvid,aid,cid,1,duration,title).put("ep",ep).put("cover",BiliFeed.cover(e.optString("cover",season.optString("cover","")))).put("description",description(season.optString("evaluate","")));
        try{SeriesInfo.bangumi(meta,season);}catch(org.json.JSONException ignored){}
        early.accept(subtitleIdentity("/bangumi/play/ep"+ep,meta));
        progress.accept("Đang lấy luồng Bangumi · ep"+ep);
        JSONObject media=playComplete(fetch,"player/web/playurl?ep_id="+ep+"&avid="+aid+"&cid="+cid,true,qn,duration,progress);
        return mediaPayload("/bangumi/play/ep"+ep,meta,media);
    }
    public static HttpUrl api(String endpoint){return Objects.requireNonNull(HttpUrl.parse(API+endpoint));}
    static JSONObject resolveVideo(Video v,Fetcher fetch,Consumer<String> progress)throws Exception{
        return resolveSubtitles(resolveVideoMedia(v,fetch,progress),fetch,progress);
    }
    public static JSONObject resolveVideoMedia(Video v,Fetcher fetch,Consumer<String> progress)throws Exception{return resolveVideoMedia(v,fetch,progress,StreamQuality.requestQn(StreamQuality.AUTO));}
    public static JSONObject resolveVideoMedia(Video v,Fetcher fetch,Consumer<String> progress,int qn)throws Exception{return resolveVideoMedia(v,fetch,progress,qn,x->{});}
    public static JSONObject resolveVideoMedia(Video v,Fetcher fetch,Consumer<String> progress,int qn,Consumer<JSONObject> early)throws Exception{
        JSONObject info=videoInfo(v,fetch);
        JSONArray pages=info.getJSONArray("pages");
        JSONObject page=videoPage(pages,v.part);
        JSONObject meta=videoMetadata(v,info,pages,page);
        String route="/video/"+meta.getString("bvid")+"/?p="+v.part;
        boolean exclusive=meta.optBoolean("exclusive");
        if(!exclusive)early.accept(subtitleIdentity(route,meta));
        progress.accept("Đang lấy video/audio · "+meta.getString("bvid")+" · P"+v.part);
        String path="player/wbi/playurl?bvid="+meta.getString("bvid")+"&cid="+meta.getString("cid");
        if(exclusive){
            JSONObject media=playExclusive(fetch,path+"&avid="+meta.getString("aid"),qn,meta,progress);
            if(media.has("previewDuration")){
                double length=media.getDouble("previewDuration");
                meta.put("preview",true).put("fullDuration",meta.getDouble("duration")).put("duration",length).put("expected",length);
            }
            early.accept(subtitleIdentity(route,meta));
            return mediaPayload(route,meta,media);
        }
        try{
            JSONObject media=playComplete(fetch,path,false,qn,meta.getDouble("duration"),progress,false);
            return mediaPayload(route,meta,media);
        }catch(TimelineMismatch mismatch){
            // A retry with the same cached identity cannot resolve a changed page or stale duration.
            progress.accept("Timeline lệch · xác minh lại video, phần và CID");
            JSONObject fresh=videoInfo(v,fetch);
            String bv=fresh.getString("bvid"),aid=id(fresh.get("aid"));
            if(!bv.equals(meta.getString("bvid"))||!aid.equals(meta.getString("aid")))throw new IOException("Video ID thay đổi");
            JSONArray freshPages=fresh.getJSONArray("pages");
            JSONObject freshPage=videoPage(freshPages,v.part);
            JSONObject pageList=fetch.get(api("player/pagelist?bvid="+bv),2*1024*1024);
            JSONArray listed=pageList.optJSONArray("data");
            if(pageList.optInt("code",-1)!=0||listed==null)throw new IOException("Không xác minh được danh sách CID",mismatch);
            JSONObject exact=videoPage(listed,v.part);
            if(!exact.has("page")||!id(exact.get("cid")).equals(id(freshPage.get("cid"))))
                throw new IOException("CID không khớp giữa view và pagelist",mismatch);
            // pagelist is part-scoped; it must agree on CID with the fresh view. Never
            // infer duration from a shorter playurl or switch to another part.
            JSONObject confirmed=videoMetadata(v,fresh,listed,exact);
            if(confirmed.optBoolean("exclusive"))throw new IOException("Quyền xem video thay đổi · mở lại video");
            double expected=confirmed.getDouble("duration");
            progress.accept(String.format(Locale.ROOT,"CID đã xác minh · P%d · view %.2fs · pagelist %.2fs",v.part,freshPage.getDouble("duration"),expected));
            JSONObject media=playRecovery(fetch,bv,aid,confirmed.getString("cid"),qn,expected,progress);
            // The successful retry is the only identity eligible for handoff/cache.
            early.accept(subtitleIdentity(route,confirmed));
            return mediaPayload(route,confirmed,media);
        }
    }
    private static String exactVideoPath(String bvid,String aid,String cid){
        return "player/wbi/playurl?bvid="+bvid+"&avid="+aid+"&cid="+cid;
    }
    private static JSONObject videoInfo(Video v,Fetcher fetch)throws Exception{
        String selector=v.id.startsWith("av")?"aid="+v.id.substring(2):"bvid="+v.id;
        JSONObject info=data(fetch.get(api("web-interface/view?"+selector),2*1024*1024),"Thông tin video");
        String bvid=info.getString("bvid"),aid=id(info.get("aid"));
        if(!bvid.matches("BV[0-9A-Za-z]{10}")||!(v.id.startsWith("av")?aid.equals(v.id.substring(2)):bvid.equals(v.id)))
            throw new IOException("Video ID không khớp");
        return info;
    }
    // Prefer explicit page numbers over array position; legacy unnumbered fixtures
    // are accepted only when the entire list is unnumbered.
    private static JSONObject videoPage(JSONArray pages,int part)throws Exception{
        if(part<1||part>pages.length())throw new IOException("Không có phần "+part);
        JSONObject selected=null;boolean numbered=false,unnumbered=false;
        Set<Integer> seen=new HashSet<>();
        for(int i=0;i<pages.length();i++){
            JSONObject page=pages.getJSONObject(i);
            if(page.has("page")){
                numbered=true;int n=page.optInt("page",0);
                if(n<1||n>pages.length()||!seen.add(n))throw new IOException("Danh sách phần không hợp lệ");
                if(n==part)selected=page;
            }else unnumbered=true;
        }
        if(numbered&&unnumbered)throw new IOException("Danh sách phần không đầy đủ");
        if(!numbered)selected=pages.getJSONObject(part-1);
        if(selected==null)throw new IOException("Không có phần "+part);
        return selected;
    }
    private static JSONObject videoMetadata(Video v,JSONObject info,JSONArray pages,JSONObject page)throws Exception{
        String bvid=info.getString("bvid"),aid=id(info.get("aid")),cid=id(page.get("cid"));
        double duration=page.getDouble("duration");
        if(!Double.isFinite(duration)||duration<=0)throw new IOException("Thời lượng không hợp lệ");
        String title=TitleRef.normalize(info.optString("title",bvid));
        JSONObject meta=emptyMeta(bvid,aid,cid,v.part,duration,title).put("cover",BiliFeed.cover(info.optString("pic",""))).put("description",description(info.optString("desc","")));
        if(flag(info,"is_upower_exclusive")){
            meta.put("exclusive",true).put("exclusiveFull",flag(info,"is_upower_play")).put("exclusivePreview",flag(info,"is_upower_preview"));
        }
        JSONObject dim=page.optJSONObject("dimension");if(dim==null)dim=info.optJSONObject("dimension");
        if(dim!=null){int w=dim.optInt("width"),h=dim.optInt("height");if(w>0&&h>0)meta.put("portraitVideo",h>w);}
        JSONObject owner=info.optJSONObject("owner");if(owner!=null){meta.put("author",TitleRef.normalize(owner.optString("name","")));String mid=owner.optString("mid");if(mid.matches("[1-9][0-9]{0,19}"))meta.put("ownerMid",mid);meta.put("ownerAvatar",BiliFeed.cover(owner.optString("face")));}
        JSONObject stats=info.optJSONObject("stat");if(stats!=null)meta.put("views",stats.optLong("view",-1)).put("likes",stats.optLong("like",-1)).put("replies",stats.optLong("reply",-1));meta.put("published",info.optLong("pubdate",0));
        try{SeriesInfo.video(meta,info,pages,bvid);}catch(org.json.JSONException ignored){}
        return meta;
    }
    private static String description(String text){if(text.length()<=16000)return text;return text.substring(0,Character.isHighSurrogate(text.charAt(15999))?15999:16000);}
    private static JSONObject emptyMeta(String bvid,String aid,String cid,int part,double duration,String title)throws Exception{
        return new JSONObject().put("bvid",bvid).put("aid",aid).put("cid",cid).put("part",part)
            .put("duration",duration).put("expected",duration).put("title",title).put("track","").put("method","none").put("verification","none").put("objectPath","");
    }
    private static JSONObject subtitleIdentity(String route,JSONObject meta)throws Exception{
        new TrackInfo(meta,route);
        return new JSONObject().put("route",route).put("source","none").put("metadata",meta).put("cues",new JSONArray()).put("subtitlePending",true);
    }
    private static JSONObject mediaPayload(String route,JSONObject meta,JSONObject media)throws Exception{
        new NativeMedia("",route,meta,media);
        return subtitleIdentity(route,meta).put("media",media);
    }
    // WBI signing keys are public and reusable for a short interval; session cookies remain separate.
    private static volatile String feedWbi="";
    private static volatile long feedWbiUntil;
    private String feedKey()throws Exception{
        if(System.currentTimeMillis()<feedWbiUntil&&feedWbi.length()==32)return feedWbi;
        String k=BiliWbi.key(json(api("web-interface/nav"),1024*1024));feedWbi=k;feedWbiUntil=System.currentTimeMillis()+10*60*1000;return k;
    }
    private JSONObject feedIdentity(BiliFeed.Item item,boolean exactDuration)throws Exception{
        String aid=item.aid,cid=item.cid;double duration=1;String title=item.title;
        if(exactDuration||aid.isEmpty()||cid.isEmpty()){
            JSONObject info=data(json(api("web-interface/view?bvid="+item.id),2*1024*1024),"Thông tin video");
            if(!item.id.equals(info.getString("bvid")))throw new IOException("Video ID không khớp");
            aid=id(info.get("aid"));JSONObject p=videoPage(info.getJSONArray("pages"),1);cid=id(p.get("cid"));duration=p.getDouble("duration");
        }
        return subtitleIdentity("/video/"+item.id+"/?p=1",emptyMeta(item.id,aid,cid,1,duration,title));
    }
    public void checkFeedSubtitles(BiliFeed.Item item)throws Exception{
        String scope=BiliAccountStore.feedScope(accountContext);long epoch=FeedCache.epoch();
        if(SubtitleStatus.read(accountContext,scope,item.id,item.aid,item.cid,1)!=null)return;
        subtitleDeadline=android.os.SystemClock.elapsedRealtime()+10000;
        JSONObject identity=feedIdentity(item,false);TrackInfo info=new TrackInfo(identity.getJSONObject("metadata"),identity.getString("route"));
        String key;try{key=feedKey();}catch(Exception ignored){key=null;}
        BiliSubtitle.Availability a=BiliSubtitle.availability(identity,this::subtitleJson,key,x->{});
        if(!closed)SubtitleStatus.save(accountContext,scope,info,a,epoch);
    }
    public void prefetchFeedSubtitles(BiliFeed.Item item)throws Exception{
        // Only exact first-page metadata can validate raw cues and populate the existing raw cache.
        String scope=BiliAccountStore.feedScope(accountContext);
        if(SubtitleStatus.state(scope,item)!=BiliSubtitle.Availability.HAS||new AndroidPreferenceStore(accountContext).get(PreferenceStore.SUBTITLE_CACHE_MB)<=0)return;
        subtitleDeadline=android.os.SystemClock.elapsedRealtime()+10000;
        JSONObject identity=feedIdentity(item,true);
        resolveSubtitles(identity,x->{},feedWbiUntil>System.currentTimeMillis()?feedWbi:"");
    }
    private static JSONObject subtitleMetadata(PlayerMediaView media)throws Exception{
        JSONObject meta=emptyMeta(media.bvid(),media.aid(),media.cid(),media.videoId().part,media.duration(),media.title());
        if(media.preview())meta.put("exclusive",true).put("preview",true).put("fullDuration",media.fullDuration());
        if(media.route().startsWith("/bangumi/play/ep"))meta.put("ep",media.route().substring("/bangumi/play/ep".length()));
        return meta;
    }
    /** On-demand catalogue only; no subtitle CDN download or playback restart. */
    public BiliSubtitle.Availability subtitleTracks(PlayerMediaView media)throws Exception{return subtitleTracks(media,false);}
    public BiliSubtitle.Availability subtitleTracks(PlayerMediaView media,boolean force)throws Exception{
        if(media.isX()||media.isWeb())throw new IOException("Chỉ kiểm tra video Bilibili");
        JSONObject meta=subtitleMetadata(media);
        JSONObject identity=subtitleIdentity(media.route(),meta);
        String scope=BiliAccountStore.feedScope(accountContext);long statusEpoch=FeedCache.epoch();
        TrackInfo info=new TrackInfo(meta,media.route());
        SubtitleStatus.Record known=media.preview()?null:SubtitleStatus.read(accountContext,scope,info.bvid,info.aid,info.cid,info.part);
        if(!force&&known!=null&&known.state==BiliSubtitle.Availability.NONE)return known.playbackHint();
        subtitleDeadline=android.os.SystemClock.elapsedRealtime()+10000;
        String key;try{key=feedKey();}catch(Exception ignored){key=null;}
        BiliSubtitle.Availability availability=BiliSubtitle.availability(identity,this::subtitleJson,key,x->{});
        if(!closed&&!media.preview())SubtitleStatus.save(accountContext,scope,info,availability,statusEpoch);
        return availability;
    }
    public JSONObject selectSubtitle(PlayerMediaView media,String track)throws Exception{
        if(media.isX()||media.isWeb())throw new IOException("Chỉ hỗ trợ CC Bilibili");
        JSONObject meta=subtitleMetadata(media);
        JSONObject identity=subtitleIdentity(media.route(),meta);String scope=BiliAccountStore.feedScope(accountContext);
        SubtitleCache cache=new SubtitleCache(new java.io.File(accountContext.getCacheDir(),"raw-subtitles"));
        int limit=SubtitleCache.limit(new AndroidPreferenceStore(accountContext).get(PreferenceStore.SUBTITLE_CACHE_MB));long epoch=cache.epoch();
        if(track.isEmpty())return resolveSubtitles(identity,x->{}, "");
        JSONObject hit=media.preview()?null:cache.read(identity,scope,limit,track);if(hit!=null)return hit;
        subtitleDeadline=android.os.SystemClock.elapsedRealtime()+BiliSubtitle.NETWORK_BUDGET_MS;
        String key;try{key=feedKey();}catch(Exception ignored){key=null;}
        JSONObject result=track.isEmpty()?BiliSubtitle.resolve(identity,this::subtitleJson,x->{},key):BiliSubtitle.selected(identity,this::subtitleJson,key,track,x->{});
        if(!closed&&!media.preview()&&scope.equals(BiliAccountStore.feedScope(accountContext)))cache.write(result,scope,limit,epoch);
        return result;
    }
    /** Standalone diagnostics client; never touches the playback request or subtitle cache. */
    public void probeSubtitles(PlayerMediaView media,Consumer<String> progress)throws Exception{
        if(media.isX()||media.isWeb())throw new IOException("Chỉ kiểm tra video Bilibili");
        JSONObject meta=subtitleMetadata(media);
        subtitleProbe=true;subtitleDeadline=android.os.SystemClock.elapsedRealtime()+65000;
        BiliSubtitle.probe(subtitleIdentity(media.route(),meta),this::subtitleJson,progress,true);
    }
    public JSONObject resolveSubtitles(JSONObject media,Consumer<String> progress)throws Exception{return resolveSubtitles(media,progress,"");}
    public JSONObject resolveSubtitles(JSONObject media,Consumer<String> progress,String key)throws Exception{
        subtitleProbe=false;
        if(accountContext==null||media.getJSONObject("metadata").optBoolean("preview")){
            subtitleDeadline=android.os.SystemClock.elapsedRealtime()+BiliSubtitle.NETWORK_BUDGET_MS;
            return BiliSubtitle.resolve(media,this::subtitleJson,progress,key);
        }
        String scope=BiliAccountStore.feedScope(accountContext);
        SubtitleCache cache=new SubtitleCache(new java.io.File(accountContext.getCacheDir(),"raw-subtitles"));
        int limit=SubtitleCache.limit(new AndroidPreferenceStore(accountContext).get(PreferenceStore.SUBTITLE_CACHE_MB));
        long epoch=cache.epoch();long statusEpoch=FeedCache.epoch();
        TrackInfo info=new TrackInfo(media.getJSONObject("metadata"),media.getString("route"));
        SubtitleStatus.Record known=SubtitleStatus.read(accountContext,scope,info.bvid,info.aid,info.cid,info.part);
        JSONObject hit=cache.read(media,scope,limit);
        if(hit!=null){if(!closed&&(known==null||known.state!=BiliSubtitle.Availability.HAS))SubtitleStatus.save(accountContext,scope,info,new BiliSubtitle.Availability(BiliSubtitle.Availability.HAS,"",Collections.emptyList()),statusEpoch);progress.accept("Phụ đề cache · "+hit.getString("source")+" · "+hit.getJSONArray("cues").length()+" cue");return hit;}
        progress.accept("Phụ đề cache · miss");
        subtitleDeadline=android.os.SystemClock.elapsedRealtime()+BiliSubtitle.NETWORK_BUDGET_MS;
        BiliSubtitle.Availability hint=known==null?null:known.playbackHint();
        JSONObject result=BiliSubtitle.resolve(media,this::subtitleJson,progress,key,hint);
        if(!closed&&scope.equals(BiliAccountStore.feedScope(accountContext))){
            int state="none".equals(result.getString("source"))?BiliSubtitle.Availability.NONE:BiliSubtitle.Availability.HAS;
            if(known==null||known.state!=state||state==BiliSubtitle.Availability.HAS&&hint==null)SubtitleStatus.save(accountContext,scope,info,new BiliSubtitle.Availability(state,"",Collections.emptyList()),statusEpoch);
            int current=SubtitleCache.limit(new AndroidPreferenceStore(accountContext).get(PreferenceStore.SUBTITLE_CACHE_MB));
            if(cache.write(result,scope,current,epoch))progress.accept("Phụ đề cache · đã lưu");
        }
        return result;
    }
    public static JSONObject resolveSubtitles(JSONObject media,Fetcher fetch,Consumer<String> progress)throws Exception{
        return BiliSubtitle.resolve(media,fetch::get,progress);
    }
    private JSONObject subtitleJson(HttpUrl url,int max)throws Exception{
        if(BiliCookie.api(url)){
            try{return json(url,max);}
            catch(IOException e){
                // Existing HTTP error is generated locally; never include raw URL or cookie in logs.
                String message=e.getMessage();
                if(message!=null&&message.matches("api\\.bilibili\\.com · HTTP [0-9]{3}"))
                    throw new BiliSubtitle.Status(message.substring(message.lastIndexOf("HTTP")));
                throw e;
            }
        }
        for(int i=0;i<3;i++){
            if(!BiliSubtitle.cdn(url))throw new BiliSubtitle.Status("CDN không hợp lệ");
            long started=System.nanoTime();
            try(Response r=request(url,"",BiliPlaySession.REFERER)){
                if(r.code()>=300&&r.code()<400){
                    String location=r.header("Location");url=location==null?null:url.resolve(location);continue;
                }
                if(!r.isSuccessful())throw new BiliSubtitle.Status("HTTP "+r.code());
                long headers=(System.nanoTime()-started)/1000000;
                ResponseBody b=r.body();
                if(b==null||b.contentLength()>max||b.source().request((long)max+1))throw new BiliSubtitle.Status("CDN quá lớn/rỗng");
                long bytes=b.source().buffer().size();
                JSONObject result=new JSONObject(b.string());
                BridgeLog.add("Phụ đề CDN · HTTP "+r.code()+" · header "+headers+" ms · body/JSON "+((System.nanoTime()-started)/1000000-headers)+" ms · "+bytes+" B");
                return result;
            }
        }
        throw new BiliSubtitle.Status("CDN chuyển hướng quá nhiều");
    }
    private Response execute(Request req)throws IOException{
        boolean cdn=subtitleDeadline>0&&!BiliCookie.api(req.url());
        OkHttpClient transport=cdn?client.newBuilder().connectTimeout(8,TimeUnit.SECONDS).readTimeout(10,TimeUnit.SECONDS).build():client;
        Call call=transport.newCall(req);activeCall=call;
        long limit=deadline>0?(subtitleDeadline>0?Math.min(deadline,subtitleDeadline):deadline):subtitleDeadline;
        if(limit>0){
            long remaining=limit-android.os.SystemClock.elapsedRealtime();
            if(remaining<=0)throw new java.io.InterruptedIOException("API fallback quá hạn");
            long timeout=deadline>0?5000:subtitleDeadline>0?(cdn?BiliSubtitle.CDN_TIMEOUT_MS:subtitleProbe?6000:BiliSubtitle.API_TIMEOUT_MS):25000;
            call.timeout().timeout(Math.min(remaining,timeout),TimeUnit.MILLISECONDS);
        }
        if(closed){call.cancel();throw new IOException("Đã hủy");}
        return call.execute();
    }
    @Override public synchronized void close(){if(closed)return;closed=true;NetworkCleanup.closeRetainingPool(client,activeCall);}
}
