package io.nmd29.wvttsbridge;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import org.json.*;

class SpeechSyncTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static final class Mixer implements Playback.Output {
        final Set<Integer> live=Collections.synchronizedSet(new LinkedHashSet<>());
        final List<Integer> starts=new CopyOnWriteArrayList<>();
        final List<Integer> resumes=new CopyOnWriteArrayList<>();
        final Map<Integer,Double> windows=new java.util.concurrent.ConcurrentHashMap<>();
        volatile int peak;volatile boolean paused;
        public void play(byte[] data,double left,double rate){throw new AssertionError("Expected cue-aware output");}
        public boolean supportsOverlap(){return true;}
        public boolean hasCue(int cue){return live.contains(cue);}
        public void playCue(int cue,byte[] data,double natural,double hard,double rate){live.add(cue);starts.add(cue);windows.put(cue,hard);peak=Math.max(peak,live.size());paused=false;}
        public void stopCue(int cue){live.remove(cue);}
        public void resumeCue(int cue,double natural,double hard,double rate){resumes.add(cue);windows.put(cue,hard);paused=false;}
        public void pause(){paused=true;}
        public void resume(double left,double rate){throw new AssertionError();}
        public void stop(){live.clear();}
    }
    static void ready(List<String> logs,int n)throws Exception{
        for(int i=0;i<400;i++){if(logs.stream().filter(x->x.startsWith("Ready")).count()>=n)return;Thread.sleep(5);}
        throw new AssertionError("not ready");
    }
    static void mode(SpeechSync.Mode mode)throws Exception{
        AtomicLong clock=new AtomicLong();Mixer out=new Mixer();List<String> logs=new CopyOnWriteArrayList<>();
        Playback p=new Playback((src,items,translated)->new byte[]{1},out,clock::get,(a,b,c,d,e)->{},logs::add);
        try{
            p.setSyncMode(mode);
            String id=p.load("vi",new JSONArray("[[0,0.6,'a'],[1,1.2,'b'],[1.5,1.8,'c'],[4,5,'d']]"));
            p.sync(PlaybackTest.state(id,1,0,true));ready(logs,4);p.tick();
            check(out.live.contains(0),"first");
            clock.set(700);p.tick();check(out.live.contains(0),"gap continues");
            clock.set(1000);p.tick();
            if(mode==SpeechSync.Mode.CUT)check(out.live.equals(Collections.singleton(1)),"cut");
            else if(mode==SpeechSync.Mode.QUEUE){
                check(out.live.equals(Collections.singleton(0)),"queue waits");
                out.live.remove(0);clock.set(1100);p.tick();check(out.live.equals(Collections.singleton(1)),"queue after completion");
            }else{
                check(out.live.containsAll(Arrays.asList(0,1)),"overlap");
                p.sync(PlaybackTest.state(id,2,1,false));check(out.paused,"pause all");
                p.sync(PlaybackTest.state(id,3,1,true));check(out.resumes.containsAll(Arrays.asList(0,1)),"resume all");
            }
            clock.set(1500);p.tick();
            check(out.peak<=SpeechSync.voices(mode),"voice limit");
            if(mode==SpeechSync.Mode.AUTO)check(!out.live.contains(0),"auto grace max 400ms");
            if(mode==SpeechSync.Mode.OVERLAP)check(!out.live.contains(0)&&out.live.contains(2),"evict oldest at third");
            p.sync(PlaybackTest.state(id,4,4,true).put("seek",true));ready(logs,4);p.tick();
            check(!out.live.contains(0)&&!out.live.contains(1),"seek clears overlap");
            p.sync(PlaybackTest.state(id,5,5,false).put("ended",true));check(out.live.isEmpty(),"end");
        }finally{p.close();}
    }
    public static void main(String[] args)throws Exception{
        for(SpeechSync.Mode mode:SpeechSync.Mode.values())mode(mode);
        check(SpeechSync.speed(1,2,2.4,1)==1,"natural speed");
        check(SpeechSync.speed(2,1,1.4,1)==1.5f,"speed capped");
        check(SpeechSync.end(SpeechSync.Mode.AUTO,4,10,2)==4.8,"wall grace on 2x");
        check(SpeechSync.end(SpeechSync.Mode.OVERLAP,9,10,1)==10,"video limit");
        check(SpeechSync.lookahead(5000,1,1)>15&&SpeechSync.lookahead(50000,2,.3)<=45,"adaptive horizon");
        // Real completion makes ducking end before the nominal caption deadline.
        AtomicLong clock=new AtomicLong();Mixer out=new Mixer();List<String> logs=new CopyOnWriteArrayList<>();
        Playback p=new Playback((src,items,tr)->new byte[]{1},out,clock::get,(a,b,c,d,e)->{},logs::add);
        try{
            String id=p.load("vi",new JSONArray("[[0,1,'a'],[4,5,'b']]"));
            p.sync(PlaybackTest.state(id,1,0,true));ready(logs,2);p.tick();
            check(p.speechActive(),"duck active");out.live.clear();check(!p.speechActive(),"natural completion unducks");
        }finally{p.close();}
        AtomicLong time=new AtomicLong();Mixer pair=new Mixer();List<String> tailLogs=new CopyOnWriteArrayList<>();
        Playback tail=new Playback((src,items,tr)->new byte[]{1},pair,time::get,(a,b,c,d,e)->{},tailLogs::add);
        try{
            tail.setSyncMode(SpeechSync.Mode.OVERLAP);
            String session=tail.source(new JSONObject().put("state","searching").put("route","/video/BV1o1rHBxEbe/?p=1")).getString("id");
            JSONObject info=new JSONObject().put("bvid","BV1o1rHBxEbe").put("part",1).put("aid","12345").put("cid","67890").put("duration",10).put("expected",10).put("title","Fixture").put("track","ai-zh").put("method","dm").put("verification","url").put("objectPath","/bfs/ai_subtitle/prod/12345678900123456789abcdef0123456789abcdef");
            tail.load(session,"vi",new JSONArray("[[0,1,'a'],[0,2,'b'],[4,5,'last']]"),info);
            tail.sync(PlaybackTest.state(session,1,0,false));ready(tailLogs,3);
            tail.sync(PlaybackTest.state(session,2,0,true));check(pair.live.containsAll(Arrays.asList(0,1)),"same-start dialogue");
            time.set(4000);tail.tick();check(pair.live.contains(2),"final cue");
            time.set(6000);tail.tick();check(pair.live.contains(2),"final speech survives end of caption");
            tail.sync(PlaybackTest.state(session,3,10,false).put("ended",true));check(pair.live.isEmpty(),"video end hard stop");
        }finally{tail.close();}
        System.out.println("PASS four sync modes, overlap bounds, gap, pause/resume, seek/end, adaptive horizon, completion ducking");
    }
}
