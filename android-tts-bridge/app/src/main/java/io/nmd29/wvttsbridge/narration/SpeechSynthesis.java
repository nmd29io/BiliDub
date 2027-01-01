package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.runtime.PiperRuntime;
import io.nmd29.wvttsbridge.runtime.VietTinyModels;
import io.nmd29.wvttsbridge.runtime.DongLaoRuntime;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;

import android.content.Context;

import android.os.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Single service-owned synthesizer; Android engine lifecycle, process-owned Piper and existing WAV cache. */
public final class SpeechSynthesis implements NarrationRenderer.Synthesis,AutoCloseable {
    private final Context app;
    private final PreferenceStore preferences;
    private final Handler mainHandler;
    private final BooleanSupplier running;
    private final Consumer<String> status;
    private final PiperRuntime piper;
    private final DiskCache disk;
    private volatile boolean ready;
    private volatile TextToSpeech engine;
    private volatile Pending pending;
    private volatile CountDownLatch engineInit=new CountDownLatch(1);
    private int engineGeneration;
    private String enginePackage="";
    public SpeechSynthesis(Context context,PreferenceStore preferences,Handler mainHandler,BooleanSupplier running,Consumer<String> status,DiskCache disk){
        app=context.getApplicationContext();this.preferences=preferences;this.mainHandler=mainHandler;this.running=running;this.status=status;this.disk=disk;piper=PiperRuntime.get(app);
    }
    private boolean usingPiper(){return PiperModels.ENGINE.equals(preferences.get(PreferenceStore.TTS_ENGINE));}
    public void settingsChanged(){
        String selected=preferences.get(PreferenceStore.TTS_ENGINE);
        if(!selected.equals(enginePackage))initEngine();
        if(usingPiper()||VietTinyModels.ENGINE.equals(selected))piper.warm();
    }
    public void beginClose(){ready=false;engineGeneration++;engineInit.countDown();}
    public void close(){
        Pending p=pending;if(p!=null)p.done.countDown();
        TextToSpeech t=engine;engine=null;if(t!=null){t.stop();t.shutdown();}
        DongLaoRuntime.releaseMemory();
        // Piper remains process-owned.
    }
    public byte[] synthesize(String language,String text,CueContext ctx,Settings config)throws Exception{
        if(text.trim().isEmpty())return Playback.SILENT_AUDIO;
        SessionTrace trace=ctx==null?SessionTrace.OFF:ctx.trace;
        long start;
        String engineId=preferences.get(PreferenceStore.TTS_ENGINE);
        boolean nativePiper=PiperModels.ENGINE.equals(engineId),vietTiny=VietTinyModels.ENGINE.equals(engineId);
        boolean dong=DongLaoRuntime.ENGINE.equals(engineId);
        String provider=dong?"DongLaoTTS":vietTiny?"VietTiny":nativePiper?"Sherpa · Piper":"Android TTS";
        start=SystemClock.elapsedRealtime();
        try{
            byte[] audio;
            if(dong){
                String voice=DongLaoRuntime.voice(app);DongLaoRuntime.checkVoice(app,voice);
                if(!DongLaoRuntime.voiceReady(app,voice))throw new IOException("Cài model, runtime và gói giọng DongLaoTTS");
                String key=DongLaoRuntime.key(app,voice,text);audio=ctx!=null&&ctx.force?null:disk.audio(key);
                if(audio==null){trace.inc(SessionTrace.Count.TTS_SYNTH);audio=DongLaoRuntime.synthesize(app,voice,text);if(!Thread.currentThread().isInterrupted()&&disk.audio(key,audio))trace.inc(SessionTrace.Count.TTS_WRITE);}
                else{trace.inc(SessionTrace.Count.TTS_HIT);BridgeLog.add("Cache TTS · DongLaoTTS");}
                DongLaoRuntime.checkVoice(app,voice);
            }else if(vietTiny){
                String voice=VietTinyModels.voice(preferences.get(PreferenceStore.TTS_VOICE));
                if(!VietTinyModels.ready(app))throw new IOException("Cài model VietTiny, QuickJS và runtime chung");
                String key=VietTinyModels.key(voice,text);
                audio=ctx!=null&&ctx.force?null:disk.audio(key);
                if(audio==null){trace.inc(SessionTrace.Count.TTS_SYNTH);audio=piper.synthesizeVietTiny(voice,text,false);if(!Thread.currentThread().isInterrupted()&&disk.audio(key,audio))trace.inc(SessionTrace.Count.TTS_WRITE);}
                else{trace.inc(SessionTrace.Count.TTS_HIT);BridgeLog.add("Cache TTS · VietTiny");}
            }
            else if(nativePiper){
                PiperModels.Model model=PiperModels.selected(app);int speaker=preferences.get(PreferenceStore.PIPER_SPEAKER);
                text=piper.spoken(model,text);
                String key=CueContext.hash("sherpa-piper-v1",model.id,String.valueOf(speaker),text);
                audio=ctx!=null&&ctx.force?null:disk.audio(key);
                if(audio==null){trace.inc(SessionTrace.Count.TTS_SYNTH);audio=piper.synthesizePrepared(model,text,speaker);if(!Thread.currentThread().isInterrupted()&&disk.audio(key,audio))trace.inc(SessionTrace.Count.TTS_WRITE);}
                else{trace.inc(SessionTrace.Count.TTS_HIT);BridgeLog.add("Cache TTS · Piper");}
            }
            else{if(!ready)engineInit.await(8,TimeUnit.SECONDS);
            if(!ready)throw new IOException("Android TTS not ready");
            audio=synthesize(text,preferences.get(PreferenceStore.TTS_VOICE),config.language(language),true,ctx!=null&&ctx.force,trace);}
            BridgeLog.add(provider+" · "+(SystemClock.elapsedRealtime()-start)+" ms · "+audio.length+" byte");
            return audio;
        }catch(InterruptedException e){
            BridgeLog.add(provider+" · đã hủy tác vụ · "+(SystemClock.elapsedRealtime()-start)+" ms");
            throw e;
        }catch(Exception e){
            BridgeLog.add(provider+" · lỗi · "+(SystemClock.elapsedRealtime()-start)+" ms");
            throw new Playback.RenderFailure("Lỗi TTS · "+provider+" · "+e.getMessage(),e);
        }
    }
    private static final class Pending {
        final String id=UUID.randomUUID().toString();
        final CountDownLatch done=new CountDownLatch(1);
        volatile boolean success;volatile int errorCode;
    }
    public void initEngine(){
        int gen=++engineGeneration;ready=false;engineInit.countDown();engineInit=new CountDownLatch(1);
        TextToSpeech old=engine;engine=null;
        Pending p=pending;if(p!=null)p.done.countDown();
        if(old!=null){old.stop();old.shutdown();}
        enginePackage=preferences.get(PreferenceStore.TTS_ENGINE);
        if(DongLaoRuntime.ENGINE.equals(enginePackage)){
            ready=DongLaoRuntime.ready(app);engineInit.countDown();
            String note=ready?"DongLaoTTS · offline":"Thiếu model/runtime DongLaoTTS";status.accept(note);BridgeLog.add(note);return;
        }
        DongLaoRuntime.releaseMemory();
        if(VietTinyModels.ENGINE.equals(enginePackage)){
            ready=VietTinyModels.ready(app);engineInit.countDown();
            String note=ready?"VietTiny · offline":"Thiếu VietTiny, QuickJS hoặc ONNX Runtime chung · mở Quản lý model";
            status.accept(note);BridgeLog.add(note);if(ready)piper.warm();return;
        }
        if(PiperModels.ENGINE.equals(enginePackage)&&!PiperRuntime.available(app)){status.accept("Thiếu Sherpa hoặc dữ liệu eSpeak · mở Quản lý runtime");BridgeLog.add("Thiếu Sherpa hoặc dữ liệu eSpeak · mở Quản lý runtime");engineInit.countDown();return;}
        if(PiperModels.ENGINE.equals(enginePackage)){ready=true;engineInit.countDown();status.accept("Sherpa · Piper · offline");BridgeLog.add("Sherpa · Piper · offline");piper.warm();return;}
        // Piper is process-owned; an explicit engine switch releases it in TtsChoices.
        TextToSpeech.OnInitListener listener=result->mainHandler.post(()->{
            if(!running.getAsBoolean()||gen!=engineGeneration||engine==null)return;
            if(result!=TextToSpeech.SUCCESS){status.accept("Android TTS lỗi");BridgeLog.add("Android TTS lỗi");engineInit.countDown();return;}
            engine.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                @Override public void onStart(String id){}
                @Override public void onDone(String id){complete(id,true);}
                @Override public void onError(String id){complete(id,false);}
                @Override public void onError(String id,int code){Pending p=pending;if(p!=null&&p.id.equals(id))p.errorCode=code;complete(id,false);}
                @Override public void onStop(String id,boolean interrupted){complete(id,false);}
            });
            ready=true;engineInit.countDown();status.accept("Android TTS sẵn sàng");BridgeLog.add("Android TTS sẵn sàng"+" · "+(enginePackage.isEmpty()?"Hệ thống":enginePackage));
        });
        engine=enginePackage.isEmpty()?new TextToSpeech(app,listener):new TextToSpeech(app,listener,enginePackage);
    }
    private void complete(String id,boolean success){Pending p=pending;if(p!=null&&p.id.equals(id)){p.success=success;p.done.countDown();}}
    private synchronized byte[] synthesize(String text,String id,String language,boolean cache,boolean force,SessionTrace trace)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        TextToSpeech t=engine;if(t==null||!running.getAsBoolean())throw new IOException("TTS not ready");
        AndroidTtsFiles.configure(t,id,language);
        String audioKey=cache?AndroidTtsFiles.cacheKey(t,enginePackage,id,language,text):null;
        if(audioKey!=null&&!force&&t==engine){byte[] hit=disk.audio(audioKey);if(hit!=null){trace.inc(SessionTrace.Count.TTS_HIT);BridgeLog.add("Cache TTS · Android");return hit;}}
        File file=File.createTempFile("tts-",".wav",app.getCacheDir());Pending p=new Pending();pending=p;
        try{
            trace.inc(SessionTrace.Count.TTS_SYNTH);if(t.synthesizeToFile(text,new Bundle(),file,p.id)!=TextToSpeech.SUCCESS)throw new IOException("Engine refused synthesis");
            if(!p.done.await(20,TimeUnit.SECONDS)){t.stop();throw new IOException("Synthesis timeout");}
            if(!p.success||!running.getAsBoolean()||t!=engine)throw new IOException("Engine synthesis failed · "+p.errorCode);
            byte[] bytes=AndroidTtsFiles.readWav(file);
            if(audioKey!=null&&!Thread.currentThread().isInterrupted()&&disk.audio(audioKey,bytes))trace.inc(SessionTrace.Count.TTS_WRITE);
            return bytes;
        }catch(InterruptedException e){t.stop();throw e;}finally{pending=null;file.delete();}
    }
}
