package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import io.nmd29.wvttsbridge.narration.CueContext;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** One lazily opened, serially owned GGUF engine, independent of Piper and ORT. */
public final class DongLaoRuntime {
    public static final String ENGINE=HuggingFacePolicy.DONG_ID, VOICE="bich-tinh";
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"donglao-tts");t.setDaemon(true);return t;});
    private static final ResidentModel<Engine> MODEL=new ResidentModel<>();
    private static final java.util.concurrent.atomic.AtomicBoolean requested=new java.util.concurrent.atomic.AtomicBoolean();
    private DongLaoRuntime(){}
    public static boolean ready(Context c){return HuggingFaceModels.ready(c,ENGINE);}
    public static boolean selected(Context c){return ENGINE.equals(c.getSharedPreferences("bridge",Context.MODE_PRIVATE).getString("ttsEngine",""));}
    public static void select(Context c){
        if(!ready(c))return;
        c.getSharedPreferences("bridge",Context.MODE_PRIVATE).edit().putString("ttsEngine",ENGINE).putString("ttsVoice",VOICE).apply();
        PiperRuntime.releaseMemory();
    }
    public static String key(Context c,String text){return CueContext.hash("donglao-q8-v1",HuggingFaceModels.revision(c,ENGINE),VOICE,text);}
    public static void releaseMemory(){if(requested.getAndSet(false))WORKER.execute(MODEL::clear);}
    public static byte[] synthesize(Context c,String text)throws Exception{
        Context app=c.getApplicationContext();
        if(!ready(app)||!selected(app))throw new IOException("Cài model/runtime và chọn DongLaoTTS");
        requested.set(true);
        Future<byte[]> task=WORKER.submit(()->{
            if(!selected(app))throw new IOException("Đã đổi engine");
            PiperRuntime.releaseMemory();
            Engine engine=MODEL.get(HuggingFaceModels.revision(app,ENGINE),()->new Engine(app));
            byte[] out=engine.synthesize(text);
            if(!selected(app)||Thread.currentThread().isInterrupted())throw new InterruptedException();
            return out;
        });
        try{return task.get();}catch(InterruptedException e){task.cancel(true);throw e;}catch(ExecutionException e){
            Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("DongLaoTTS runtime lỗi",cause);
        }finally{ModelMemory.scheduleIdleTrim();}
    }
    private static final class Engine implements AutoCloseable{
        long handle;
        Engine(Context c)throws Exception{
            File model=HuggingFaceModels.verifiedModel(c,ENGINE);SpeechRuntimePack pack=SpeechRuntimePack.DONG;pack.prepare(c);
            handle=nativeOpen(model.getPath(),pack.file(c,"sea_g2p.bin").getPath(),pack.file(c,"bich-tinh.f32").getPath());
            if(handle==0)throw new IOException("Không nạp được DongLaoTTS");
        }
        byte[] synthesize(String text)throws Exception{
            String value=java.text.Normalizer.normalize(text.trim(),java.text.Normalizer.Form.NFC).replaceAll("\\s+"," ");
            if(value.isEmpty())throw new IOException("Văn bản rỗng");
            if(".!?…\"'".indexOf(value.charAt(value.length()-1))<0)value+=".";
            boolean vi=value.toLowerCase(java.util.Locale.ROOT).matches("(?s).*[ăâđêôơưàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ].*");
            return PiperRuntime.wav(nativeSynthesize(handle,value.getBytes(StandardCharsets.UTF_8),vi),24000);
        }
        public void close(){if(handle!=0){nativeClose(handle);handle=0;}}
    }
    private static native long nativeOpen(String model,String dictionary,String voice)throws IOException;
    private static native byte[] nativeSynthesize(long handle,byte[] text,boolean vi)throws IOException;
    private static native void nativeClose(long handle);
}
