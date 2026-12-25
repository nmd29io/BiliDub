package io.nmd29.wvttsbridge;

import org.json.*;
import java.util.concurrent.atomic.AtomicLong;

final class AsrPlaybackTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    static JSONObject state(String id,int seq,double at,boolean seek)throws Exception{
        return new JSONObject().put("id",id).put("seq",seq).put("time",at).put("rate",1).put("native",true).put("playing",false).put("seek",seek);
    }
    public static void main(String[] args)throws Exception{
        check(AsrWindow.next(4,20,60,2)==23.5,"skip stale windows");
        check(AsrWindow.ready(14,0,60)&&!AsrWindow.ready(15,0,60),"bounded ahead");
        check(!AsrWindow.publish(4,4),"no expired cues");
        byte[] wav=AsrWindow.wave(new float[64000]);
        check(wav.length==128044&&wav[0]=='R'&&wav[8]=='W',"PCM16 WAV");
        float[] samples=new float[64000];java.util.Arrays.fill(samples,16000,32000,.1f);
        double[] bounds=AsrWindow.bounds(samples,10,14);
        check(bounds[0]>10&&bounds[1]<14,"trim clear leading/trailing silence");
        AtomicLong now=new AtomicLong(10);
        AdaptivePlaybackTest.Output out=new AdaptivePlaybackTest.Output();
        Playback p=new Playback((lang,items,cb)->{cb.accept(items.getString(0));return SpeechSyncTest.wav(100);},out,now::get,null);
        try{
            String route="/video/BV1234567890/?p=1";
            String id=p.source(new JSONObject().put("state","searching").put("route",route)).getString("id");
            JSONObject m=new JSONObject().put("bvid","BV1234567890").put("aid","1").put("cid","2").put("part",1).put("duration",60).put("expected",60).put("title","test").put("track","").put("method","none").put("verification","none");
            p.load(id,"none",new JSONArray(),m);
            p.sync(state(id,1,0,false));check(p.beginAsr(id,"zh","local"),"fallback only");
            long gen=p.asrGeneration(id);
            check(p.appendAsr(id,gen,2,4,"a"),"first window");
            int stops=out.stops;
            check(p.appendAsr(id,gen,4,8,"b"),"append second");
            check(p.rowCount(id)==2&&out.stops==stops,"append does not reset TTS");
            check(!p.appendAsr(id,gen,3,5,"overlap"),"reject overlap");
            check(p.row(id,0).original.equals("a"),"retain original");
            p.sync(state(id,2,20,false));check(!p.appendAsr(id,gen,8,12,"late"),"reject late result");
            java.util.concurrent.atomic.AtomicInteger seeks=new java.util.concurrent.atomic.AtomicInteger();p.onAsrSeek(id,seeks::incrementAndGet);
            p.sync(state(id,3,30,true));check(seeks.get()==1,"cancel request on seek");
            check(p.rowCount(id)==0&&!p.appendAsr(id,gen,32,36,"stale"),"seek invalidates old generation immediately");
            long gen2=p.asrGeneration(id);
            check(p.appendAsr(id,gen2,30,34,"new"),"seek accepts new window");
            p.source(new JSONObject().put("state","close").put("id",id));
            check(!p.appendAsr(id,gen2,34,38,"closed"),"closed session rejects stale cue");
        }finally{p.close();}
        System.out.println("PASS ASR bounded windows, WAV, silence bounds, incremental timeline, late and seek generation guard");
    }
}
