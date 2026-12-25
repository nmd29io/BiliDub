package io.nmd29.wvttsbridge;

import okhttp3.*;
import org.json.*;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

/** Public X metadata: direct embed, then FxEmbed without credentials. */
final class XSource implements AutoCloseable {
    private static final Pattern URL=Pattern.compile("https?://[^\\s<>]+",Pattern.CASE_INSENSITIVE);
    private static final Pattern STATUS=Pattern.compile("/(?:[A-Za-z0-9_]{1,50}|i/web|i)/status/([1-9][0-9]{0,19})(?:/video/([1-4]))?/?");
    private volatile boolean closed;
    private final OkHttpClient client;
    XSource(){this(new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(6,TimeUnit.SECONDS).build());}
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
    // Public embed widget uses a base-36 representation of (Number(id)/1e15)*PI.
    static String token(String id){
        double x=(Double.parseDouble(id)/1e15)*Math.PI;
        long whole=(long)x;double fraction=x-whole,delta=Math.ulp(x)*.5;
        String digits="0123456789abcdefghijklmnopqrstuvwxyz";StringBuilder tail=new StringBuilder();
        if(fraction>=delta){
            for(int i=0;i<64;i++){
                fraction*=36;delta*=36;int digit=(int)fraction;tail.append(digits.charAt(digit));fraction-=digit;
                if((fraction>.5||fraction==.5&&(digit&1)!=0)&&fraction+delta>1){
                    int at=tail.length()-1;while(at>=0&&tail.charAt(at)=='z')at--;
                    if(at<0){whole++;tail.setLength(0);}else{tail.setCharAt(at,digits.charAt(digits.indexOf(tail.charAt(at))+1));tail.setLength(at+1);}break;
                }
                if(fraction<delta)break;
            }
        }
        return (Long.toString(whole,36)+tail).replace("0","");
    }
    JSONObject resolve(String raw)throws Exception{
        String[] id=identity(raw);if(id==null)throw new IOException("Link X không hợp lệ");
        int part=Integer.parseInt(id[1]);
        HttpUrl url=HttpUrl.parse("https://cdn.syndication.twimg.com/tweet-result").newBuilder().addQueryParameter("id",id[0]).addQueryParameter("token",token(id[0])).build();
        try{
            JSONObject result=parse(get(url,"X embed","Googlebot"),id[0],part);
            BridgeLog.add("X · embed · MP4 sẵn sàng");return result;
        }catch(Exception e){
            if(closed||Thread.currentThread().isInterrupted())throw new IOException("X · đã hủy");
            BridgeLog.add("X · embed thất bại · "+category(e)+" · thử FxEmbed");
        }
        try{
            JSONObject result=XMetadata.fx(get(HttpUrl.parse("https://api.fxtwitter.com/2/status/"+id[0]),"FxEmbed","BiliDub"),id[0],part);
            BridgeLog.add("X · FxEmbed · MP4 sẵn sàng");return result;
        }catch(Exception e){throw new IOException("X · embed/FxEmbed chưa lấy được MP4 · "+category(e));}
    }
    XMetadata.Page profile(String handle,String cursor)throws Exception{
        if(!handle.matches("[A-Za-z0-9_]{1,15}")||cursor.length()>2048)throw new IOException("Tên tài khoản X không hợp lệ");
        HttpUrl.Builder url=HttpUrl.parse("https://api.fxtwitter.com/2/profile/"+handle+"/media").newBuilder().addQueryParameter("count","20");
        if(!cursor.isEmpty())url.addQueryParameter("cursor",cursor);
        return XMetadata.profile(get(url.build(),"FxEmbed","BiliDub"));
    }
    private JSONObject get(HttpUrl url,String label,String ua)throws Exception{
        if(closed)throw new IOException("Đã hủy");
        Call call=client.newCall(new Request.Builder().url(url).header("User-Agent",ua).header("Accept","application/json").build());
        if(closed)call.cancel();
        try(Response r=call.execute()){
            if(!r.isSuccessful()||r.body()==null)throw new IOException(label+" · HTTP "+r.code());
            if(r.body().source().request(2*1024*1024+1))throw new IOException(label+" · dữ liệu quá lớn");
            return new JSONObject(r.body().string());
        }
    }
    private static String category(Exception e){
        String msg=e.getMessage();
        if(msg!=null&&(msg.startsWith("X · ")||msg.startsWith("X embed · ")||msg.startsWith("FxEmbed · ")))return msg;
        return e.getClass().getSimpleName();
    }
    static JSONObject parse(JSONObject data,String id,int part)throws Exception{
        if(!id.equals(data.optString("id_str")))throw new IOException("X · ID không khớp hoặc bài không công khai");
        JSONArray media=data.optJSONArray("mediaDetails");
        if(media==null)throw new IOException("X · không có video công khai");
        JSONObject selected=null;int count=0;
        for(int i=0;i<media.length();i++){JSONObject m=media.optJSONObject(i);if(m!=null&&"video".equals(m.optString("type"))&&++count==part){selected=m;break;}}
        if(selected==null)throw new IOException("X · video không khả dụng");
        JSONObject info=selected.getJSONObject("video_info");double duration=info.optLong("duration_millis")/1000.0;
        if(duration<=0||duration>86400)throw new IOException("X · thiếu thời lượng video");
        JSONArray variants=info.getJSONArray("variants");String best="";long bitrate=-1;
        for(int i=0;i<variants.length();i++){
            JSONObject v=variants.optJSONObject(i);if(v==null||!"video/mp4".equals(v.optString("content_type")))continue;
            try{String candidate=XMetadata.mp4(v.getString("url"));long b=v.optLong("bitrate",0);if(b>bitrate){bitrate=b;best=candidate;}}catch(Exception ignored){}
        }
        if(best.isEmpty())throw new IOException("X · không có luồng MP4 công khai");
        JSONObject user=data.optJSONObject("user");
        return XMetadata.result(id,part,duration,data.optString("text"),user==null?"X":user.optString("name","X"),best,0,0);
    }
    public void close(){closed=true;client.dispatcher().cancelAll();client.connectionPool().evictAll();client.dispatcher().executorService().shutdown();}
}
