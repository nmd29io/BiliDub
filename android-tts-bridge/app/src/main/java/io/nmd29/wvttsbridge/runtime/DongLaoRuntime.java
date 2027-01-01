package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import io.nmd29.wvttsbridge.narration.CueContext;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** One lazily opened, serially owned GGUF engine, independent of Piper and ORT. */
public final class DongLaoRuntime {
    public static final String ENGINE=HuggingFacePolicy.DONG_ID, VOICE=DongLaoVoiceData.DEFAULT;
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"donglao-tts");t.setDaemon(true);return t;});
    private static final ResidentModel<Engine> MODEL=new ResidentModel<>();
    private static final java.util.concurrent.atomic.AtomicBoolean requested=new java.util.concurrent.atomic.AtomicBoolean();
    private DongLaoRuntime(){}
    public static boolean ready(Context c){return HuggingFaceModels.ready(c,ENGINE);}
    public static boolean selected(Context c){return ENGINE.equals(c.getSharedPreferences("bridge",Context.MODE_PRIVATE).getString("ttsEngine",""));}
    public static String voice(Context c){
        return normalizeVoice(c,c.getSharedPreferences("bridge",Context.MODE_PRIVATE).getString("ttsVoice",VOICE));
    }
    private static String normalizeVoice(Context c,String id){
        if(VOICE.equals(id))return VOICE;
        try{return DongLaoVoicePack.catalogue(c).containsKey(id)?id:VOICE;}catch(IOException e){return VOICE;}
    }
    public static String voiceLabel(Context c){
        String id=voice(c);
        try{DongLaoVoiceData.Voice v=DongLaoVoicePack.catalogue(c).get(id);if(v!=null)return v.name;}catch(IOException ignored){}
        return "Bích Tịnh";
    }
    public static boolean voiceReady(Context c,String id){return id!=null&&ready(c)&&(VOICE.equals(id)||DongLaoVoicePack.installed(c)&&id.equals(normalizeVoice(c,id)));}
    public static void select(Context c){
        if(selected(c))return;
        String id=normalizeVoice(c,c.getSharedPreferences("bridge",Context.MODE_PRIVATE).getString("donglaoVoice",VOICE));
        if(!voiceReady(c,id))id=VOICE;
        select(c,id);
    }
    public static boolean select(Context c,String id){
        if(id==null||!id.equals(normalizeVoice(c,id))||!voiceReady(c,id))return false;
        c.getSharedPreferences("bridge",Context.MODE_PRIVATE).edit().putString("ttsEngine",ENGINE).putString("ttsVoice",id).putString("donglaoVoice",id).apply();
        PiperRuntime.releaseMemory();return true;
    }
    public static void checkVoice(Context c,String voice)throws InterruptedException{
        if(Thread.currentThread().isInterrupted()||!selected(c)||!voice.equals(voice(c)))throw new InterruptedException("Đã đổi giọng hoặc bộ máy TTS");
    }
    public static String key(Context c,String voice,String text){return CueContext.hash("donglao-q8-v1",HuggingFaceModels.revision(c,ENGINE),voice,text);}
    public static void releaseMemory(){if(requested.getAndSet(false))WORKER.execute(MODEL::clear);}
    public static byte[] synthesize(Context c,String voice,String text)throws Exception{
        Context app=c.getApplicationContext();
        checkVoice(app,voice);
        if(!voiceReady(app,voice))throw new IOException("Cài model/runtime hoặc gói giọng DongLaoTTS");
        requested.set(true);
        Future<byte[]> task=WORKER.submit(()->{
            checkVoice(app,voice);
            PiperRuntime.releaseMemory();
            Engine engine=MODEL.get(HuggingFaceModels.revision(app,ENGINE)+":"+voice,()->new Engine(app,voice));
            checkVoice(app,voice);
            byte[] out=engine.synthesize(text);
            checkVoice(app,voice);
            return out;
        });
        try{return task.get();}catch(InterruptedException e){task.cancel(true);throw e;}catch(ExecutionException e){
            Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("DongLaoTTS runtime lỗi",cause);
        }finally{ModelMemory.scheduleIdleTrim();}
    }
    private static final class Engine implements AutoCloseable{
        long handle;
        Engine(Context c,String voice)throws Exception{
            File model=HuggingFaceModels.verifiedModel(c,ENGINE);SpeechRuntimePack pack=SpeechRuntimePack.DONG;pack.prepare(c);
            // Build 185 already carries the default prompt; keep that runtime and cache compatible.
            File temp=null;
            try{
                File prompt=pack.file(c,"bich-tinh.f32");
                if(!VOICE.equals(voice)){
                    byte[] bytes=DongLaoVoicePack.prompt(c,voice);
                    temp=File.createTempFile("donglao-voice-",".f32",c.getCacheDir());
                    try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);}
                    prompt=temp;
                }
                handle=nativeOpen(model.getPath(),pack.file(c,"sea_g2p.bin").getPath(),prompt.getPath());
            }finally{if(temp!=null)temp.delete();}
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
