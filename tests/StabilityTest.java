package io.nmd29.wvttsbridge.narration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;
class StabilityTest {
  static void check(boolean ok){if(!ok)throw new AssertionError();}
  static void waitFor(java.util.function.BooleanSupplier condition)throws Exception{
    for(int i=0;i<300&&!condition.getAsBoolean();i++)Thread.sleep(5);
    check(condition.getAsBoolean());
  }
  public static void main(String[] args)throws Exception{
    AtomicLong clock=new AtomicLong();AtomicInteger calls=new AtomicInteger();
    AtomicBoolean interrupted=new AtomicBoolean();CountDownLatch first=new CountDownLatch(1);
    PlaybackTest out=new PlaybackTest();
    Playback p=new Playback((src,cues,tr)->{
      calls.incrementAndGet();
      if(cues.getString(0).equals("old")){first.countDown();try{Thread.sleep(30000);}catch(InterruptedException e){interrupted.set(true);throw e;}}
      tr.accept("new");return new byte[]{7};
    },out,clock::get,(a,b,c,d,e)->{});
    try {
      String id=p.load("zh",new JSONArray("[[0,4,'old'],[20,25,'new']]"));
      p.sync(NativePlaybackTest.state(id,1,0,true));check(first.await(1,TimeUnit.SECONDS));
      p.sync(NativePlaybackTest.state(id,2,20,true).put("seek",true));
      waitFor(interrupted::get);waitFor(()->out.action.equals("play7"));
      check(p.currentRow(id)!=null);
      p.sync(NativePlaybackTest.state(id,3,15,false).put("seek",true));check(p.currentRow(id)==null);
      int count=calls.get();
      p.sync(NativePlaybackTest.state(id,4,20,true).put("seek",true));
      waitFor(()->out.action.equals("play7"));check(calls.get()==count);
    }finally{p.close();}
    AtomicLong now=new AtomicLong();AtomicInteger attempts=new AtomicInteger();
    Playback q=new Playback((src,cues,tr)->{if(attempts.incrementAndGet()==1)throw new Playback.RenderFailure("test",null);return new byte[]{8};},out,now::get,(a,b,c,d,e)->{});
    try {
      String id=q.load("zh",new JSONArray("[[0,10,'test']]"));
      q.sync(NativePlaybackTest.state(id,1,0,true));waitFor(()->!q.renderError().isEmpty());
      now.set(3100);q.sync(NativePlaybackTest.state(id,2,3.1,true));waitFor(()->out.action.equals("play8"));check(q.renderError().isEmpty());
    }finally{q.close();}
    System.out.println("PASS cancellation, seek cache, native caption gap, automatic retry");
  }
}
