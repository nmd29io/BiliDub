package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.narration.Playback;
import io.nmd29.wvttsbridge.narration.AdaptivePlaybackTest;
import io.nmd29.wvttsbridge.narration.SpeechSyncTest;

import org.json.*;
import java.util.concurrent.atomic.AtomicLong;

final class AsrPlaybackTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    static JSONObject state(String id,int seq,double at,boolean seek)throws Exception{
        return new JSONObject().put("id",id).put("seq",seq).put("time",at).put("rate",1).put("native",true).put("playing",false).put("seek",seek);
    }
    static void deferredTrack()throws Exception{
        AtomicLong now=new AtomicLong(10);
        AdaptivePlaybackTest.Output out=new AdaptivePlaybackTest.Output();
        Playback p=new Playback((lang,items,cb)->{cb.accept(items.getString(0));return SpeechSyncTest.wav(100);},out,now::get,(a,b,c,d,e)->{});
        String route="/video/BV1234567890/?p=1";
        JSONObject pending=new JSONObject().put("bvid","BV1234567890").put("aid","1").put("cid","2").put("part",1)
            .put("duration",60).put("expected",60).put("title","test").put("track","").put("method","none").put("verification","none").put("objectPath","");
        JSONObject track=new JSONObject(pending.toString()).put("track","zh").put("method","wbi").put("verification","query").put("objectPath","/test.json");
        JSONArray cues=new JSONArray().put(new JSONArray().put(0).put(3).put("first")).put(new JSONArray().put(10).put(15).put("current")).put(new JSONArray().put(20).put(25).put("next"));
        try{
            String old=p.source(new JSONObject().put("state","searching").put("route",route)).getString("id");
            p.load(old,"none",new JSONArray(),pending);
            String id=p.source(new JSONObject().put("state","searching").put("route",route)).getString("id");
            p.load(id,"none",new JSONArray(),pending);
            p.sync(state(id,1,12,false));
            try{p.attachDeferred(old,"zh",cues,track);throw new AssertionError("old session accepted");}catch(IllegalArgumentException expected){}
            try{p.attachDeferred(id,"zh",cues,new JSONObject(track.toString()).put("cid","9"));throw new AssertionError("wrong CID accepted");}catch(IllegalArgumentException expected){}
            p.attachDeferred(id,"zh",cues,track);
            p.sync(state(id,2,12,false));
            check(p.rowCount(id)==3&&p.activeRow(id)==1,"late softsub uses current MPV position");
            check(!p.beginAsr(id,"zh","local"),"ASR cannot replace validated softsub");
            try{p.attachDeferred(id,"zh",cues,track);throw new AssertionError("duplicate track accepted");}catch(IllegalArgumentException expected){}
        }finally{p.close();}
    }
    static void lazyRestore()throws Exception{
        java.util.concurrent.CountDownLatch rendering=new java.util.concurrent.CountDownLatch(1),releaseRender=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean restored=new java.util.concurrent.atomic.AtomicBoolean();
        Playback p=new Playback(new Playback.Renderer(){
            public boolean deferRestore(){return true;}
            public java.util.Map<Integer,String> restore(String track,String lang,String group,String[] keys){
                if(keys.length==0)return java.util.Collections.emptyMap();
                restored.set(true);return java.util.Map.of(0,"stale",1,"cached later");
            }
            public byte[] render(String lang,JSONArray items,java.util.function.Consumer<String> cb)throws Exception{
                rendering.countDown();releaseRender.await(2,java.util.concurrent.TimeUnit.SECONDS);cb.accept("first fresh");return SpeechSyncTest.wav(100);
            }
        },new AdaptivePlaybackTest.Output(),()->10L,null);
        try{
            String route="/video/BV1234567890/?p=1";
            JSONObject pending=new JSONObject().put("bvid","BV1234567890").put("aid","1").put("cid","2").put("part",1)
                .put("duration",60).put("expected",60).put("title","test").put("track","").put("method","none").put("verification","none").put("objectPath","");
            JSONObject track=new JSONObject(pending.toString()).put("track","zh").put("method","wbi").put("verification","query").put("objectPath","/test.json");
            String id=p.source(new JSONObject().put("state","searching").put("route",route)).getString("id");
            p.load(id,"none",new JSONArray(),pending);
            p.attachDeferred(id,"zh",new JSONArray("[[0,3,\"first\"],[40,45,\"later\"]]"),track);
            check(!restored.get(),"attach must not hydrate whole DB");
            p.sync(state(id,1,0,false));
            check(rendering.await(2,java.util.concurrent.TimeUnit.SECONDS)&&!restored.get(),"priority current cue");
            releaseRender.countDown();
            AdaptivePlaybackTest.waitFor(()->"cached later".equals(p.row(id,1).text));
            check("first fresh".equals(p.row(id,0).text),"late restore cannot replace fresh translation");
        }finally{releaseRender.countDown();p.close();}
    }
    static void xTimeline()throws Exception{
        AtomicLong now=new AtomicLong(10);
        AdaptivePlaybackTest.Output out=new AdaptivePlaybackTest.Output();
        Playback p=new Playback((lang,items,cb)->{cb.accept(items.getString(0));return SpeechSyncTest.wav(100);},out,now::get,null);
        try{
            String status="1800000000000000000",route="/x/status/"+status+"/video/1";
            String id=p.source(new JSONObject().put("state","searching").put("route",route)).getString("id");
            JSONObject m=new JSONObject().put("platform","x").put("statusId",status).put("part",1).put("duration",60).put("expected",60).put("title","X video").put("track","").put("method","none").put("verification","none");
            p.load(id,"none",new JSONArray(),m);
            p.sync(state(id,1,0,false));check(p.beginAsr(id,"en","test"),"X starts ASR without CID");
            check(p.appendAsr(id,p.asrGeneration(id),1,4,"public speech"),"X ASR appends to playback");
            check(p.rowCount(id)==1&&p.row(id,0).original.equals("public speech"),"X transcript");
        }finally{p.close();}
    }
    public static void main(String[] args)throws Exception{
        deferredTrack();lazyRestore();xTimeline();
        for(String noise:new String[]{null,"","   ",".","...","。","…","?!","\u200b。","· - ♪"})
            check(Playback.cleanAsrText(noise).isEmpty(),"reject non-speech ASR output");
        for(String speech:new String[]{"嗯。","好!","Yes.","Ừ.","1","あ","안녕!"})
            check(Playback.cleanAsrText(speech).equals(speech),"retain real short/multilingual speech");
        check(Playback.cleanAsrText("  hello\n  world. ").equals("hello world."),"normalize whitespace");
        check(AsrWindow.next(4,20,60,2)==24,"skip stale windows");
        check(AsrWindow.grid(19.9)==16&&AsrWindow.next(16,19.9,60,2)==16,"seek reuses absolute segment");
        check(AsrWindow.next(59.5,59.2,59.5,2)==59.5,"partial final segment does not repeat");
        check(AsrWindow.ready(14,0,60)&&!AsrWindow.ready(15,0,60),"bounded ahead");
        check(!AsrWindow.publish(4,4),"no expired cues");
        byte[] wav=AsrWindow.wave(new float[64000]);
        check(wav.length==128044&&wav[0]=='R'&&wav[8]=='W',"PCM16 WAV");
        float[] samples=new float[64000];java.util.Arrays.fill(samples,16000,32000,.1f);
        double[] bounds=AsrWindow.bounds(samples,10,14);
        check(bounds[0]>10&&bounds[1]<14,"trim clear leading/trailing silence");
        AtomicLong now=new AtomicLong(10);
        AdaptivePlaybackTest.Output out=new AdaptivePlaybackTest.Output();
        Playback p=new Playback((lang,items,cb)->{cb.accept(items.getString(0));return SpeechSyncTest.wav(100);},out,now::get,(a,b,c,d,e)->{});
        try{
            String route="/video/BV1234567890/?p=1";
            String id=p.source(new JSONObject().put("state","searching").put("route",route)).getString("id");
            JSONObject m=new JSONObject().put("bvid","BV1234567890").put("aid","1").put("cid","2").put("part",1).put("duration",60).put("expected",60).put("title","test").put("track","").put("method","none").put("verification","none");
            p.load(id,"none",new JSONArray(),m);
            p.sync(state(id,1,0,false));check(p.beginAsr(id,"zh","local"),"fallback only");
            long gen=p.asrGeneration(id);
            check(!p.appendAsr(id,gen,0,2,"."),"silent punctuation must not enter timeline");
            check(p.rowCount(id)==0,"no translation/TTS cue for silence");
            check(p.appendAsr(id,gen,2,4,"a"),"first window");
            int stops=out.stops;
            check(p.appendAsr(id,gen,4,8,"b"),"append second");
            check(p.rowCount(id)==2&&out.stops==stops,"append does not reset TTS");
            check(!p.appendAsr(id,gen,3,5,"overlap"),"reject overlap");
            check(p.row(id,0).original.equals("a"),"retain original");
            p.sync(state(id,2,20,false));check(!p.appendAsr(id,gen,8,12,"late"),"reject late result");
            java.util.concurrent.atomic.AtomicInteger seeks=new java.util.concurrent.atomic.AtomicInteger();p.onAsrSeek(id,seeks::incrementAndGet);
            p.sync(state(id,3,30,true));check(seeks.get()==1,"cancel request on seek");
            check(p.rowCount(id)==2&&!p.appendAsr(id,gen,32,36,"stale"),"seek retains transcript and rejects old generation");
            long gen2=p.asrGeneration(id);
            check(p.appendAsr(id,gen2,30,34,"new"),"seek accepts new window");
            p.sync(state(id,4,8,true));long gen3=p.asrGeneration(id);
            check(p.appendAsr(id,gen3,10,14,"gap"),"backward seek fills previously unrecognized gap");
            check(p.rowCount(id)==4&&p.row(id,2).original.equals("gap")&&p.row(id,3).original.equals("new"),"keeps both sides in chronological order");
            check(!p.appendAsr(id,gen3,10,14,"gap"),"deduplicates cached windows");
            p.sync(state(id,5,30,true));
            check(p.stopAsr(id)&&p.rowCount(id)==0,"stopping ASR clears only fallback cues");
            check(p.beginAsr(id,"auto","local"),"restart ASR in autodetect mode");
            long autoGen=p.asrGeneration(id);
            check(p.appendAsr(id,autoGen,32,36,"hello","en"),"auto language first cue");
            check(p.appendAsr(id,autoGen,36,40,"你好","zh"),"auto language switch cue");
            check(p.rowCount(id)==2&&!p.appendAsr(id,gen2,40,44,"old model"),"old model generation rejected");
            p.source(new JSONObject().put("state","close").put("id",id));
            check(!p.appendAsr(id,gen2,34,38,"closed"),"closed session rejects stale cue");
            String reopened=p.source(new JSONObject().put("state","searching").put("route",route)).getString("id");
            p.load(reopened,"none",new JSONArray(),m);
            p.sync(state(reopened,1,30,false));
            check(p.beginAsr(reopened,"auto","local"),"resume ASR");
            long resumed=p.asrGeneration(reopened);
            java.util.List<Playback.CachedCue> saved=java.util.Arrays.asList(
                new Playback.CachedCue(2,4,"past","zh",true),
                new Playback.CachedCue(29,32,"current","en",true),
                new Playback.CachedCue(54,58,"future","zh",true));
            check(p.restoreAsr(id,resumed,saved)==0&&p.restoreAsr(reopened,resumed-1,saved)==0,"stale restore rejected");
            check(p.restoreAsr(reopened,resumed,saved)==3,"reopen restores both sides of resume point");
            check(p.activeRow(reopened)==1&&p.row(reopened,0).original.equals("past")&&p.row(reopened,2).original.equals("future"),"resume position and history");
            check(p.restoreAsr(reopened,resumed,saved)==0&&!p.appendAsr(reopened,resumed,29,32,"current"),"no duplicate rows");
            check(p.appendAsr(reopened,resumed,36,40,"new"),"fill gap after restore");
            p.sync(state(reopened,2,3,true));
            check(p.activeRow(reopened)==0&&p.rowCount(reopened)==4,"seek into restored history");
        }finally{p.close();}
        System.out.println("PASS deferred track session/CID/current-position guard; ASR bounded windows, WAV, silence bounds, incremental timeline, late and seek generation guard");
    }
}

