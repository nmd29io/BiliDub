package io.nmd29.wvttsbridge;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import org.json.*;

/** Real public guest requests only. Never prints signed URLs, certificates' keys or cookies.
 * A network result on a CI runner is not a result on the Android handset. */
public final class BiliCdnLiveTest {
    static final String[] VIDEOS={"BV1eCnQ64E2W","BV1R9UGzeEHG"};
    static final OkHttpClient HTTP=new OkHttpClient.Builder().callTimeout(12,TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
    static JSONObject legacy(HttpUrl input,int max)throws Exception {
        HttpUrl url=input.encodedPath().equals("/x/player/wbi/playurl")?
            input.newBuilder().encodedPath("/x/player/playurl").build():input;
        if(!BiliCookie.api(url)) throw new IOException("not API");
        Request req=new Request.Builder().url(url).header("User-Agent","VoiceBridge/0.2.19")
            .header("Referer",BiliPlaySession.REFERER).header("Accept","application/json").build();
        try(Response response=HTTP.newCall(req).execute()){
            System.out.println("  API "+url.encodedPath()+" HTTP="+response.code());
            if(!response.isSuccessful()) throw new IOException("API HTTP "+response.code());
            if(response.body()==null||response.body().source().request((long)max+1))throw new IOException("body");
            JSONObject json=new JSONObject(response.body().string());
            System.out.println("  API code="+json.optInt("code",-999));
            return json;
        }
    }
    static boolean probe(String source,String ca,String label)throws Exception {
        if(source.isEmpty()) {System.out.println("  "+label+" absent");return false;}
        String valid=NativeMedia.cdn(source);
        java.util.List<String> args=new java.util.ArrayList<>(java.util.Arrays.asList("curl","--silent","--range","0-1048575","--max-filesize","2097152","--connect-timeout","5","--max-time","10","--output","/dev/null","--write-out","%{http_code} %{ssl_verify_result}","--user-agent",BiliPlaySession.PLAYBACK_UA,"--referer",BiliPlaySession.REFERER));
        if(!ca.isEmpty()){args.add("--cacert");args.add(ca);}
        args.add(valid);
        Process p=new ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        if(!p.waitFor(15,TimeUnit.SECONDS)){p.destroyForcibly();System.out.println("  "+label+" timeout");return false;}
        String result=new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8).trim();
        if(!result.matches("[0-9]{3} [0-9]+"))result="000 unknown";
        System.out.println("  "+label+" host="+NativeMedia.cdnHost(valid)+" HTTP/TLSverify="+result+" curlExit="+p.exitValue());
        return p.exitValue()==0&&result.startsWith("206 0");
    }
    public static void main(String[] args)throws Exception{
        int successes=0,attempts=0;
        for(String id:VIDEOS) for(boolean old:new boolean[]{false,true}){
            attempts++;
            System.out.println("VIDEO "+id+" qn32 "+(old?"legacy-guest":"current-guest"));
            try(BiliSource source=new BiliSource()){
                JSONObject body=old?BiliSource.resolveVideoMedia(new BiliSource.Video(id,1),BiliCdnLiveTest::legacy,s->{},32):
                    source.resolveMedia("https://www.bilibili.com/video/"+id+"/",s->{},32);
                NativeMedia media=new NativeMedia("test",body.getString("route"),body.getJSONObject("metadata"),body.getJSONObject("media"));
                System.out.println("  response qn="+media.apiQuality);
                boolean systemVideo=probe(media.video,"","video system CA");
                boolean mpvVideo=probe(media.video,args[0],"video MPV bundle");
                boolean systemAudio=probe(media.audio,"","audio system CA");
                boolean mpvAudio=probe(media.audio,args[0],"audio MPV bundle");
                if(systemVideo&&mpvVideo&&systemAudio&&mpvAudio)successes++;
            }catch(Exception e){
                System.out.println("  API/resolve failed: "+e.getClass().getSimpleName());
                if(!old)System.out.println(BridgeLog.snapshot());
            }finally{BridgeLog.clear();}
        }
        System.out.println("Live cases passing all four range requests: "+successes+"/"+attempts);
        if(successes!=attempts)throw new AssertionError("live network result incomplete/denied; inspect HTTP/TLS above");
    }
}
