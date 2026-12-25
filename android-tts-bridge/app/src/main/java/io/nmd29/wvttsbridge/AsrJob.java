package io.nmd29.wvttsbridge;

import android.content.Context;
import android.os.SystemClock;

/** One worker, one decode stream, no accumulating request queue. */
final class AsrJob implements Runnable,AutoCloseable {
    private static final java.util.concurrent.ExecutorService WORK=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"asr-ahead");t.setDaemon(true);return t;});
    private final Context app;
    private final NativeMedia media;
    private final Playback playback;
    private final AsrConfig config;
    private volatile boolean stopped;
    private volatile AsrRecognizer recognizer;
    private volatile java.util.concurrent.Future<?> future;
    AsrJob(Context c,NativeMedia m,Playback p,AsrConfig cfg){app=c.getApplicationContext();media=m;playback=p;config=cfg;}
    void start(){playback.onAsrSeek(media.id,()->{AsrRecognizer r=recognizer;if(r!=null)r.cancelRequest();});future=WORK.submit(this);}
    public void close(){stopped=true;AsrRecognizer r=recognizer;if(r!=null)r.cancel();java.util.concurrent.Future<?> f=future;if(f!=null)f.cancel(true);}
    private boolean valid(){return !stopped&&!Thread.currentThread().isInterrupted()&&playback.asrGeneration(media.id)>=0;}
    public void run(){
        if(!valid())return;
        try(AsrRecognizer engine=AsrRecognizer.open(app,config)){
            recognizer=engine;if(!valid())return;
            try(AsrAudio audio=new AsrAudio(media)){
                long generation=-1;double cursor=0,cost=0;
                media.subtitleError="";
                BridgeLog.add("ASR · "+config.mode+" · "+config.language+" · sẵn sàng");
                while(valid()){
                    long g=playback.asrGeneration(media.id);
                    double position=playback.asrPosition(media.id);
                    if(position<0){Thread.sleep(120);continue;}
                    if(g!=generation){generation=g;cursor=position;audio.invalidate();}
                    double start=AsrWindow.next(cursor,position,media.duration,cost);
                    if(!AsrWindow.ready(start,position,media.duration)){Thread.sleep(200);continue;}
                    double end=AsrWindow.end(start,media.duration);
                    long started=SystemClock.elapsedRealtime();
                    float[] samples=audio.read(start,end);
                    if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                    String text;
                    try{text=AsrWindow.quiet(samples)?"":engine.recognize(samples).replaceAll("\\s+"," ").trim();}
                    catch(Exception e){if(valid()&&generation!=playback.asrGeneration(media.id))continue;throw e;}
                    if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                    double[] bounds=AsrWindow.bounds(samples,start,end);
                    if(!text.isEmpty()&&AsrWindow.publish(bounds[1],playback.asrPosition(media.id))&&playback.appendAsr(media.id,generation,bounds[0],bounds[1],text)){
                        media.hasSubtitles=true;BridgeLog.add(String.format(java.util.Locale.ROOT,"ASR · %d ms · ahead %.2fs",SystemClock.elapsedRealtime()-started,bounds[0]-playback.asrPosition(media.id)));
                    }
                    double elapsed=(SystemClock.elapsedRealtime()-started)/1000.0;cost=cost==0?elapsed:.75*cost+.25*elapsed;
                    media.subtitlePending=false;cursor=end;
                }
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(Exception|LinkageError e){if(valid()){
            media.subtitlePending=false;media.subtitleError="ASR không khả dụng · video vẫn phát";
            BridgeLog.add("ASR · lỗi "+e.getClass().getSimpleName());
        }}finally{recognizer=null;}
    }
}
