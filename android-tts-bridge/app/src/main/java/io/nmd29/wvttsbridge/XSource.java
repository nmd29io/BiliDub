package io.nmd29.wvttsbridge;

import okhttp3.*;
import org.json.*;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

/** Public X playback via direct GraphQL, with independent public profile preview. */
final class XSource implements AutoCloseable {
    private static final Pattern URL=Pattern.compile("https?://[^\\s<>]+",Pattern.CASE_INSENSITIVE);
    private static final Pattern STATUS=Pattern.compile("/(?:[A-Za-z0-9_]{1,50}|i/web|i)/status/([1-9][0-9]{0,19})(?:/video/([1-4]))?/?");
    private volatile boolean closed;
    private final OkHttpClient client;
    XSource(){this(new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).callTimeout(12,TimeUnit.SECONDS).build());}
    XSource(OkHttpClient client){this.client=client;}
    static String[] identity(String raw){
        if(raw==null||raw.length()>8192)return null;Matcher m=URL.matcher(raw);
        while(m.find()){
            HttpUrl u=HttpUrl.parse(m.group().replaceAll("[)\\]!,.;?]+$",""));
            if(u==null||!u.username().isEmpty()||!u.password().isEmpty()||u.port()!=(u.isHttps()?443:80))continue;
            if(!java.util.Arrays.asList("x.com","www.x.com","twitter.com","www.twitter.com","mobile.twitter.com").contains(u.host()))continue;
            Matcher path=STATUS.matcher(u.encodedPath());if(path.matches())return new String[]{path.group(1),path.group(2)==null?"1":path.group(2)};
        }
        return null;
    }
    JSONObject resolve(String raw)throws Exception{
        String[] id=identity(raw);if(id==null)throw new IOException("Link X không hợp lệ");
        int part=Integer.parseInt(id[1]);
        try{
            BridgeLog.add("X · GraphQL · đang cấp guest token");
            JSONObject activation=get(XGraphql.activate(),"X · guest");
            String guest=activation.optString("guest_token");
            if(!guest.matches("[0-9]{1,30}"))throw new IOException("X · guest · token không hợp lệ");
            BridgeLog.add("X · GraphQL · đang lấy metadata");
            JSONObject result=XGraphql.parse(get(XGraphql.tweet(id[0],guest),"X · GraphQL"),id[0],part,this::vmap);
            BridgeLog.add("X · GraphQL · MP4 sẵn sàng");
            return result;
        }catch(Exception e){
            if(closed||Thread.currentThread().isInterrupted())throw new IOException("X · đã hủy");
            throw new IOException("X · chưa lấy được MP4 · "+category(e));
        }
    }
    XMetadata.Page profile(String handle,String cursor)throws Exception{
        if(!handle.matches("[A-Za-z0-9_]{1,15}")||cursor.length()>2048)throw new IOException("Tên tài khoản X không hợp lệ");
        HttpUrl.Builder url=HttpUrl.parse("https://api.fxtwitter.com/2/profile/"+handle+"/media").newBuilder().addQueryParameter("count","20");
        if(!cursor.isEmpty())url.addQueryParameter("cursor",cursor);
        return XMetadata.profile(get(url.build(),"FxEmbed","BiliDub"));
    }
    private JSONObject get(HttpUrl url,String label,String ua)throws Exception{
        return get(new Request.Builder().url(url).header("User-Agent",ua).header("Accept","application/json").build(),label);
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
        if(closed)throw new IOException("Đã hủy");
        Call call=client.newCall(request);
        if(closed)call.cancel();
        try(Response r=call.execute()){
            if(!r.isSuccessful()||r.body()==null)throw new IOException(label+" · HTTP "+r.code());
            if(r.body().source().request(2*1024*1024+1))throw new IOException(label+" · dữ liệu quá lớn");
            return r.body().string();
        }catch(java.io.InterruptedIOException e){throw new IOException(label+" · hết thời gian/chưa nhận đủ dữ liệu");}
        catch(IOException e){if(e.getMessage()!=null&&e.getMessage().startsWith(label+" · "))throw e;throw new IOException(label+" · "+e.getClass().getSimpleName());}
    }
    private static String category(Exception e){
        String msg=e.getMessage();
        if(msg!=null&&(msg.startsWith("X · ")||msg.startsWith("FxEmbed · ")))return msg;
        return e.getClass().getSimpleName();
    }
    public void close(){closed=true;client.dispatcher().cancelAll();client.connectionPool().evictAll();client.dispatcher().executorService().shutdown();}
}
