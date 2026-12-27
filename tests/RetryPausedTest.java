package io.nmd29.wvttsbridge.narration;
import java.util.concurrent.atomic.*;
import org.json.*;
class RetryPausedTest {
 public static void main(String[] args)throws Exception{
  AtomicLong clock=new AtomicLong();AtomicBoolean ok=new AtomicBoolean(true);AtomicInteger attempts=new AtomicInteger();PlaybackTest out=new PlaybackTest();
  Playback p=new Playback((lang,cues,translated)->{
   attempts.incrementAndGet();String s=cues.getString(0);if(s.equals("two")&&!ok.get())throw new Playback.RenderFailure("fixture",null);
   translated.accept("VI:"+s);return new byte[]{7};
  },out,clock::get,(a,b,c,d,e)->{});
  try{
   String id=p.load("zh",new JSONArray("[[0,5,'one'],[5,10,'two']]"));
   p.sync(NativePlaybackTest.state(id,1,0,true));
   for(int i=0;i<200&&p.row(id,0).text==null;i++)Thread.sleep(5);
   if(!"VI:one".equals(p.row(id,0).text))throw new AssertionError();
   ok.set(false);clock.set(5000);p.sync(NativePlaybackTest.state(id,2,5,false).put("seek",true));
   // Ensure a manual retry works even after prefetch happened before pause.
   p.retryCurrent();
   for(int i=0;i<200&&p.renderError().isEmpty();i++)Thread.sleep(5);
   if(p.renderError().isEmpty())throw new AssertionError("expected failure");
   ok.set(true);if(!p.retryCurrent())throw new AssertionError("retry refused");
   for(int i=0;i<200&&!p.retryStatus().startsWith("Thử lại thành công");i++)Thread.sleep(5);
   if(!p.retryStatus().startsWith("Thử lại thành công"))throw new AssertionError(p.retryStatus());
   if(!"VI:one".equals(p.row(id,0).text)||!"VI:two".equals(p.row(id,1).text))throw new AssertionError("transcript lost");
   if(out.action.startsWith("play"))throw new AssertionError("played while paused");
  }finally{p.close();}
  System.out.println("PASS retry paused, retain earlier transcript, explicit result, no auto play");
 }
}
