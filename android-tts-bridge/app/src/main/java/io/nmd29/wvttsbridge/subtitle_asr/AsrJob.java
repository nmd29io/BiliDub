package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.narration.Playback;
import io.nmd29.wvttsbridge.playback.PlaybackService;
import io.nmd29.wvttsbridge.runtime.ResidentModel;

import android.content.Context;
import android.os.SystemClock;

/** One worker, one decode stream, no accumulating request queue. */
public final class AsrJob implements Runnable,AutoCloseable {
    private static final java.util.concurrent.ExecutorService WORK=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"asr-ahead");t.setDaemon(true);return t;});
    private static final ResidentModel<AsrRecognizer> LOCAL=new ResidentModel<>();
    private static final ResidentModel<AsrVad> VAD=new ResidentModel<>();
    public static String status(){return LOCAL.status();}
    public static String vadStatus(){return VAD.status();}
    private static String key(AsrConfig config){return config.model+":"+config.language;}
    private static AsrRecognizer local(Context c,AsrConfig config)throws Exception{
        return LOCAL.get(key(config),()->{long start=SystemClock.elapsedRealtime();AsrRecognizer r=AsrRecognizer.open(c,config);BridgeLog.add("ASR · nạp model "+(SystemClock.elapsedRealtime()-start)+" ms");return r;});
    }
    private static AsrVad vad(Context c)throws Exception{return VAD.get(AsrVad.PROFILE,()->AsrVad.open(c));}
    /** Preload and native recognition share a worker; never mutate a handle in use. */
    public static void preload(Context c,java.util.function.BooleanSupplier asrCurrent,java.util.function.BooleanSupplier vadCurrent){
        Context app=c.getApplicationContext();
        WORK.execute(()->{
            if(!asrCurrent.getAsBoolean()&&!vadCurrent.getAsBoolean())return;
            AsrConfig cfg=AsrConfig.read(app);
            if(asrCurrent.getAsBoolean()){
                if("offline".equals(cfg.mode)&&AsrRuntime.installed(app)){
                    try{local(app,cfg);}catch(Exception|LinkageError e){BridgeLog.add("ASR · chưa nạp trước được · "+AsrAudio.error(e));}
                }else LOCAL.clear();
            }
            if(!vadCurrent.getAsBoolean())return;
            if(!"off".equals(cfg.mode)&&cfg.vad&&AsrRuntime.installed(app)&&AsrVad.installed(app)){
                try{vad(app);}catch(Exception|LinkageError e){BridgeLog.add("VAD · chưa nạp trước được · "+AsrAudio.error(e));}
            }else VAD.clear();
        });
    }
    public static void unload(boolean asr,boolean vad,Runnable done){
        WORK.execute(()->{try{if(asr)LOCAL.clear();if(vad)VAD.clear();}finally{done.run();}});
    }
    public static void trimIdle(){if(!PlaybackService.playbackInUse())WORK.execute(()->{if(!PlaybackService.playbackInUse()){LOCAL.clear();VAD.clear();}});}
    private final Context app;
    private final NativeMedia media;
    private final Playback playback;
    private final AsrConfig config;private final long epoch;
    private volatile boolean stopped,failed;
    public boolean failed(){return failed&&!stopped;}
    public AsrJob restart(){return new AsrJob(app,media,playback,config);}
    private void fail(String stage,Throwable e){
        String label="ASR · "+stage+" · "+AsrAudio.error(e);
        synchronized(media){if(stopped||epoch!=media.asrEpoch)return;media.subtitleError=label;failed=true;media.asrRetryable=true;media.asrStage="";media.subtitlePending=false;}
        BridgeLog.add(label);
    }
    private volatile AsrRecognizer recognizer;
    private volatile AsrHttpDataSource audioRange;
    private volatile java.util.concurrent.Future<?> future;
    public AsrJob(Context c,NativeMedia m,Playback p,AsrConfig cfg){app=c.getApplicationContext();media=m;playback=p;config=cfg;epoch=m.nextAsrEpoch();}
    public void start(){playback.onAsrSeek(media.id,()->{AsrRecognizer r=recognizer;if(r!=null)r.cancelRequest();});future=WORK.submit(this);}
    public void close(){stopped=true;synchronized(media){if(epoch==media.asrEpoch){media.nextAsrEpoch();media.asrStage="";}}AsrHttpDataSource source=audioRange;if(source!=null)source.close();AsrRecognizer r=recognizer;if(r!=null)r.cancel();java.util.concurrent.Future<?> f=future;if(f!=null)f.cancel(true);}
    private boolean valid(){return !stopped&&epoch==media.asrEpoch&&!Thread.currentThread().isInterrupted()&&playback.asrGeneration(media.id)>=0;}
    public void run(){
        if(!valid())return;
        String stage="chuẩn bị nhận dạng";
        media.asrStage(epoch,"Đang chuẩn bị ASR…");
        BridgeLog.add("ASR · "+config.mode+" · "+("offline".equals(config.mode)?config.model:"API")+" · "+config.language+" · "+stage);
        BridgeLog.flushNow(); // preserve the stage before entering native model loading
        AsrRecognizer engine=null;AsrAudio audio=null;AsrVad vad=null;
        try{
            if(!"offline".equals(config.mode))LOCAL.clear();
            else if(!LOCAL.matches(key(config)))LOCAL.clear();
            if(!config.vad)VAD.clear();
            if(config.vad&&AsrRuntime.installed(app)&&AsrVad.installed(app))try{
                vad=vad(app);BridgeLog.add("VAD · Silero offline · sẵn sàng");
            }catch(Exception|LinkageError e){BridgeLog.add("VAD · không nạp được model · dùng ASR thường");}
            else if(config.vad)BridgeLog.add("VAD · chưa cài model/runtime · dùng ASR thường");
            String cacheScope=AsrSegmentCache.scope(app,media,config,vad!=null);long cacheEpoch=AsrSegmentCache.epoch();
            if(!valid())return;
                long generation=-1;double cursor=0,cost=0;boolean first=true;
                synchronized(media){if(epoch!=media.asrEpoch||stopped)return;media.subtitleError="";}
                BridgeLog.add("ASR · "+config.mode+" · "+config.language+" · sẵn sàng");
                while(valid()){
                    long g=playback.asrGeneration(media.id);
                    double position=playback.asrPosition(media.id);
                    if(position<0){Thread.sleep(120);continue;}
                    if(g!=generation){generation=g;cursor=AsrWindow.grid(position);if(audio!=null)audio.invalidate();}
                    double start=AsrWindow.next(cursor,position,media.duration,cost);
                    if(!AsrWindow.ready(start,position,media.duration)){Thread.sleep(200);continue;}
                    double end=AsrWindow.end(start,media.duration);
                    long started=SystemClock.elapsedRealtime();
                    AsrSegmentCache.Segment cached=AsrSegmentCache.read(app,cacheScope,start,end,cacheEpoch);
                    String text;String detected=config.language;double[] bounds;
                    if(cached!=null){
                        text=cached.text;if("auto".equals(detected))detected=cached.language;bounds=new double[]{cached.a,cached.b};
                        if(first){BridgeLog.add("ASR · khôi phục đoạn đã lưu");first=false;}
                    }else{
                        if(audio==null){stage="mở audio nguồn";audio=new AsrAudio(media,source->{audioRange=source;if(stopped)source.close();});}
                        stage="giải mã PCM";media.asrStage(epoch,"ASR · Đang giải mã audio…");float[] samples=audio.read(start,end);
                        if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                        boolean quiet=AsrWindow.quiet(samples);
                        VadWindow window=VadWindow.whole(samples.length);
                        if(!quiet&&vad!=null)try{window=vad.select(samples);}catch(InterruptedException e){throw e;}catch(Exception|LinkageError e){
                            VAD.clear();vad=null;
                            cacheScope=AsrSegmentCache.scope(app,media,config,false);
                            BridgeLog.add("VAD · lỗi nhận diện · trở về ASR thường");
                        }
                        if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                        boolean skip=quiet||window.silent();
                        bounds=vad==null||quiet?AsrWindow.bounds(samples,start,end):window.bounds(start,end);
                        if(skip){text="";if(!quiet)BridgeLog.add("VAD · bỏ đoạn không phát hiện lời nói");}
                        else{
                            if(engine==null){stage="nạp runtime/model";media.asrStage(epoch,"ASR · Đang chuẩn bị model/engine…");engine="offline".equals(config.mode)?local(app,config):AsrRecognizer.open(app,config);recognizer=engine;if(!valid())return;BridgeLog.add("ASR · model/engine sẵn sàng");}
                            stage="nhận dạng";media.asrStage(epoch,"Đang nhận dạng giọng nói (ASR)…");try{text=Playback.cleanAsrText(engine.recognize(window.audio(samples)));if("auto".equals(detected))detected=engine.detectedLanguage();}
                            catch(InterruptedException e){throw e;} // A canceled stream is released by Local; keep the recognizer for the next video.
                            catch(Exception e){if(valid()&&generation!=playback.asrGeneration(media.id))continue;if("offline".equals(config.mode)){LOCAL.clear();engine=null;recognizer=null;}throw e;}
                        }
                        if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                        if(first){BridgeLog.add("ASR · PCM "+samples.length+" mẫu · "+(text.isEmpty()?"chưa có lời nhận dạng":"đã nhận dạng"));first=false;}
                        if(skip||!text.isEmpty())AsrSegmentCache.save(app,cacheScope,start,end,new AsrSegmentCache.Segment(bounds[0],bounds[1],text,detected),cacheEpoch);
                    }
                    if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                    if(!text.isEmpty()&&AsrWindow.publish(bounds[1],playback.asrPosition(media.id))&&playback.appendAsr(media.id,generation,bounds[0],bounds[1],text,detected)){
                        synchronized(media){if(epoch!=media.asrEpoch||stopped)return;media.hasSubtitles=true;}BridgeLog.add(String.format(java.util.Locale.ROOT,"ASR · %d ms · ahead %.2fs",SystemClock.elapsedRealtime()-started,bounds[0]-playback.asrPosition(media.id)));
                    }
                    double elapsed=(SystemClock.elapsedRealtime()-started)/1000.0;cost=cost==0?elapsed:.75*cost+.25*elapsed;
                    synchronized(media){if(epoch==media.asrEpoch&&!stopped){media.asrStage="";media.subtitlePending=false;}}cursor=end;
                }
        }catch(InterruptedException e){if(valid())fail(stage,e);Thread.currentThread().interrupt();}
        catch(Exception|LinkageError e){if(e instanceof LinkageError&&"offline".equals(config.mode))LOCAL.clear();if(valid()){
            fail(stage,e);
        }}finally{recognizer=null;audioRange=null;try{if(audio!=null)audio.close();}finally{if(engine!=null&&!"offline".equals(config.mode))engine.close();}}
    }
}

