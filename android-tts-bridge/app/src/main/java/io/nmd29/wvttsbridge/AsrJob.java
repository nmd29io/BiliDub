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
        String stage="nạp runtime/model";
        BridgeLog.add("ASR · "+config.mode+" · "+("offline".equals(config.mode)?config.model:"API")+" · "+config.language+" · "+stage);
        BridgeLog.flushNow(); // preserve the stage before entering native model loading
        AsrRecognizer engine=null;AsrAudio audio=null;
        try{
            String cacheScope=AsrSegmentCache.scope(app,media,config);long cacheEpoch=AsrSegmentCache.epoch();
            if(!valid())return;
                long generation=-1;double cursor=0,cost=0;boolean first=true;
                media.subtitleError="";
                BridgeLog.add("ASR · "+config.mode+" · "+config.language+" · sẵn sàng");
                while(valid()){
                    long g=playback.asrGeneration(media.id);
                    double position=playback.asrPosition(media.id);
                    if(position<0){Thread.sleep(120);continue;}
                    if(g!=generation){generation=g;double grid=Math.floor(position/AsrWindow.CHUNK)*AsrWindow.CHUNK;cursor=position-grid<=AsrWindow.LATE?grid:position;if(audio!=null)audio.invalidate();}
                    double start=AsrWindow.next(cursor,position,media.duration,cost);
                    if(!AsrWindow.ready(start,position,media.duration)){Thread.sleep(200);continue;}
                    double end=AsrWindow.end(start,media.duration);
                    long started=SystemClock.elapsedRealtime();
                    AsrSegmentCache.Segment cached=AsrSegmentCache.read(app,cacheScope,start,end,cacheEpoch);
                    String text;double[] bounds;
                    if(cached!=null){
                        text=cached.text;bounds=new double[]{cached.a,cached.b};
                        if(first){BridgeLog.add("ASR · khôi phục đoạn đã lưu");first=false;}
                    }else{
                        if(engine==null){stage="nạp runtime/model";engine=AsrRecognizer.open(app,config);recognizer=engine;if(!valid())return;BridgeLog.add("ASR · model/engine sẵn sàng");}
                        if(audio==null){stage="mở audio nguồn";audio=new AsrAudio(media);}
                        stage="giải mã PCM";float[] samples=audio.read(start,end);
                        if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                        boolean quiet=AsrWindow.quiet(samples);
                        stage="nhận dạng";try{text=quiet?"":Playback.cleanAsrText(engine.recognize(samples));}
                        catch(Exception e){if(valid()&&generation!=playback.asrGeneration(media.id))continue;throw e;}
                        if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                        if(first){BridgeLog.add("ASR · PCM "+samples.length+" mẫu · "+(text.isEmpty()?"chưa có lời nhận dạng":"đã nhận dạng"));first=false;}
                        bounds=AsrWindow.bounds(samples,start,end);
                        if(quiet||!text.isEmpty())AsrSegmentCache.save(app,cacheScope,start,end,new AsrSegmentCache.Segment(bounds[0],bounds[1],text),cacheEpoch);
                    }
                    if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                    if(!text.isEmpty()&&AsrWindow.publish(bounds[1],playback.asrPosition(media.id))&&playback.appendAsr(media.id,generation,bounds[0],bounds[1],text)){
                        media.hasSubtitles=true;BridgeLog.add(String.format(java.util.Locale.ROOT,"ASR · %d ms · ahead %.2fs",SystemClock.elapsedRealtime()-started,bounds[0]-playback.asrPosition(media.id)));
                    }
                    double elapsed=(SystemClock.elapsedRealtime()-started)/1000.0;cost=cost==0?elapsed:.75*cost+.25*elapsed;
                    media.subtitlePending=false;cursor=end;
                }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(Exception|LinkageError e){if(valid()){
            media.subtitlePending=false;media.subtitleError="ASR · lỗi "+stage+" · video vẫn phát";
            BridgeLog.add("ASR · lỗi "+stage+" · "+e.getClass().getSimpleName());
        }}finally{recognizer=null;try{if(audio!=null)audio.close();}finally{if(engine!=null)engine.close();}}
    }
}

