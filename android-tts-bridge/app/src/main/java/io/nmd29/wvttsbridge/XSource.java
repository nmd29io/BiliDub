package io.nmd29.wvttsbridge;

import okhttp3.*;
import org.json.*;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

/** Public tweet embed metadata only: no X login, account cookies or third-party proxy. */
final class XSource implements AutoCloseable {
    private static final Pattern URL=Pattern.compile("https?://[^\\s<>]+",Pattern.CASE_INSENSITIVE);
    private static final Pattern STATUS=Pattern.compile("/(?:[A-Za-z0-9_]{1,50}|i/web|i)/status/([1-9][0-9]{0,19})(?:/video/([1-4]))?/?");
    private final OkHttpClient client=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(12,TimeUnit.SECONDS).build();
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
        HttpUrl url=HttpUrl.parse("https://cdn.syndication.twimg.com/tweet-result").newBuilder().addQueryParameter("id",id[0]).addQueryParameter("token",token(id[0])).build();
        try(Response r=client.newCall(new Request.Builder().url(url).header("User-Agent","BiliDub").build()).execute()){
            if(!r.isSuccessful()||r.body()==null)throw new IOException("X embed · HTTP "+r.code());
            if(r.body().source().request(2*1024*1024+1))throw new IOException("X embed quá lớn");
            return parse(new JSONObject(r.body().string()),id[0],Integer.parseInt(id[1]));
        }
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
            try{String candidate=NativeMedia.xCdn(v.getString("url"));long b=v.optLong("bitrate",0);if(b>bitrate){bitrate=b;best=candidate;}}catch(Exception ignored){}
        }
        if(best.isEmpty())throw new IOException("X · không có luồng MP4 công khai");
        String title=CueContext.bounded(data.optString("text","Video X").replaceAll("\\s+"," ").trim(),250);
        JSONObject user=data.optJSONObject("user");
        JSONObject meta=new JSONObject().put("platform","x").put("statusId",id).put("part",part).put("duration",duration).put("expected",duration)
            .put("title",title.isEmpty()?"Video X":title).put("author",user==null?"X":CueContext.bounded(user.optString("name","X"),100))
            .put("track","").put("method","none").put("verification","none");
        return new JSONObject().put("route","/x/status/"+id+"/video/"+part).put("source","none").put("metadata",meta)
            .put("cues",new JSONArray()).put("media",new JSONObject().put("video",best).put("qn",0)).put("subtitlePending",false);
    }
    public void close(){client.dispatcher().cancelAll();client.connectionPool().evictAll();client.dispatcher().executorService().shutdown();}
}
