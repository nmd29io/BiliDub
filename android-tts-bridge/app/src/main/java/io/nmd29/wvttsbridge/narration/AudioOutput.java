package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;

import android.content.Context;
import android.media.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Narration has one voice; completion, not subtitle deadlines, releases it. Preview keeps its own time window. */
public final class AudioOutput implements Playback.Output {
    private final HandlerThread thread=new HandlerThread("BiliDub-audio");
    private final Handler handler;
    private final AtomicInteger generation=new AtomicInteger();
    private final AtomicInteger serial=new AtomicInteger();
    private final Map<Integer,Integer> live=new ConcurrentHashMap<>();
    private final LinkedHashMap<Integer,Voice> voices=new LinkedHashMap<>();
    private volatile boolean closed;
    private volatile float volume=1f;
    private volatile Runnable completion=()->{};
    private static final class Meter {final int cue;final double left,rate;final long at;final boolean running;Meter(int cue,double left,double rate,boolean running){this.cue=cue;this.left=left;this.rate=rate;this.running=running;at=SystemClock.elapsedRealtime();}}
    private volatile Meter meter;
    public double remainingSeconds(int cue){Meter m=meter;return m==null||m.cue!=cue?Double.NaN:Math.max(0,m.left-(m.running?(SystemClock.elapsedRealtime()-m.at)*m.rate/1000:0));}
    public void onCompletion(Runnable listener){completion=listener;}
    private static final class Voice {
        final int cue,token,epoch; final MediaPlayer player;
        boolean prepared,wantPlay=true,adaptive,started;
        long natural,deadline;double rate;Runnable expiry;
        Voice(int cue,int token,int epoch,MediaPlayer player){this.cue=cue;this.token=token;this.epoch=epoch;this.player=player;}
    }
    public AudioOutput(Context context){thread.start();handler=new Handler(thread.getLooper());}
    public void setVolume(float value){volume=Math.max(0f,Math.min(1f,value));post(this::mix);}
    private void mix(){
        // Headroom when two voices are present, without reducing original video volume.
        float gain=volume/Math.max(1,voices.size());
        for(Voice v:voices.values())try{v.player.setVolume(gain,gain);}catch(RuntimeException ignored){}
    }
    private void post(Runnable task){if(!closed)handler.post(task);}
    private boolean valid(Voice v){return !closed&&generation.get()==v.epoch&&Objects.equals(live.get(v.cue),v.token)&&voices.get(v.cue)==v;}
    public boolean supportsOverlap(){return false;}
    public boolean hasCue(int cue){return live.containsKey(cue);}
    public void play(byte[] data,double left,double rate)throws Exception{play(data,left,rate,null);}
    public void play(byte[] data,double left,double rate,java.util.function.LongConsumer onStarted)throws Exception{
        stop();enqueue(-1,data,left,left,rate,onStarted,false);
    }
    public void playCue(int cue,byte[] data,double natural,double hard,double rate)throws Exception{enqueue(cue,data,natural,hard,rate,null,false);}
    public void playAdaptive(int cue,byte[] data,double rate){enqueue(cue,data,1,1,rate,null,true);}
    private void enqueue(int cue,byte[] data,double natural,double hard,double rate,java.util.function.LongConsumer started,boolean adaptive){
        if(data.length==0||hard<=0)throw new IllegalArgumentException("Invalid audio / time window");
        final long requested=SystemClock.elapsedRealtime();
        final int epoch=generation.get(),token=serial.incrementAndGet();live.put(cue,token);
        if(adaptive)meter=new Meter(cue,AdaptiveDubScheduler.wavSeconds(data),rate,false);
        post(()->{
            if(closed||generation.get()!=epoch||!Objects.equals(live.get(cue),token))return;
            release(voices.get(cue));
            while(!voices.isEmpty())release(voices.values().iterator().next());
            if(!adaptive&&requested+(long)(hard*1000)<=SystemClock.elapsedRealtime()){live.remove(cue,token);return;}
            Voice v=null;
            try{
                MediaPlayer mp=new MediaPlayer();
                v=new Voice(cue,token,epoch,mp); final Voice voice=v;voices.put(cue,v);
                v.adaptive=adaptive;v.natural=requested+(long)(natural*1000);v.deadline=requested+(long)(hard*1000);v.rate=rate;
                mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                mp.setOnErrorListener((p,what,extra)->{BridgeLog.add("Audio · lỗi "+what+"/"+extra);release(voice);return true;});
                mp.setOnCompletionListener(p->release(voice));
                mp.setOnPreparedListener(p->{if(!valid(voice))return;voice.prepared=true;if(voice.wantPlay){start(voice);if(started!=null&&valid(voice))try{if(p.isPlaying())started.accept(SystemClock.elapsedRealtime()-requested);}catch(RuntimeException ignored){}}});
                mp.setDataSource(new MediaDataSource(){
                    public long getSize(){return data.length;}
                    public int readAt(long pos,byte[] out,int offset,int size){if(pos<0||pos>=data.length)return -1;int count=Math.min(size,data.length-(int)pos);System.arraycopy(data,(int)pos,out,offset,count);return count;}
                    public void close(){}
                });
                mix();mp.prepareAsync();expire(voice);
            }catch(Exception e){BridgeLog.add("Audio · "+e.getClass().getSimpleName());if(v!=null)release(v);else{live.remove(cue,token);if(adaptive&&!closed)completion.run();}}
        });
    }
    private void expire(Voice v){
        if(v.adaptive)return;
        if(v.expiry!=null)handler.removeCallbacks(v.expiry);
        v.expiry=()->{if(valid(v)&&v.wantPlay){if(SystemClock.elapsedRealtime()>=v.deadline)release(v);else expire(v);}};
        handler.postDelayed(v.expiry,Math.max(1,v.deadline-SystemClock.elapsedRealtime()));
    }
    private void start(Voice v){
        if(!valid(v)||!v.prepared||!v.wantPlay)return;
        long now=SystemClock.elapsedRealtime();double left=(v.deadline-now)/1000.0;
        if(!v.adaptive&&left<=0){release(v);return;}
        try{
            double duration=(v.player.getDuration()-v.player.getCurrentPosition())/1000.0;
            // A resume/rate update may race the queued completion callback. Never
            // call start on an already completed narration player (which rewinds it).
            if(v.adaptive&&v.started&&duration<=0){release(v);return;}
            float speed=(float)(v.adaptive?v.rate:Math.min(Math.max(1.5,v.rate),Math.max(v.rate,duration/Math.max(.05,left))));
            try{v.player.setPlaybackParams(new PlaybackParams().allowDefaults().setSpeed(speed).setPitch(1f));}
            catch(IllegalArgumentException|IllegalStateException e){BridgeLog.add("Audio · không đổi được tốc độ");}
            mix();if(!v.player.isPlaying())v.player.start();v.started=true;if(v.adaptive){double actual=speed;try{actual=v.player.getPlaybackParams().getSpeed();}catch(RuntimeException ignored){}meter=new Meter(v.cue,duration,actual,true);}
        }catch(RuntimeException e){BridgeLog.add("Audio · lỗi start");release(v);}
    }
    public void resume(double left,double rate){resumeCue(-1,left,left,rate);}
    public void resumeCue(int cue,double natural,double hard,double rate){
        final long now=SystemClock.elapsedRealtime();
        post(()->{Voice v=voices.get(cue);if(v==null||!valid(v))return;v.natural=now+(long)(natural*1000);v.deadline=now+(long)(hard*1000);v.rate=rate;v.wantPlay=true;start(v);expire(v);});
    }
    public void resumeAdaptive(int cue,double rate){
        post(()->{Voice v=voices.get(cue);if(v==null||!valid(v)||!v.adaptive)return;v.rate=rate;v.wantPlay=true;start(v);});
    }
    public void pause(){
        post(()->{for(Voice v:new ArrayList<>(voices.values())){v.wantPlay=false;if(v.expiry!=null)handler.removeCallbacks(v.expiry);if(v.prepared)try{if(v.player.isPlaying())v.player.pause();if(v.adaptive)meter=new Meter(v.cue,Math.max(0,v.player.getDuration()-v.player.getCurrentPosition())/1000.0,v.rate,false);}catch(RuntimeException e){release(v);}}});
    }
    public void stopCue(int cue){
        Integer token=live.remove(cue);
        post(()->{Voice v=voices.get(cue);if(v!=null&&(token==null||v.token==token))release(v);});
    }
    public void stop(){generation.incrementAndGet();live.clear();meter=null;post(this::releaseAll);}
    private void release(Voice v){
        if(v==null||voices.get(v.cue)!=v)return;
        voices.remove(v.cue);if(v.expiry!=null)handler.removeCallbacks(v.expiry);live.remove(v.cue,v.token);try{v.player.release();}catch(RuntimeException ignored){}mix();if(v.adaptive&&!closed){Meter m=meter;if(m!=null&&m.cue==v.cue&&!live.containsKey(v.cue))meter=null;completion.run();}
    }
    private void releaseAll(){for(Voice v:new ArrayList<>(voices.values()))release(v);}
    public void close(){if(closed)return;closed=true;generation.incrementAndGet();live.clear();handler.post(()->{releaseAll();thread.quitSafely();});}
}
