package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.runtime.PiperRuntime;
import io.nmd29.wvttsbridge.runtime.VietTinyModels;
import io.nmd29.wvttsbridge.runtime.DongLaoRuntime;
import android.content.Context;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
/** Activity-owned preview, independent of video service. All callbacks are generation-scoped. */
public final class TtsPreview implements AutoCloseable {
    public enum State { IDLE, SYNTHESIZING, PLAYING }
    private State state=State.IDLE;
    private java.util.function.Consumer<State> stateListener=value->{};
    private final Context app;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-voice-preview"));
    private Future<?> job;
    private AudioOutput output;
    private int generation;private boolean closed;
    public TtsPreview(Context c){app=c.getApplicationContext();}
    // All lifecycle methods run on the UI thread. Old jobs cannot play after cancellation.
    public void onState(java.util.function.Consumer<State> listener){stateListener=listener;stateListener.accept(state);}
    public boolean active(){return state!=State.IDLE;}
    private void state(State next){if(state!=next){state=next;stateListener.accept(next);}}
    public void start(String text,BiConsumer<String,Boolean> message){
        if(closed)return;
        if(text==null||text.trim().isEmpty()||text.length()>500){message.accept("Nhập văn bản thử TTS (tối đa 500 ký tự)",true);return;}
        cancel();int ticket=generation;String pkg=TtsChoices.prefs(app).getString("ttsEngine",""),voice=TtsChoices.prefs(app).getString("ttsVoice","");
        String dongVoice=DongLaoRuntime.ENGINE.equals(pkg)?DongLaoRuntime.voice(app):voice;
        int speaker=TtsChoices.prefs(app).getInt("piperSpeaker",0);
        boolean piper=PiperModels.ENGINE.equals(pkg),vietTiny=VietTinyModels.ENGINE.equals(pkg),dong=DongLaoRuntime.ENGINE.equals(pkg);String label=dong?"DongLaoTTS":vietTiny?"VietTiny":piper?"Piper":"Android TTS";
        state(State.SYNTHESIZING);message.accept("Đang thử "+label+"…",false);
        job=worker.submit(()->{
            long began=SystemClock.elapsedRealtime();
            try{
                byte[] wav=dong?previewDongLao(dongVoice,text):vietTiny?previewVietTiny(voice,text):piper?previewPiper(voice,speaker,text):previewAndroid(pkg,voice,text);
                long elapsed=SystemClock.elapsedRealtime()-began;
                ui.post(()->{if(closed||ticket!=generation)return;try{
                    if(dong)DongLaoRuntime.checkVoice(app,dongVoice);
                    output=new AudioOutput(app);output.setVolume(TtsChoices.prefs(app).getInt("voiceVolume",100)/100f);
                    double duration=AdaptiveDubScheduler.wavSeconds(wav);
                    double window=Double.isFinite(duration)?Math.max(30,duration+10):60;
                    output.play(wav,window,1,ms->ui.post(()->{if(!closed&&ticket==generation){state(State.PLAYING);message.accept(label+" · bắt đầu phát "+(elapsed+ms)+" ms",true);}}));
                    message.accept(label+" · sẵn sàng "+elapsed+" ms",false);
                    watch(ticket,label,message,dong?dongVoice:null);
                }catch(Exception ex){cancel();message.accept("Lỗi phát thử "+label,true);}});
            }catch(Exception ex){if(!Thread.currentThread().isInterrupted())ui.post(()->{if(!closed&&ticket==generation){cancel();message.accept("Lỗi "+label+" · "+(ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage()),true);}});}
        });
    }
    private void watch(int ticket,String label,BiConsumer<String,Boolean> message,String dongVoice){
        ui.postDelayed(()->{
            if(closed||ticket!=generation||output==null)return;
            if(dongVoice!=null&&(!DongLaoRuntime.selected(app)||!dongVoice.equals(DongLaoRuntime.voice(app)))){cancel();message.accept("Đã đổi giọng DongLaoTTS",true);return;}
            if(output.hasCue(-1)){watch(ticket,label,message,dongVoice);return;}
            boolean failed=state==State.SYNTHESIZING;cancel();if(failed)message.accept("Lỗi phát thử "+label,true);
        },180);
    }
    private byte[] previewDongLao(String voice,String text)throws Exception{
        DongLaoRuntime.checkVoice(app,voice);
        if(!DongLaoRuntime.voiceReady(app,voice))throw new IOException("Cài model, runtime và gói giọng DongLaoTTS");
        String key=DongLaoRuntime.key(app,voice,text);DiskCache disk=DiskCache.get(app);byte[] hit=disk.audio(key);
        if(hit!=null){DongLaoRuntime.checkVoice(app,voice);return hit;}
        byte[] wav=DongLaoRuntime.synthesize(app,voice,text);DongLaoRuntime.checkVoice(app,voice);if(!Thread.currentThread().isInterrupted())disk.audio(key,wav);return wav;
    }
    private byte[] previewVietTiny(String voice,String text)throws Exception{
        if(!VietTinyModels.ready(app))throw new IOException("Cài model VietTiny, QuickJS và runtime chung");
        String selected=VietTinyModels.voice(voice),key=VietTinyModels.key(selected,text);
        DiskCache disk=DiskCache.get(app);byte[] hit=new File(VietTinyModels.directory(app),".native-load").exists()?null:disk.audio(key);if(hit!=null)return hit;
        byte[] wav=PiperRuntime.get(app).synthesizeVietTiny(selected,text,true);
        if(!Thread.currentThread().isInterrupted())disk.audio(key,wav);return wav;
    }
    private byte[] previewPiper(String voice,int speaker,String text)throws Exception{
        PiperModels.Model model=PiperModels.selected(app);if(!model.id.equals(voice))throw new IOException("Giọng Piper đã thay đổi");
        PiperRuntime piper=PiperRuntime.get(app);text=piper.spoken(model,text);
        String key=CueContext.hash("piper-pcm16-v1",model.id,String.valueOf(speaker),text);DiskCache disk=DiskCache.get(app);byte[] hit=disk.audio(key);
        if(hit!=null)return hit;
        byte[] wav=piper.synthesizePrepared(model,text,speaker);if(!Thread.currentThread().isInterrupted())disk.audio(key,wav);return wav;
    }
    private byte[] previewAndroid(String pkg,String voice,String text)throws Exception{
        CountDownLatch init=new CountDownLatch(1);AtomicInteger state=new AtomicInteger(TextToSpeech.ERROR);
        TextToSpeech.OnInitListener listener=code->{state.set(code);init.countDown();};
        TextToSpeech t=pkg.isEmpty()?new TextToSpeech(app,listener):new TextToSpeech(app,listener,pkg);
        File file=null;
        try{
            if(!init.await(8,TimeUnit.SECONDS)||state.get()!=TextToSpeech.SUCCESS)throw new IOException("Android TTS chưa sẵn sàng");
            AndroidTtsFiles.configure(t,voice,"vi-VN");DiskCache disk=DiskCache.get(app);String key=AndroidTtsFiles.cacheKey(t,pkg,voice,"vi-VN",text);
            if(key!=null){byte[] hit=disk.audio(key);if(hit!=null)return hit;}
            String id=UUID.randomUUID().toString();CountDownLatch done=new CountDownLatch(1);AtomicInteger result=new AtomicInteger(TextToSpeech.ERROR);
            t.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                public void onStart(String utterance){}
                public void onDone(String utterance){if(id.equals(utterance)){result.set(TextToSpeech.SUCCESS);done.countDown();}}
                public void onError(String utterance){if(id.equals(utterance))done.countDown();}
                public void onStop(String utterance,boolean interrupted){if(id.equals(utterance))done.countDown();}
            });
            file=File.createTempFile("tts-preview-",".wav",app.getCacheDir());
            if(t.synthesizeToFile(text,new Bundle(),file,id)!=TextToSpeech.SUCCESS)throw new IOException("Engine từ chối tổng hợp");
            if(!done.await(15,TimeUnit.SECONDS)||result.get()!=TextToSpeech.SUCCESS)throw new IOException("Tổng hợp TTS thất bại hoặc quá hạn");
            byte[] wav=AndroidTtsFiles.readWav(file);if(key!=null&&!Thread.currentThread().isInterrupted())disk.audio(key,wav);return wav;
        }finally{try{t.stop();}finally{t.shutdown();if(file!=null)file.delete();}}
    }
    public void cancel(){generation++;if(job!=null){job.cancel(true);job=null;}if(output!=null){output.close();output=null;}state(State.IDLE);}
    public void close(){if(closed)return;cancel();closed=true;worker.shutdownNow();ui.removeCallbacksAndMessages(null);}
}
