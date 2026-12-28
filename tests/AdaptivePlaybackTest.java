package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.playback.PlaybackTiming;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.json.*;
public final class AdaptivePlaybackTest {
    public static final class Output implements Playback.Output {
        volatile int current=-1,starts,pauses,resumes;public volatile int stops;volatile double rate;volatile Runnable listener=()->{};
        public void play(byte[] data,double seconds,double rate){throw new AssertionError("legacy play");}
        public void pause(){pauses++;}
        public void resume(double seconds,double rate){throw new AssertionError("legacy resume");}
        public void stop(){current=-1;stops++;}
        public boolean hasCue(int cue){return current==cue;}
        public void playAdaptive(int cue,byte[] data,double value){SpeechSyncTest.check(current<0,"no overlap");current=cue;rate=value;starts++;}
        public void resumeAdaptive(int cue,double value){if(current==cue){rate=value;resumes++;}}
        public void onCompletion(Runnable value){listener=value;}
        void complete(){current=-1;listener.run();}
    }
    public static void waitFor(java.util.function.BooleanSupplier cond)throws Exception{for(int i=0;i<200&&!cond.getAsBoolean();i++)Thread.sleep(10);SpeechSyncTest.check(cond.getAsBoolean(),"timed out");}
    static JSONObject state(String id,long seq,double time,boolean run,boolean seek,boolean end,double rate)throws Exception{
        return new JSONObject().put("id",id).put("seq",seq).put("time",time).put("rate",rate).put("userRate",rate).put("native",true).put("playing",run).put("seek",seek).put("ended",end);
    }
    static void mergedSpeech()throws Exception{
        AtomicLong now=new AtomicLong(100);Output out=new Output();
        java.util.concurrent.atomic.AtomicReference<String> joined=new java.util.concurrent.atomic.AtomicReference<>("");
        Playback.Renderer renderer=new Playback.Renderer(){
            public byte[] render(String lang,JSONArray lines,java.util.function.Consumer<String> cb)throws Exception{cb.accept(lines.getString(0));return SpeechSyncTest.wav(500);}
            public void translateContext(String lang,JSONArray lines,CueContext ctx,java.util.function.Consumer<String> cb)throws Exception{cb.accept(lines.getString(0));}
            public boolean supportsMergedSpeech(){return true;}
            public byte[] synthesizeSpoken(String lang,String text,CueContext ctx){joined.set(text);return SpeechSyncTest.wav(1500);}
        };
        Playback p=new Playback(renderer,out,now::get,null);
        try{
            p.setMergePolicy(new CueMergePolicy(CueMergePolicy.FAST,400,6));
            String id=p.load("zh",new JSONArray("[[3,3.55,\"a\"],[3.6,4.15,\"b\"],[4.2,4.75,\"c\"],[10,11,\"d\"]]"));
            p.sync(state(id,1,0,false,false,false,1));waitFor(()->joined.get().equals("a b c"));
            p.sync(state(id,2,3,true,false,false,1));waitFor(()->out.current==0);
            SpeechSyncTest.check(p.row(id,1).text.equals("b"),"original transcript row remains separate");
            out.complete();p.sync(state(id,3,4.4,true,false,false,1));
            SpeechSyncTest.check(out.starts==1&&out.current<0,"merged members not spoken twice");
            p.sync(state(id,4,3.7,true,true,false,1));waitFor(()->out.current==1);
            SpeechSyncTest.check(out.starts==2,"seek within group starts from target cue");
        }finally{p.close();}
    }
    static void lazyMusic()throws Exception{
        AtomicLong now=new AtomicLong(100);Output out=new Output();
        java.util.concurrent.atomic.AtomicInteger silent=new java.util.concurrent.atomic.AtomicInteger();
        Playback p=new Playback(new Playback.Renderer(){
            public byte[] render(String lang,JSONArray lines,java.util.function.Consumer<String> cb)throws Exception{
                SpeechSyncTest.check(!MusicCue.isMusic(lines.getString(0)),"music must not synthesize");
                cb.accept(lines.getString(0));return SpeechSyncTest.wav(100);
            }
            public void translateContext(String lang,JSONArray lines,CueContext ctx,java.util.function.Consumer<String> cb)throws Exception{
                cb.accept("translated");silent.incrementAndGet();
            }
        },out,now::get,null);
        java.lang.reflect.Field field=Playback.class.getDeclaredField("music");field.setAccessible(true);
        try{
            p.setSkipMusic(true);
            JSONArray cues=new JSONArray();
            for(int i=0;i<7000;i++){
                JSONArray cue=new JSONArray().put(i*10).put(i*10+2).put(i==0||i==6999?"♪ sample":"dialogue");
                if(i==3500)cue.put(true); // Explicit metadata or legacy cached positive flag.
                cues.put(cue);
            }
            String id=p.load("zh",cues);
            synchronized(p){
                byte[] states=(byte[])field.get(p);
                for(int i=0;i<states.length;i++)SpeechSyncTest.check(states[i]==(i==3500?2:0),"no eager music scan");
                SpeechSyncTest.check(p.row(id,3500).music,"legacy metadata flag");
                Playback.Row snapshot=p.rowForSearch(id,6999);
                SpeechSyncTest.check(states[6999]==0,"bulk transcript snapshot does not classify");
                SpeechSyncTest.check(p.rowMusic(id,6999,snapshot)&&states[6999]==2,"lazy on transcript display");
                SpeechSyncTest.check(!p.row(id,5000).music&&states[5000]==1,"memoize dialogue too");
                SpeechSyncTest.check(states[4999]==0,"unseen cue stays unknown");
            }
            p.sync(state(id,1,0,true,false,false,1));waitFor(()->silent.get()>0);
            synchronized(p){
                byte[] states=(byte[])field.get(p);
                SpeechSyncTest.check(states[0]==2&&states[1000]==0,"classify only within current lookahead");
                SpeechSyncTest.check(out.current<0,"marked music does not play TTS");
            }
            p.sync(state(id,2,35000,false,true,false,1));waitFor(()->silent.get()>1);
            synchronized(p){
                byte[] states=(byte[])field.get(p);
                SpeechSyncTest.check(states[1000]==0&&states[3500]==2,"seek skips untouched cues");
            }
            id=p.load("zh",new JSONArray("[[0,2,'dialogue']]"));
            synchronized(p){SpeechSyncTest.check(((byte[])field.get(p))[0]==0&&!p.row(id,0).music,"new track resets memo");}
        }finally{p.close();}
    }
    public static void main(String[] args)throws Exception{
        lazyMusic();
        mergedSpeech();
        AtomicLong now=new AtomicLong(100);Output out=new Output();
        Playback p=new Playback((l,items,cb)->{cb.accept(items.getString(0));return SpeechSyncTest.wav(3200);},out,now::get,null);
        try{
            String id=p.load("zh",new JSONArray("[[0,1,\"a\"],[2,3,\"b\"],[4,6,\"c\"]]"));
            p.sync(state(id,1,0,true,false,false,1));waitFor(()->out.current==0);
            now.set(2100);p.sync(state(id,2,2,true,false,false,1));SpeechSyncTest.check(out.current==0&&out.starts==1,"cue stays across next start");
            p.sync(state(id,3,2,false,false,false,1));SpeechSyncTest.check(out.pauses>0&&out.current==0,"pause retains cue");
            p.sync(state(id,4,2,true,false,false,1.25));SpeechSyncTest.check(out.resumes>0&&out.rate>=1.25,"resume and rate change");
            // PiP / background reconfiguration: retain currently playing cue and pre-rendered queue.
            PlaybackTiming timing=new PlaybackTiming();timing.anchor(2,1.25,2100);
            int stops=out.stops,starts=out.starts;
            now.set(2350);PlaybackTiming.Result transition=timing.sample(2.1,1.25,2350,true,1,0);
            SpeechSyncTest.check(transition==PlaybackTiming.Result.WAITING,"surface seeking waits");
            p.sync(state(id,5,timing.position(),false,false,false,1.25).put("visible",false));
            now.set(2600);PlaybackTiming.Result resumed=timing.sample(2.2,1.25,2600,false,1,2);
            SpeechSyncTest.check(resumed==PlaybackTiming.Result.CONTINUOUS,"surface restart is not seek");
            p.sync(state(id,6,timing.position(),true,false,false,1.25).put("visible",true));
            SpeechSyncTest.check(out.current==0&&out.starts==starts&&out.stops==stops,"PiP retains audio and cue");
            // Repeated output interruptions and duplicate restart events must not
            // re-enqueue the current narration, even when the visible state flaps.
            long seq=6;
            for(int i=0;i<4;i++){
                long time=2650+i*100;now.set(time);
                SpeechSyncTest.check(timing.sample(2.2,1.25,time,true,3+i*2,2+i*2)==PlaybackTiming.Result.WAITING,"repeat reconfig");
                p.sync(state(id,++seq,timing.position(),false,false,false,1.25));
                now.set(time+50);
                SpeechSyncTest.check(timing.sample(2.2,1.25,time+50,false,3+i*2,4+i*2)==PlaybackTiming.Result.CONTINUOUS,"repeat restart");
                p.sync(state(id,++seq,timing.position(),true,false,false,1.25));
                SpeechSyncTest.check(out.starts==starts&&out.stops==stops&&out.current==0,"no duplicate TTS cue");
            }
            out.complete();waitFor(()->out.current==1);
            now.set(6100);p.sync(state(id,++seq,6,false,false,true,1));SpeechSyncTest.check(out.current==1,"EOF drains");
            out.complete();waitFor(()->out.current==2);out.complete();SpeechSyncTest.check(out.current<0,"EOF fully read");
            p.sync(state(id,++seq,0,true,true,false,1));waitFor(()->out.current==0);
            p.sync(state(id,++seq,4,true,true,false,1));waitFor(()->out.current==2);
            SpeechSyncTest.check(out.starts>=5,"seek replans");System.out.println("PASS adaptive playback queue, pause/resume, EOF, seek");
        }finally{p.close();}
    }
}


