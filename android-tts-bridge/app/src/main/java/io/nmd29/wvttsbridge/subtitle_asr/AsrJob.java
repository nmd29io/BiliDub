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
    public void start(){playback.onAsrSeek(media.id,()->{media.asrWindow(epoch,0,0);AsrRecognizer r=recognizer;if(r!=null)r.cancelRequest();});future=WORK.submit(this);}
    public void close(){stopped=true;synchronized(media){if(epoch==media.asrEpoch){media.nextAsrEpoch();media.asrStage="";}}AsrHttpDataSource source=audioRange;if(source!=null)source.close();AsrRecognizer r=recognizer;if(r!=null)r.cancel();java.util.concurrent.Future<?> f=future;if(f!=null)f.cancel(true);}
    private boolean valid(){return !stopped&&epoch==media.asrEpoch&&!Thread.currentThread().isInterrupted()&&playback.asrGeneration(media.id)>=0;}
    private void publish(AsrSegmentCache.Segment segment,long generation,long started)throws Exception{
        if(valid()&&generation==playback.asrGeneration(media.id)&&AsrWindow.publish(segment.b,playback.asrPosition(media.id))&&playback.appendAsr(media.id,generation,segment.a,segment.b,segment.text,segment.language)){
            synchronized(media){if(epoch!=media.asrEpoch||stopped)return;media.hasSubtitles=true;}
            BridgeLog.add(String.format(java.util.Locale.ROOT,"ASR · %d ms · ahead %.2fs",SystemClock.elapsedRealtime()-started,segment.a-playback.asrPosition(media.id)));
        }
    }
    private void restoreTranscript(String scope,String account,double chunk,long cacheEpoch){
        java.util.Set<String> names=AsrSegmentCache.filenames(app);
        if(names.isEmpty())return;
        java.util.List<Playback.CachedCue> rows=new java.util.ArrayList<>();
        for(double start=0;start<media.duration-.02&&rows.size()<50000;start+=chunk){
            if(Thread.currentThread().isInterrupted()||stopped||epoch!=media.asrEpoch)return;
            double end=AsrWindow.end(start,media.duration,chunk);
            if(!AsrSegmentCache.contains(names,scope,start,end))continue;
            java.util.List<AsrSegmentCache.Segment> saved=AsrSegmentCache.read(app,scope,start,end,cacheEpoch);
            if(saved==null)continue;
            for(AsrSegmentCache.Segment s:saved){
                if(rows.size()==50000)break;
                rows.add(new Playback.CachedCue(s.a,s.b,s.text,s.language,"auto".equals(config.language)));
            }
        }
        if(rows.isEmpty()||!valid()||cacheEpoch!=AsrSegmentCache.epoch()||!account.equals(AsrSegmentCache.account(app,media)))return;
        int count;
        synchronized(playback){
            if(!valid())return;
            count=playback.restoreAsr(media.id,playback.asrGeneration(media.id),rows);
        }
        if(count>0){
            synchronized(media){if(epoch!=media.asrEpoch||stopped)return;media.hasSubtitles=true;media.subtitlePending=false;}
            BridgeLog.add("ASR · khôi phục bản chép lời · "+count+" câu");
        }
    }
    public void run(){
        if(!valid())return;
        String stage="chuẩn bị nhận dạng";
        media.asrStage(epoch,"Đang chuẩn bị ASR…");
        BridgeLog.add("ASR · "+config.mode+" · "+("offline".equals(config.mode)?config.model:"API")+" · "+config.language+" · "+stage);
        BridgeLog.flushNow(); // preserve the stage before entering native model loading
        AsrRecognizer engine=null;AsrAudio audio=null;AsrVad vad=null;AsrClassifier filter=null;
        try{
            if(!"offline".equals(config.mode))LOCAL.clear();
            else if(!LOCAL.matches(key(config)))LOCAL.clear();
            if(!config.vad)VAD.clear();
            if(config.vad&&AsrRuntime.installed(app)&&AsrVad.installed(app))try{
                vad=vad(app);BridgeLog.add("VAD · Silero offline · sẵn sàng");
            }catch(Exception|LinkageError e){BridgeLog.add("VAD · không nạp được model · dùng ASR thường");}
            else if(config.vad)BridgeLog.add("VAD · chưa cài model/runtime · dùng ASR thường");
            if(config.classifier&&AsrRuntime.installed(app)&&AsrClassifier.installed(app))try{
                long t=SystemClock.elapsedRealtime();filter=AsrClassifier.open(app);BridgeLog.add("CED · nạp model "+(SystemClock.elapsedRealtime()-t)+" ms");
            }catch(Exception|LinkageError e){BridgeLog.add("CED · không nạp được · giữ ASR");}
            double chunk=vad!=null?AsrWindow.ADAPTIVE:AsrWindow.CHUNK;
            String badgeAccount=AsrSegmentCache.account(app,media);String cacheScope=AsrSegmentCache.scope(app,media,config,vad!=null,filter!=null);long cacheEpoch=AsrSegmentCache.epoch();
            if(!valid())return;
            long generation=-1;double cursor=0,cost=0;boolean first=true,loggedCache=false;
            synchronized(media){if(epoch!=media.asrEpoch||stopped)return;media.subtitleError="";}
            if(playback.rowCount(media.id)==0)restoreTranscript(cacheScope,badgeAccount,chunk,cacheEpoch);
            timeline: while(valid()&&badgeAccount.equals(AsrSegmentCache.account(app,media))){
                media.asrWindow(epoch,0,0);
                long g=playback.asrGeneration(media.id);double position=playback.asrPosition(media.id);
                if(position<0){Thread.sleep(120);continue;}
                if(g!=generation){generation=g;cursor=AsrWindow.grid(position,chunk);if(audio!=null)audio.invalidate();}
                double start=AsrWindow.next(cursor,position,media.duration,cost,chunk);
                if(!AsrWindow.ready(start,position,media.duration,chunk)){media.asrStage(epoch,"");Thread.sleep(200);continue;}
                double end=AsrWindow.end(start,media.duration,chunk);
                long started=SystemClock.elapsedRealtime();
                java.util.List<AsrSegmentCache.Segment> cached=AsrSegmentCache.read(app,cacheScope,start,end,cacheEpoch);
                if(cached!=null){
                    AsrSegmentCache.noteMedia(app,media,badgeAccount,cacheScope,start,end,cacheEpoch,cached);
                    for(AsrSegmentCache.Segment segment:cached)publish(segment,generation,started);
                    if(!loggedCache){BridgeLog.add("ASR · khôi phục đoạn đã lưu");loggedCache=true;}first=false;
                }else{
                    if(audio==null){stage="mở audio nguồn";audio=new AsrAudio(media,source->{audioRange=source;if(stopped)source.close();});}
                    media.asrWindow(epoch,start,end);stage="giải mã PCM";media.asrStage(epoch,"ASR · Đang giải mã audio…");float[] samples=audio.read(start,end);
                    if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                    boolean quiet=AsrWindow.quiet(samples);
                    java.util.List<VadWindow> windows=quiet?java.util.Collections.emptyList():java.util.Collections.singletonList(VadWindow.whole(samples.length));
                    if(!quiet&&vad!=null)try{windows=vad.select(samples);}catch(InterruptedException e){throw e;}catch(Exception|LinkageError e){
                        VAD.clear();vad=null;chunk=AsrWindow.CHUNK;
                        cacheScope=AsrSegmentCache.scope(app,media,config,false,filter!=null);
                        cursor=AsrWindow.grid(position,chunk);BridgeLog.add("VAD · lỗi nhận diện · trở về ASR thường");continue;
                    }
                    java.util.List<AsrSegmentCache.Segment> results=new java.util.ArrayList<>();
                    long filterMs=0;int rejected=0;boolean classifierFailed=false;
                    for(VadWindow window:windows){
                        if(!valid()||generation!=playback.asrGeneration(media.id))continue timeline;
                        float[] pcm=window.audio(samples);
                        if(filter!=null&&!VadWindow.probe(start)){
                            media.asrStage(epoch,"ASR · Lọc âm thanh…");long t=SystemClock.elapsedRealtime();
                            try{if(filter.reject(pcm)){rejected++;filterMs+=SystemClock.elapsedRealtime()-t;continue;}}
                            catch(InterruptedException e){throw e;}catch(Exception|LinkageError e){filter.close();filter=null;classifierFailed=true;BridgeLog.add("CED · lỗi lọc · giữ ASR");}
                            filterMs+=SystemClock.elapsedRealtime()-t;
                        }
                        if(engine==null){stage="nạp runtime/model";media.asrStage(epoch,"ASR · Đang chuẩn bị model/engine…");engine="offline".equals(config.mode)?local(app,config):AsrRecognizer.open(app,config);recognizer=engine;if(!valid())return;BridgeLog.add("ASR · model/engine sẵn sàng");}
                        double[] working=window.bounds(start,end);media.asrWindow(epoch,working[0],working[1]);stage="nhận dạng";media.asrStage(epoch,"Đang nhận dạng giọng nói (ASR)…");
                        String value,detected=config.language;
                        try{value=Playback.cleanAsrText(engine.recognize(pcm));if("auto".equals(detected))detected=engine.detectedLanguage();}
                        catch(InterruptedException e){throw e;}
                        catch(Exception e){if(valid()&&generation!=playback.asrGeneration(media.id))continue timeline;if("offline".equals(config.mode)){LOCAL.clear();engine=null;recognizer=null;}throw e;}
                        if(!valid()||generation!=playback.asrGeneration(media.id))continue timeline;
                        double[] bounds=vad==null?AsrWindow.bounds(pcm,start,end):window.bounds(start,end);
                        if(!value.isEmpty()){
                            AsrSegmentCache.Segment segment=new AsrSegmentCache.Segment(bounds[0],bounds[1],value,detected);results.add(segment);publish(segment,generation,started);
                        }
                    }
                    if(!valid()||generation!=playback.asrGeneration(media.id))continue;
                    if(filterMs>0||rejected>0)BridgeLog.add("CED · "+filterMs+" ms · bỏ "+rejected+"/"+windows.size()+" đoạn");
                    if(first){BridgeLog.add("ASR · PCM "+samples.length+" mẫu · "+results.size()+" câu");first=false;}
                    if(!badgeAccount.equals(AsrSegmentCache.account(app,media)))return;
                    if(!classifierFailed){AsrSegmentCache.save(app,cacheScope,start,end,results,cacheEpoch);AsrSegmentCache.noteMedia(app,media,badgeAccount,cacheScope,start,end,cacheEpoch,results);}
                    else cacheScope=AsrSegmentCache.scope(app,media,config,vad!=null,false);
                }
                double elapsed=(SystemClock.elapsedRealtime()-started)/1000.0;cost=cost==0?elapsed:.75*cost+.25*elapsed;
                media.asrWindow(epoch,0,0);synchronized(media){if(epoch==media.asrEpoch&&!stopped){media.asrStage="";media.subtitlePending=false;}}cursor=end;
            }
        }catch(InterruptedException e){if(valid())fail(stage,e);Thread.currentThread().interrupt();}
        catch(Exception|LinkageError e){if(e instanceof LinkageError&&"offline".equals(config.mode))LOCAL.clear();if(valid()){
            fail(stage,e);
        }}finally{media.asrWindow(epoch,0,0);recognizer=null;audioRange=null;try{if(audio!=null)audio.close();}finally{try{if(engine!=null&&!"offline".equals(config.mode))engine.close();}finally{if(filter!=null)filter.close();}}}
    }
}

