package io.nmd29.wvttsbridge.narration;
import java.util.concurrent.atomic.*;
import org.json.*;
class RetryPlaybackTest {
  public static void main(String[] args)throws Exception{
    AtomicLong time=new AtomicLong(); AtomicInteger attempts=new AtomicInteger(); AtomicBoolean ok=new AtomicBoolean();
    PlaybackTest out=new PlaybackTest();
    Playback p=new Playback((src,cues,translated)->{
      attempts.incrementAndGet();
      if(!ok.get())throw new Playback.RenderFailure("Lỗi dịch · test",null);
      translated.accept("Xin chào");return new byte[]{7};
    },out,time::get,(a,b,c,d,e)->{});
    try{
      String id=p.load("zh",new JSONArray("[[0,10,'你好'],[12,20,'谢谢']]"));
      p.sync(NativePlaybackTest.state(id,1,0,true));
      for(int i=0;i<200&&p.renderError().isEmpty();i++)Thread.sleep(5);
      PlaybackTest.check(!p.renderError().isEmpty());
      int before=attempts.get();time.set(2000);
      p.sync(NativePlaybackTest.state(id,2,2,true));
      Thread.sleep(30);PlaybackTest.check(before==attempts.get());
      ok.set(true);p.refreshRenderer();
      for(int i=0;i<200&&!out.action.equals("play7");i++)Thread.sleep(5);
      PlaybackTest.check(p.renderError().isEmpty());PlaybackTest.check(out.action.equals("play7"));
      p.sync(NativePlaybackTest.state(id,3,2.1,false));PlaybackTest.check(out.action.equals("paused"));
      System.out.println("PASS a failure blocks requests; retry clears error and plays in same session; pause works");
    }finally{p.close();}
  }
}
