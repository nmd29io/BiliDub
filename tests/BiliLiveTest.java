package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.catalog.BiliSource;
import java.net.URI;
import java.util.concurrent.*;
import org.json.*;
/** JVM live test with normal TLS verification. On proxied test hosts pass JVM proxy/CA options. */
class BiliLiveTest {
 public static void main(String[] args)throws Exception{
   if(System.getenv("HTTPS_PROXY")!=null){URI p=URI.create(System.getenv("HTTPS_PROXY"));System.setProperty("https.proxyHost",p.getHost());System.setProperty("https.proxyPort",""+p.getPort());}
   ExecutorService exec=Executors.newFixedThreadPool(Math.min(3,args.length));
   java.util.List<Future<?>> jobs=new java.util.ArrayList<>();
   for(String link:args)jobs.add(exec.submit(()->{
     long start=System.nanoTime();
     try(BiliSource src=new BiliSource()){
       JSONObject b=src.resolve(link,step->System.out.println(step));
       JSONObject m=b.getJSONObject("metadata");
       NativeMedia n=new NativeMedia("test",b.getString("route"),m,b.getJSONObject("media"));
       System.out.println("PASS "+m.getString("bvid")+" CID="+m.getString("cid")+" duration="+n.duration+" cue="+b.getJSONArray("cues").length()+" DASH="+!n.audio.isEmpty()+" "+TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)+"ms");
     }return null;
   }));
   try{for(Future<?> j:jobs)j.get();}finally{exec.shutdownNow();}
 }
}
