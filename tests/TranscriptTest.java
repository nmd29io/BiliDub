package io.nmd29.wvttsbridge.narration;
import java.util.concurrent.atomic.*;
import org.json.*;
class TranscriptTest {
 public static void main(String[] args)throws Exception{
  AtomicLong clock=new AtomicLong();
  Playback p=new Playback((src,rows,translation)->{translation.accept("translated "+rows.getString(0));return new byte[]{9};},new PlaybackTest(),clock::get,(a,b,c,d,e)->{});
  try{
   String id=p.load("zh",new JSONArray("[[0,2,'one'],[5,8,'two']]"));
   if(p.rowCount(id)!=2||p.rowCount("old")!=0||p.transcriptRevision("old")!=-1)throw new AssertionError();
   p.sync(NativePlaybackTest.state(id,1,0,true));
   if(p.activeRow(id)!=0||p.activeRow("old")!=-1)throw new AssertionError();
   for(int i=0;i<300&&p.row(id,0).text==null;i++)Thread.sleep(5);
   if(!"translated one".equals(p.row(id,0).text))throw new AssertionError();
   p.sync(NativePlaybackTest.state(id,2,3,false).put("seek",true));
   if(p.activeRow(id)!=-1)throw new AssertionError("caption gap");
   p.sync(NativePlaybackTest.state(id,3,5,true).put("seek",true));
   if(p.activeRow(id)!=1||p.row(id,1).start!=5)throw new AssertionError("cue seek");
   p.sync(new JSONObject().put("id",id).put("seq",4).put("close",true));
   if(p.rowCount(id)!=0||p.activeRow(id)!=-1)throw new AssertionError("stale");
  }finally{p.close();}
  System.out.println("PASS transcript count, translation, active row/gap, seek timestamp, close isolation");
 }
}
