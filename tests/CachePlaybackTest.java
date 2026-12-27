package io.nmd29.wvttsbridge.narration;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.json.*;
final class CachePlaybackTest {
 public static void main(String[] args)throws Exception{
  AtomicLong clock=new AtomicLong();AtomicReference<String> track=new AtomicReference<>();AtomicBoolean reused=new AtomicBoolean(),force=new AtomicBoolean();
  Playback.Renderer r=new Playback.Renderer(){
   public byte[] render(String s,JSONArray lines,java.util.function.Consumer<String> out){throw new AssertionError("context path");}
   public Map<Integer,String> restore(String key,String source){track.set(key);return Collections.singletonMap(0,"disk translation");}
   public byte[] renderContext(String s,JSONArray lines,CueContext ctx,java.util.function.Consumer<String> out){
    if(ctx.index==0){reused.set("disk translation".equals(ctx.existing));if(ctx.force)force.set(true);}
    out.accept(ctx.force?"retried":ctx.existing!=null?ctx.existing:"fresh");return new byte[]{1};
   }
  };
  Playback p=new Playback(r,new PlaybackTest(),clock::get,(a,b,c,d,e)->{});
  try{
   JSONArray cues=new JSONArray("[[0,5,'one'],[5,10,'two']]");
   String id=p.load("zh",cues);String key=track.get();
   if(!"disk translation".equals(p.row(id,0).text))throw new AssertionError("hydrate before playback");
   p.sync(NativePlaybackTest.state(id,1,0,false));
   for(int i=0;i<200&&!reused.get();i++)Thread.sleep(5);
   if(!reused.get())throw new AssertionError("cached context missing");
   p.refreshRenderer(true);if(!"disk translation".equals(p.row(id,0).text))throw new AssertionError("voice change lost translation");
   if(!p.retryCurrent())throw new AssertionError("retry refused");
   for(int i=0;i<200&&!force.get();i++)Thread.sleep(5);
   if(!force.get())throw new AssertionError("manual retry not forced");
   p.sync(new JSONObject().put("id",id).put("seq",2).put("close",true));
   String again=p.load("zh",cues);if(!key.equals(track.get())||!"disk translation".equals(p.row(again,0).text))throw new AssertionError("reopen");
  }finally{p.close();}
  System.out.println("PASS transcript hydrate/reopen, stable track, TTS-only refresh and forced retry");
 }
}
