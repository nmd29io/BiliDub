package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.infrastructure.NetworkCleanup;

import okhttp3.*;
import org.json.*;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

/** Direct X guest/session GraphQL; mutations are separate explicit account actions. */
public final class XSource implements AutoCloseable {
    private static final Pattern URL=Pattern.compile("https?://[^\\s<>]+",Pattern.CASE_INSENSITIVE);
    private static final Pattern STATUS=Pattern.compile("/(?:[A-Za-z0-9_]{1,50}|i/web|i)/status/([1-9][0-9]{0,19})(?:/video/([1-4]))?/?");
    private volatile boolean closed;
    private Call running;
    private final OkHttpClient client;
    private final XSession session;
    private String guest;
    private final boolean productionClient;
    private static final OkHttpClient TRANSPORT=new OkHttpClient.Builder().followRedirects(false)
        .followSslRedirects(false).retryOnConnectionFailure(false).callTimeout(12,TimeUnit.SECONDS).build();
    private static volatile XTransactionId transaction;
    private static volatile long transactionAt,signingFailedAt;
    private static final long SIGN_TTL=6*60*60*1000L;
    private static volatile String relatedOperation="";
    private static volatile long relatedOperationAt;

    public XSource(){this((XSession)null);}
    public XSource(XSession session){this(NetworkCleanup.scopedClient(TRANSPORT),session,true);}
    public XSource(OkHttpClient client){this(client,null);}
    public XSource(OkHttpClient client,XSession session){this(client,session,false);}
    private XSource(OkHttpClient client,XSession session,boolean productionClient){this.client=client;this.session=session;this.productionClient=productionClient;}
    public static String[] identity(String raw){
        if(raw==null||raw.length()>8192)return null;Matcher m=URL.matcher(raw);
        while(m.find()){
            HttpUrl u=HttpUrl.parse(m.group().replaceAll("[)\\]!,.;?]+$",""));
            if(u==null||!u.username().isEmpty()||!u.password().isEmpty()||u.port()!=(u.isHttps()?443:80))continue;
            if(!java.util.Arrays.asList("x.com","www.x.com","twitter.com","www.twitter.com","mobile.twitter.com").contains(u.host()))continue;
            Matcher path=STATUS.matcher(u.encodedPath());if(path.matches())return new String[]{path.group(1),path.group(2)==null?"1":path.group(2)};
        }
        return null;
    }
    public JSONObject resolve(String raw)throws Exception{return resolve(raw,false);}
    public JSONObject resolve(String raw,boolean low)throws Exception{
        String[] id=identity(raw);if(id==null)throw new IOException("Link X không hợp lệ");
        int part=Integer.parseInt(id[1]);
        try{
            BridgeLog.add("X · GraphQL · "+(session==null?"guest":"session")+" · đang lấy metadata");
            JSONObject result=XGraphql.parse(get(auth(XGraphql.tweet(id[0],"")),"X · GraphQL"),id[0],part,this::vmap,low);
            BridgeLog.add("X · GraphQL · MP4 sẵn sàng");
            return result;
        }catch(Exception e){
            if(closed||Thread.currentThread().isInterrupted())throw new IOException("X · đã hủy");
            throw new IOException("X · chưa lấy được MP4 · "+category(e));
        }
    }
    private Request auth(Request request)throws Exception{
        if(session!=null){
            Request authorized=session.attach(request);
            String tid=productionClient?transactionId(request):"";
            if(closed)throw new IOException("X · đã hủy");
            return tid.isEmpty()?authorized:authorized.newBuilder().header("x-client-transaction-id",tid).build();
        }
        if(guest==null){
            BridgeLog.add("X · GraphQL · đang cấp guest token");
            guest=get(XGraphql.activate(),"X · guest").optString("guest_token");
            if(!guest.matches("[0-9]{1,30}"))throw new IOException("X · guest · token không hợp lệ");
        }
        return request.newBuilder().header("x-guest-token",guest).build();
    }
    private String transactionId(Request request)throws Exception{
        long now=System.currentTimeMillis();
        XTransactionId value=transaction;
        if(value==null||now-transactionAt>SIGN_TTL){
            if(now-signingFailedAt<120000)return "";
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(25);
            try{
                BridgeLog.add("X · session · đang chuẩn bị transaction ID");
                value=XTransactionId.fetch(url->{
                    if(closed||System.nanoTime()>=deadline)throw new IOException("X signing timeout");
                    if(!"https://x.com/home".equals(url))XTransactionId.asset(url);
                    // Public pages and static assets never receive session headers.
                    Request publicRequest=new Request.Builder().url(url).header("User-Agent",XGraphql.USER_AGENT).header("Accept","*/*").build();
                    return body(publicRequest,"X · transaction");
                });
                transaction=value;transactionAt=System.currentTimeMillis();
            }catch(Exception e){
                if(closed||Thread.currentThread().isInterrupted())throw new IOException("X · đã hủy");
                signingFailedAt=System.currentTimeMillis();BridgeLog.add("X · transaction ID chưa khả dụng · thử yêu cầu session thông thường");return "";
            }
        }
        return value.id(request.method(),request.url().encodedPath(),System.currentTimeMillis());
    }
    public XTimeline.Page browse(XTimeline.Mode mode,String query,String cursor)throws Exception{
        if(session==null&&mode!=XTimeline.Mode.PROFILE)throw new IOException("X · cần đăng nhập để xem feed và tìm kiếm");
        String uid=mode==XTimeline.Mode.LIKES?session.userId:"";
        if(XTimeline.peopleList(mode))uid=query.isEmpty()?session.userId:profile(query).id;
        if(mode==XTimeline.Mode.PROFILE)uid=XTimeline.userId(get(auth(XTimeline.profile(query)),"X · tài khoản"));
        BridgeLog.add("X · "+mode.name()+" · "+(session==null?"guest":"session"));
        return XTimeline.parse(get(auth(XTimeline.timeline(mode,query,uid,cursor)),"X · "+mode.name()),mode);
    }
    public XTimeline.Page related(String id,String author,String cursor)throws Exception{
        if(session==null)throw new IOException("X · cần đăng nhập để xem video liên quan");
        // Validate before contacting X; the handle is optional for legacy metadata.
        XTimeline.related(XTimeline.RELATED_FALLBACK,id,author,cursor);
        String operation=productionClient?relatedOperation():XTimeline.RELATED_FALLBACK;
        XTimeline.Page page;
        try{page=XTimeline.parse(get(auth(XTimeline.related(operation,id,author,cursor)),"X · video liên quan"),XTimeline.Mode.RELATED);}
        catch(IOException e){
            String message=e.getMessage();
            if(productionClient&&message!=null&&(message.contains("HTTP 404")||message.contains("HTTP 400")))relatedOperationAt=0;
            throw e; // only explicit refresh retries; no automatic retry on denial
        }
        java.util.List<XTimeline.Row> rows=new java.util.ArrayList<>();
        for(XTimeline.Row row:page.rows){
            String[] key=identity(row.url());
            if(key!=null&&!id.equals(key[0]))rows.add(row);
        }
        return new XTimeline.Page(rows,page.cursor);
    }
    private String relatedOperation()throws Exception{
        long now=System.currentTimeMillis();
        String cached=relatedOperation;
        if(!cached.isEmpty()&&now-relatedOperationAt<(cached.equals(XTimeline.RELATED_FALLBACK)?10*60*1000L:SIGN_TTL))return cached;
        String operation="";
        try{
            Request home=new Request.Builder().url("https://x.com/home").header("User-Agent",XGraphql.USER_AGENT).header("Accept","text/html").build();
            String html=body(home,"X · video liên quan · metadata"),chunk=XTimeline.relatedChunk(html);
            operation=XTimeline.relatedOperation(html);
            if(operation.isEmpty()&&!chunk.isEmpty()){
                Request asset=new Request.Builder().url(chunk).header("User-Agent",XGraphql.USER_AGENT).header("Accept","*/*").build();
                operation=XTimeline.relatedOperation(body(asset,"X · video liên quan · metadata"));
            }
        }catch(Exception e){
            if(closed||Thread.currentThread().isInterrupted())throw new IOException("X · đã hủy");
            if(e.getMessage()!=null&&e.getMessage().contains("HTTP 429"))throw e;
            // Static discovery can fail on a new web deployment; only one documented fallback.
        }
        if(closed||Thread.currentThread().isInterrupted())throw new IOException("X · đã hủy");
        if(operation.isEmpty())operation=XTimeline.RELATED_FALLBACK;
        relatedOperationAt=now;relatedOperation=operation;
        return operation;
    }
    public XActions.Profile profile(String handle)throws Exception{return new XActions.Profile(get(auth(XTimeline.profile(handle)),"X · hồ sơ"),handle);}
    XActions.TweetState tweetState(String id)throws Exception{
        if(session==null)throw new IOException("X · cần đăng nhập");
        return new XActions.TweetState(get(auth(XGraphql.tweet(XActions.id(id),"")),"X · trạng thái"),id);
    }
    boolean changeTweet(XActions.Kind kind,String id,boolean on)throws Exception{return changeTweetState(kind,id,on).value(kind);}
    XActions.TweetState changeTweetState(XActions.Kind kind,String id,boolean on)throws Exception{
        if(session==null||kind==XActions.Kind.FOLLOW)throw new IOException("X · cần đăng nhập");
        XActions.TweetState original=tweetState(id);Boolean before=original.value(kind);if(before==null)throw new IOException("X · không đọc được trạng thái");
        if(before==on)return original;
        XActions.accepted(get(auth(XActions.mutation(kind,id,on)),"X · tương tác"),kind,id);
        XActions.TweetState result=tweetState(id);Boolean after=result.value(kind);if(after==null||after!=on)throw new IOException("X · chưa xác nhận tương tác, hãy làm mới");
        return result;
    }
    boolean changeFollow(String handle,String expected,boolean on)throws Exception{return changeFollowProfile(handle,expected,on).following;}
    XActions.Profile changeFollowProfile(String handle,String expected,boolean on)throws Exception{
        if(session==null)throw new IOException("X · cần đăng nhập");
        XActions.Profile p=profile(handle);
        if(!p.id.equals(expected)||p.id.equals(session.userId)||p.restricted||p.following==null)throw new IOException("X · chưa xác minh quan hệ");
        if(p.following==on)return p;
        XActions.accepted(get(auth(XActions.mutation(XActions.Kind.FOLLOW,p.id,on)),"X · theo dõi"),XActions.Kind.FOLLOW,p.id);
        XActions.Profile after=profile(handle);
        if(!after.id.equals(expected)||after.following==null||after.following!=on)throw new IOException("X · chưa xác nhận theo dõi, hãy làm mới");
        return after;
    }
    public XTimeline.Page comments(String id,String cursor)throws Exception{
        if(session==null)throw new IOException("X · cần đăng nhập để xem bình luận");
        return XTimeline.parseComments(get(auth(XTimeline.comments(id,cursor)),"X · bình luận"),id);
    }
    private String vmap(String url)throws Exception{
        BridgeLog.add("X · GraphQL · đang lấy VMAP");
        return body(new Request.Builder().url(XMetadata.cdn(url)).header("Accept","application/xml,text/xml").header("User-Agent","BiliDub").build(),"X · VMAP");
    }
    private JSONObject get(Request request,String label)throws Exception{
        try{return new JSONObject(body(request,label));}
        catch(JSONException e){throw new IOException(label+" · JSON không hợp lệ");}
    }
    private String body(Request request,String label)throws Exception{
        final Call call;
        synchronized(this){
            if(closed)throw new IOException("Đã hủy");
            call=client.newCall(request);running=call;
        }
        try(Response r=call.execute()){
            if(!r.isSuccessful()||r.body()==null){
                String hint=(r.code()==401||r.code()==403)?(session==null?" · có thể cần đăng nhập":" · phiên hoặc quyền truy cập bị từ chối; thử đăng nhập lại"):r.code()==429?" · giới hạn request":r.code()==404?(session==null&&label.equals("X · PROFILE")?" · danh sách video có thể cần đăng nhập":" · endpoint/bài chưa khả dụng"):"";
                throw new IOException(label+" · HTTP "+r.code()+hint);
            }
            if(r.body().source().request(2*1024*1024+1))throw new IOException(label+" · dữ liệu quá lớn");
            return r.body().string();
        }catch(java.io.InterruptedIOException e){throw new IOException(label+" · hết thời gian/chưa nhận đủ dữ liệu");}
        catch(IOException e){if(e.getMessage()!=null&&e.getMessage().startsWith(label+" · "))throw e;throw new IOException(label+" · "+e.getClass().getSimpleName());}
        finally{synchronized(this){if(running==call)running=null;}}
    }
    private static String category(Exception e){
        String msg=e.getMessage();
        if(msg!=null&&(msg.startsWith("X · ")))return msg;
        return e.getClass().getSimpleName();
    }
    public synchronized void close(){
        if(closed)return;
        closed=true;
        if(productionClient)NetworkCleanup.closeRetainingPool(client,running);
        else NetworkCleanup.close(client,running); // Injected test/client ownership is unchanged.
    }
}

