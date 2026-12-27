package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.runtime.PiperRuntime;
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
    private static final String TEXT="Xin chào, đây là bản thử giọng đọc tiếng Việt.";
    private final Context app;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-voice-preview"));
    private Future<?> job;
    private AudioOutput output;
    private int generation;private boolean closed;
    public TtsPreview(Context c){app=c.getApplicationContext();}
    // All lifecycle methods run on the UI thread. Old jobs cannot play after cancellation.
    public void start(BiConsumer<String,Boolean> message){
        if(closed)return;cancel();int ticket=generation;String pkg=TtsChoices.prefs(app).getString("ttsEngine",""),voice=TtsChoices.prefs(app).getString("ttsVoice","");
        int speaker=TtsChoices.prefs(app).getInt("piperSpeaker",0);
        boolean piper=PiperModels.ENGINE.equals(pkg);String label=piper?"Piper":"Android TTS";
        message.accept("Đang thử "+label+"…",false);
        job=worker.submit(()->{
            long began=SystemClock.elapsedRealtime();
            try{
                byte[] wav=piper?previewPiper(voice,speaker):previewAndroid(pkg,voice);
                long elapsed=SystemClock.elapsedRealtime()-began;
                ui.post(()->{if(closed||ticket!=generation)return;try{
                    output=new AudioOutput(app);output.setVolume(TtsChoices.prefs(app).getInt("voiceVolume",100)/100f);
                    output.play(wav,30,1,ms->ui.post(()->{if(!closed&&ticket==generation)message.accept(label+" · bắt đầu phát "+(elapsed+ms)+" ms",true);}));
                    message.accept(label+" · sẵn sàng "+elapsed+" ms",false);
                }catch(Exception ex){cancel();message.accept("Lỗi phát thử "+label,true);}});
            }catch(Exception ex){if(!Thread.currentThread().isInterrupted())ui.post(()->{if(!closed&&ticket==generation)message.accept("Lỗi "+label+" · "+(ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage()),true);});}
        });
    }
    private byte[] previewPiper(String voice,int speaker)throws Exception{
        PiperModels.Model model=PiperModels.selected(app);if(!model.id.equals(voice))throw new IOException("Giọng Piper đã thay đổi");
        String key=CueContext.hash("piper-pcm16-v1",model.id,String.valueOf(speaker),TEXT);DiskCache disk=DiskCache.get(app);byte[] hit=disk.audio(key);
        if(hit!=null)return hit;
        byte[] wav=PiperRuntime.get(app).synthesize(model,TEXT,speaker);if(!Thread.currentThread().isInterrupted())disk.audio(key,wav);return wav;
    }
    private byte[] previewAndroid(String pkg,String voice)throws Exception{
        CountDownLatch init=new CountDownLatch(1);AtomicInteger state=new AtomicInteger(TextToSpeech.ERROR);
        TextToSpeech.OnInitListener listener=code->{state.set(code);init.countDown();};
        TextToSpeech t=pkg.isEmpty()?new TextToSpeech(app,listener):new TextToSpeech(app,listener,pkg);
        File file=null;
        try{
            if(!init.await(8,TimeUnit.SECONDS)||state.get()!=TextToSpeech.SUCCESS)throw new IOException("Android TTS chưa sẵn sàng");
            AndroidTtsFiles.configure(t,voice,"vi-VN");DiskCache disk=DiskCache.get(app);String key=AndroidTtsFiles.cacheKey(t,pkg,voice,"vi-VN",TEXT);
            if(key!=null){byte[] hit=disk.audio(key);if(hit!=null)return hit;}
            String id=UUID.randomUUID().toString();CountDownLatch done=new CountDownLatch(1);AtomicInteger result=new AtomicInteger(TextToSpeech.ERROR);
            t.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                public void onStart(String utterance){}
                public void onDone(String utterance){if(id.equals(utterance)){result.set(TextToSpeech.SUCCESS);done.countDown();}}
                public void onError(String utterance){if(id.equals(utterance))done.countDown();}
                public void onStop(String utterance,boolean interrupted){if(id.equals(utterance))done.countDown();}
            });
            file=File.createTempFile("tts-preview-",".wav",app.getCacheDir());
            if(t.synthesizeToFile(TEXT,new Bundle(),file,id)!=TextToSpeech.SUCCESS)throw new IOException("Engine từ chối tổng hợp");
            if(!done.await(15,TimeUnit.SECONDS)||result.get()!=TextToSpeech.SUCCESS)throw new IOException("Tổng hợp TTS thất bại hoặc quá hạn");
            byte[] wav=AndroidTtsFiles.readWav(file);if(key!=null&&!Thread.currentThread().isInterrupted())disk.audio(key,wav);return wav;
        }finally{try{t.stop();}finally{t.shutdown();if(file!=null)file.delete();}}
    }
    public void cancel(){generation++;if(job!=null){job.cancel(true);job=null;}if(output!=null){output.close();output=null;}}
    public void close(){if(closed)return;cancel();closed=true;worker.shutdownNow();ui.removeCallbacksAndMessages(null);}
}
