package io.nmd29.wvttsbridge.catalog;
import java.util.*;
import java.io.*;
import okhttp3.*;
import org.json.*;

final class XSessionTimelineTest{
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    static JSONObject obj(String... kv)throws Exception{JSONObject o=new JSONObject();for(int i=0;i<kv.length;i+=2)o.put(kv[i],kv[i+1]);return o;}
    static JSONObject result(String id,JSONObject user)throws Exception{
        JSONObject v=obj("type","video","media_url_https","https://pbs.twimg.com/ext_tw_video_thumb/123/pu/img/test.jpg").put("video_info",new JSONObject().put("duration_millis",3000).put("variants",new JSONArray().put(obj("content_type","video/mp4","url","https://video.twimg.com/v.mp4"))));
        return obj("__typename","Tweet","rest_id",id).put("legacy",obj("id_str",id,"full_text","Example").put("extended_entities",new JSONObject().put("media",new JSONArray().put(v))))
            .put("core",new JSONObject().put("user_results",new JSONObject().put("result",user)));
    }
    static JSONObject item(String key,JSONObject value)throws Exception{return new JSONObject().put(key,new JSONObject().put("result",value));}
    static JSONObject entry(JSONObject c)throws Exception{return new JSONObject().put("content",c);}
    static JSONObject wrap(String a,String b,String c,JSONArray entries)throws Exception{
        JSONObject timeline=new JSONObject().put("instructions",new JSONArray().put(obj("type","TimelineAddEntries").put("entries",entries)));
        return new JSONObject().put("data",new JSONObject().put(a,new JSONObject().put(b,c.isEmpty()?timeline:new JSONObject().put(c,timeline))));
    }
    public static void main(String[] args)throws Exception{
        String raw="auth_token="+"a".repeat(40)+"; ct0="+"b".repeat(32)+"; twid=u%3D123456; SESSDATA=notsent; unknown=notsent";
        XSession session=XSession.parse(raw);
        check(session!=null&&session.userId.equals("123456")&&!session.cookie.contains("notsent"),"allowlisted session");
        check(XSession.parse(raw+"; auth_token="+"c".repeat(40))==null,"duplicate auth");
        check(XSession.parse(raw.replace("ct0=","ct0=\n"))==null,"no header injection");
        check(XSession.parse("auth_token=short; ct0=short; twid=u%3D1")==null,"invalid session");
        Request req=session.attach(XTimeline.timeline(XTimeline.Mode.VIDEO_SEARCH,"test","", "next"));
        check(req.url().host().equals("x.com")&&req.header("Cookie").contains("auth_token=")&&req.header("x-csrf-token").equals("b".repeat(32))&&req.header("x-guest-token")==null,"session request");
        check(req.url().queryParameter("variables").contains("\"product\":\"Media\""),"video search");
        for(String url:new String[]{"https://video.twimg.com/a.mp4","https://x.com.evil.test/i/api/graphql/a/b","http://x.com/i/api/graphql/a/b","https://x.com/home"}){
            try{session.attach(new Request.Builder().url(url).build());throw new AssertionError("unsafe cookie host");}catch(IllegalArgumentException expected){}
        }
        check(XTimeline.timeline(XTimeline.Mode.FOLLOWING,"","","").method().equals("POST"),"following read shape");
        JSONObject user=obj("__typename","User","rest_id","123456").put("legacy",obj("name","Example","screen_name","example").put("protected",false));
        String id="1800000000000000000";
        JSONObject tweet=result(id,user).put("views",new JSONObject().put("count","24500"));
        JSONObject nativeItem=item("tweet_results",tweet);
        JSONArray entries=new JSONArray().put(entry(new JSONObject().put("itemContent",nativeItem)))
            .put(entry(new JSONObject().put("items",new JSONArray().put(new JSONObject().put("item",new JSONObject().put("itemContent",nativeItem))))))
            .put(entry(obj("cursorType","Bottom","value","next")));
        JSONObject home=wrap("home","home_timeline_urt","",entries);
        XTimeline.Page p=XTimeline.parse(home,XTimeline.Mode.FOR_YOU);
        check(p.rows.size()==1&&p.rows.get(0).url.endsWith(id+"/video/1")&&p.cursor.equals("next"),"home dedup and cursor");
        check(p.rows.get(0).cover.equals("https://pbs.twimg.com/ext_tw_video_thumb/123/pu/img/test.jpg"),"timeline cover");
        check(p.rows.get(0).multilingual()&&p.rows.get(0).originalTitle().equals("Example")&&p.rows.get(0).detail().contains("0:03")&&p.rows.get(0).durationLabel().equals("0:03"),"video text distinct from author/duration");
        check(p.rows.get(0).viewCount()==24500&&p.rows.get(0).detail().startsWith("Example · 24,5K lượt xem · ")&&p.rows.get(0).detail().endsWith(" · 0:03"),"X shares author/count/date/duration order");
        check(new XTimeline.Row("Video\nAuthor · 0:03",p.rows.get(0).url,"","").detail().equals(BiliFeed.metadata("Author",-1,XMetadata.published(id),"0:03")),"publication independent of thumbnail and legacy metadata");
        check(XTimeline.parse(home,XTimeline.Mode.FOLLOWING).rows.size()==1,"following");
        JSONObject likes=new JSONObject().put("data",new JSONObject().put("user",new JSONObject().put("result",new JSONObject().put("timeline_v2",new JSONObject().put("timeline",home.getJSONObject("data").getJSONObject("home").getJSONObject("home_timeline_urt"))))));
        JSONObject bookmarks=wrap("bookmark_timeline_v2","timeline","",entries);
        check(XTimeline.parse(likes,XTimeline.Mode.LIKES).rows.size()==1,"likes video timeline");
        check(XTimeline.parse(bookmarks,XTimeline.Mode.BOOKMARKS).cursor.equals("next"),"bookmark cursor");
        Request liked=XTimeline.timeline(XTimeline.Mode.LIKES,"",session.userId,"next");
        check(liked.method().equals("GET")&&liked.url().encodedPath().endsWith("/Likes")&&new JSONObject(liked.url().queryParameter("variables")).getString("userId").equals("123456"),"read-only own likes");
        Request saved=XTimeline.timeline(XTimeline.Mode.BOOKMARKS,"","","next");
        check(saved.method().equals("GET")&&saved.url().encodedPath().endsWith("/Bookmarks")&&new JSONObject(saved.url().queryParameter("variables")).getString("cursor").equals("next"),"read-only bookmarks");
        JSONObject hidden=new JSONObject(user.toString());hidden.getJSONObject("legacy").put("protected",true);
        check(XGraphql.preview(result(id,hidden)).isEmpty(),"no protected post preview");
        JSONObject people=wrap("search_by_raw_query","search_timeline","timeline",new JSONArray().put(entry(new JSONObject().put("itemContent",item("user_results",user)))));
        XTimeline.Row account=XTimeline.parse(people,XTimeline.Mode.PEOPLE_SEARCH).rows.get(0);
        check(account.handle.equals("example")&&account.originalTitle().isEmpty(),"account rows not sent for title translation");
        JSONObject search=wrap("search_by_raw_query","search_timeline","timeline",entries);
        check(XTimeline.parse(search,XTimeline.Mode.VIDEO_SEARCH).rows.size()==1,"video search modules");
        JSONObject profile=new JSONObject().put("data",new JSONObject().put("user",new JSONObject().put("result",new JSONObject(user.toString()).put("timeline_v2",new JSONObject().put("timeline",home.getJSONObject("data").getJSONObject("home").getJSONObject("home_timeline_urt"))))));
        check(XTimeline.userId(profile).equals("123456")&&XTimeline.parse(profile,XTimeline.Mode.PROFILE).rows.size()==1,"profile");
        check(XTimeline.parse(profile,XTimeline.Mode.PROFILE).rows.get(0).detail().startsWith("Example · 24,5K lượt xem · "),"profile cards share author-first metadata");
        try{XTimeline.parse(new JSONObject(),XTimeline.Mode.FOR_YOU);throw new AssertionError("missing timeline accepted");}catch(IOException expected){}
        Request relatedRequest=XTimeline.related(XTimeline.RELATED_FALLBACK,id,"example","next");
        JSONObject rv=new JSONObject(relatedRequest.url().queryParameter("variables"));
        check(relatedRequest.method().equals("GET")&&relatedRequest.url().encodedPath().endsWith("/ImmersiveMedia")&&rv.getString("pinned_tweet_id").equals(id)&&rv.getString("page_name").equals("example")&&!rv.getBoolean("includePromotedContent")&&rv.getString("cursor").equals("next"),"related request accepts exact seed and cursor only");
        check(XTimeline.relatedOperation("queryId:\"abcdefghijklmno123456\",operationName:\"ImmersiveMedia\"").equals("abcdefghijklmno123456"),"dynamic related operation");
        check(XTimeline.relatedOperation("queryId:\"abcdefghijklmno123456\",operationName:\"TweetDetail\"").isEmpty(),"not another operation");
        check(XTimeline.relatedChunk("{42:\"bundle.ImmersiveMediaViewer\"},{42:\"0123456789abcdef\"}").equals("https://abs.twimg.com/responsive-web/client-web/bundle.ImmersiveMediaViewer.0123456789abcdefa.js"),"first-party lazy viewer chunk");
        check(XTimeline.relatedChunk("https://evil.test/bundle.ImmersiveMediaViewer.bad.js").isEmpty(),"no third-party code");
        try{XTimeline.related(XTimeline.RELATED_FALLBACK,"bad","example","");throw new AssertionError("invalid related seed");}catch(IOException expected){}
        JSONObject candidate=result("1800000000000000099",user);
        JSONObject promoted=result("1800000000000000088",user);
        JSONObject privateCandidate=result("1800000000000000077",hidden);
        JSONArray relatedEntries=new JSONArray().put(entry(new JSONObject().put("itemContent",nativeItem)))
            .put(entry(new JSONObject().put("itemContent",item("tweet_results",candidate))))
            .put(entry(new JSONObject().put("itemContent",item("tweet_results",candidate))))
            .put(entry(new JSONObject().put("itemContent",item("tweet_results",promoted).put("promotedMetadata",new JSONObject()))))
            .put(entry(new JSONObject().put("itemContent",item("tweet_results",privateCandidate))))
            .put(entry(new JSONObject().put("itemContent",obj("cursorType","Bottom","value","next"))));
        JSONObject related=wrap("immersive_media","timeline","",relatedEntries);
        XTimeline.Page rp=XTimeline.parse(related,XTimeline.Mode.RELATED);
        check(rp.rows.size()==2&&rp.cursor.equals("next"),"related timeline dedup, ads/private excluded, bottom cursor");
        JSONObject relay=new JSONObject().put("data",new JSONObject().put("immersiveMedia",new JSONObject()
            .put("edges",new JSONArray().put(new JSONObject().put("node",candidate)).put(new JSONObject().put("node",promoted).put("promotedMetadata",new JSONObject())))
            .put("pageInfo",new JSONObject().put("hasNextPage",true).put("endCursor","relay"))));
        check(XTimeline.parse(relay,XTimeline.Mode.RELATED).rows.size()==1&&XTimeline.parse(relay,XTimeline.Mode.RELATED).cursor.equals("relay"),"related relay fixture");
        try{XTimeline.parse(home,XTimeline.Mode.RELATED);throw new AssertionError("home cannot substitute related");}catch(IOException expected){}
        try(XSource guest=new XSource(new OkHttpClient())){try{guest.related(id,"example","");throw new AssertionError("guest related accepted");}catch(IOException expected){}}
        JSONObject reply=result("1800000000000000001",user);
        reply.getJSONObject("legacy").put("in_reply_to_status_id_str",id);
        JSONObject nested=result("1800000000000000002",user);
        nested.getJSONObject("legacy").put("in_reply_to_status_id_str","1800000000000000001");
        JSONArray commentsEntries=new JSONArray().put(entry(new JSONObject().put("itemContent",nativeItem)))
            .put(entry(new JSONObject().put("items",new JSONArray().put(new JSONObject().put("item",new JSONObject().put("itemContent",item("tweet_results",reply))))
                .put(new JSONObject().put("item",new JSONObject().put("itemContent",item("tweet_results",nested)))))))
            .put(entry(obj("cursorType","Bottom","value","more")));
        JSONObject comments=new JSONObject().put("data",new JSONObject().put("threaded_conversation_with_injections_v2",new JSONObject().put("instructions",new JSONArray().put(obj("type","TimelineAddEntries").put("entries",commentsEntries)))));
        XTimeline.Page replies=XTimeline.parseComments(comments,id);
        check(replies.rows.size()==1&&replies.rows.get(0).url.endsWith("1800000000000000001")&&replies.cursor.equals("more"),"only direct public replies and pagination");
        check(replies.rows.get(0).title().contains("@example")&&replies.rows.get(0).detail().equals("Example"),"comment author separated from text");
        check(XTimeline.comments(id,"more").url().encodedPath().endsWith("/TweetDetail"),"direct comment operation");
        try(XSource guest=new XSource(new OkHttpClient())){try{guest.comments(id,"");throw new AssertionError("guest comments accepted");}catch(IOException expected){}}
        List<String> operations=new ArrayList<>();
        OkHttpClient fake=new OkHttpClient.Builder().addInterceptor(chain->{
            Request r=chain.request();operations.add(r.url().encodedPath());
            check(r.url().host().equals("x.com")&&r.header("Cookie")!=null&&r.header("x-guest-token")==null,"session uses X only");
            if(r.method().equals("POST")){
                okio.Buffer payload=new okio.Buffer();r.body().writeTo(payload);
                check(new JSONObject(payload.readUtf8()).getJSONObject("variables").optString("cursor").equals("next"),"following cursor body");
            }
            if(r.url().encodedPath().endsWith("/Likes"))check(new JSONObject(r.url().queryParameter("variables")).getString("userId").equals(session.userId),"own session uid");
            String body=r.url().encodedPath().endsWith("/ImmersiveMedia")?related.toString():r.url().encodedPath().endsWith("/Likes")?likes.toString():r.url().encodedPath().endsWith("/Bookmarks")?bookmarks.toString():r.url().encodedPath().endsWith("UserByScreenName")?profile.toString():r.url().encodedPath().endsWith("UserVideoTimeline")?profile.toString():r.url().encodedPath().endsWith("TweetDetail")?comments.toString():home.toString();
            return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200).message("fixture").body(ResponseBody.create(MediaType.parse("application/json"),body)).build();
        }).build();
        try(XSource source=new XSource(fake,session)){
            check(source.browse(XTimeline.Mode.PROFILE,"example","").rows.size()==1,"direct profile");
            check(source.browse(XTimeline.Mode.FOR_YOU,"","").rows.size()==1,"direct session home");
            check(source.browse(XTimeline.Mode.FOLLOWING,"","next").rows.size()==1,"direct following POST");
            check(source.comments(id,"").rows.size()==1,"direct X session comment");
            XTimeline.Page recommendations=source.related(id,"example","next");
            check(recommendations.rows.size()==1&&recommendations.rows.get(0).url.contains("1800000000000000099")&&recommendations.cursor.equals("next"),"related excludes all current post parts");
            check(source.browse(XTimeline.Mode.LIKES,"another-account","").rows.size()==1,"likes always own session");
            check(source.browse(XTimeline.Mode.BOOKMARKS,"","next").rows.size()==1,"direct bookmarks");
        }
        check(operations.size()==8,"no intermediary or guest activation during session");
        // A disposable client must shut down on the existing network-cleanup worker, never the caller.
        java.util.concurrent.CountDownLatch cleaned=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Thread> cleanupThread=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicInteger shutdowns=new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.ThreadPoolExecutor executor=new java.util.concurrent.ThreadPoolExecutor(1,1,0,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.LinkedBlockingQueue<>()){
            @Override public void shutdown(){cleanupThread.set(Thread.currentThread());shutdowns.incrementAndGet();super.shutdown();cleaned.countDown();}
        };
        XSource disposable=new XSource(new OkHttpClient.Builder().dispatcher(new Dispatcher(executor)).build(),session);
        disposable.close();disposable.close();
        check(cleaned.await(5,java.util.concurrent.TimeUnit.SECONDS)&&cleanupThread.get()!=Thread.currentThread()&&shutdowns.get()==1,"asynchronous idempotent X cleanup");
        try{disposable.browse(XTimeline.Mode.FOLLOWING,"","");throw new AssertionError("closed source accepted");}catch(IOException expected){}
        for(String url:new String[]{"https://evil.test/x-web/file.js","https://abs.twimg.com.evil.test/x-web/file.js","https://abs.twimg.com/other/file.js"}){
            try{XTransactionId.asset(url);throw new AssertionError("unsafe signing asset");}catch(IOException expected){}
        }
        try{XTransactionId.fromSources("","");throw new AssertionError("invalid signing sources");}catch(IOException expected){}
        String key=java.util.Base64.getEncoder().encodeToString(new byte[48]);
        String html="<meta name=\"twitter-site-verification\" content=\""+key+"\"/><svg id=\"loading-x-anim-0\"><path d=\"M 0,0\"/><path d=\"M 10,30 C 17,34,51,4,5,6,7,8,9,10,11\"/></svg>";
        XTransactionId signer=XTransactionId.fromSources(html,"(a[0],16)(a[1],16)");
        check(signer.animation.equals("1122331100"),"zero-time animation");
        byte[] tid=java.util.Base64.getDecoder().decode(signer.id("GET","/i/api/graphql/test/Test",1682924400000L));
        for(int i=1;i<tid.length;i++)tid[i]^=tid[0];
        byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest("GET!/i/api/graphql/test/Test!0obfiowerehiring1122331100".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        check(Arrays.equals(Arrays.copyOfRange(tid,53,69),Arrays.copyOf(digest,16))&&tid[69]==3,"transaction hash frame");
        System.out.println("PASS X session isolation, read-only requests, profile/feed/search, timeline cursors and signing boundaries");
    }
}
