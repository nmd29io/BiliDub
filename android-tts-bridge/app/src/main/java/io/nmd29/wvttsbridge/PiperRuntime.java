package io.nmd29.wvttsbridge;
import android.content.Context;
import android.content.res.AssetManager;
import dev.ihorshevchuk.piper.engine.PiperEngine;
import java.io.*;
import java.util.concurrent.*;

/** Serial native runtime with persistent ONNX session, return standard PCM16 WAV. */
final class PiperRuntime {
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"BiliDub-Piper");t.setDaemon(true);return t;});
    private final Context context;
    private PiperEngine engine;private long handle;private volatile String loaded="";
    private volatile long lastUse;private long lastTrimLog;
    private final java.util.concurrent.atomic.AtomicBoolean trimPending=new java.util.concurrent.atomic.AtomicBoolean(false);
    private static PiperRuntime shared;
    private final java.util.concurrent.atomic.AtomicBoolean warming=new java.util.concurrent.atomic.AtomicBoolean(false);
    private PiperRuntime(Context context){this.context=context.getApplicationContext();}
    static synchronized PiperRuntime get(Context c){if(shared==null)shared=new PiperRuntime(c);return shared;}
    static boolean bundled(Context c){return new File(c.getApplicationInfo().nativeLibraryDir,"libpiper_jni.so").isFile();}
    static boolean available(Context c){return bundled(c)||PiperNativePack.available(c);}
    private static boolean verifiedNative;
    private static synchronized void loadNative(Context c)throws Exception{
        if(bundled(c)){PiperEngine.load(null);return;}
        if(!verifiedNative){PiperNativePack.verify(c);PiperEngine.load(new File(PiperNativePack.directory(c),PiperNativePack.LIB));verifiedNative=true;}
    }
    static void deleteDownloaded(Context c)throws Exception{
        if(PlaybackService.currentMedia()!=null)throw new IOException("Đóng video trước khi xóa Piper runtime");
        if(PiperModels.ENGINE.equals(TtsChoices.prefs(c).getString("ttsEngine","")))TtsChoices.prefs(c).edit().putString("ttsEngine","").remove("ttsVoice").apply();
        Future<?> task=WORK.submit(()->{PiperRuntime current; synchronized(PiperRuntime.class){current=shared;}if(current!=null)current.release("xóa runtime");PiperNativePack.delete(c);synchronized(PiperRuntime.class){verifiedNative=false;}return null;});
        task.get();
    }
    static void warmSelected(Context c){if(available(c))get(c).warm();}
    static void afterWork(Runnable done){WORK.execute(done);}
    static synchronized String memoryStatus(){return shared==null?"Chưa nạp":shared.warming.get()?"Đang nạp…":shared.loaded.isEmpty()?"Chưa nạp":"Đã nạp";}
    static void unloadSelected(Runnable done){WORK.execute(()->{
        try{PiperRuntime current;synchronized(PiperRuntime.class){current=shared;}if(current!=null)current.release("thủ công");}
        catch(Exception|LinkageError e){BridgeLog.add("Piper · lỗi giải phóng model");}
        finally{done.run();}
    });}
    static synchronized void releaseMemory(){if(shared!=null)shared.unload();}
    static synchronized void trimMemory(String reason){if(shared!=null)shared.requestTrim(reason);}
    private void touch(){lastUse=android.os.SystemClock.elapsedRealtime();}
    private void requestTrim(String reason){
        if(!trimPending.compareAndSet(false,true))return;
        WORK.execute(()->{try{
            if(handle==0)return;
            long now=android.os.SystemClock.elapsedRealtime();
            if(PiperRetention.canTrim(PlaybackService.playbackInUse(),warming.get(),now-lastUse)){
                release("bộ nhớ · "+reason);
            }else if(now-lastTrimLog>=5000){
                lastTrimLog=now;BridgeLog.add("Piper · giữ model đang dùng · "+reason);
            }
        }finally{trimPending.set(false);}});
    }
    void warm(){
        if(!available(context)||!PiperModels.ENGINE.equals(TtsChoices.prefs(context).getString("ttsEngine","")))return;
        final String requested=TtsChoices.prefs(context).getString("ttsVoice","");
        if(requested.isEmpty()||requested.equals(loaded)||!warming.compareAndSet(false,true))return;
        WORK.execute(()->{try{
            if(PiperModels.ENGINE.equals(TtsChoices.prefs(context).getString("ttsEngine","")))ensure(PiperModels.selected(context));
        }catch(Exception|LinkageError e){BridgeLog.add("Piper · nạp trước chưa thành công · "+e.getMessage());}
        finally{warming.set(false);if(!requested.equals(TtsChoices.prefs(context).getString("ttsVoice","")))warm();}});

    }
    byte[] synthesize(String text)throws Exception{
        
        PiperModels.Model model=PiperModels.selected(context);
        int speaker=TtsChoices.prefs(context).getInt("piperSpeaker",0);
        return synthesize(model,text,speaker);
    }
    byte[] synthesize(PiperModels.Model model,String text,int speaker)throws Exception{
        touch();
        Future<byte[]> task=WORK.submit(()->{touch();try{return run(model,text,speaker);}finally{touch();}});
        try{return task.get();}
        catch(InterruptedException e){task.cancel(true);throw e;}
        catch(ExecutionException e){Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("Piper native · "+cause,cause);}
    }
    private byte[] run(PiperModels.Model model,String text,int speaker)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        if(text==null||text.trim().isEmpty()||text.length()>4096)throw new IOException("Văn bản Piper không hợp lệ");
        ensure(model);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        ByteArrayOutputStream pcm=new ByteArrayOutputStream();int sampleRate=0;
        try{
            float[] options=engine.nativeDefaultOptions(handle);
            if(options==null||options.length<4)throw new IOException("Piper không trả cấu hình");
            int rc=engine.nativeSynthesizeStart(handle,text,Math.max(0,Math.min(model.info.speakers-1,speaker)),options[1],options[2],options[3]);
            if(rc!=0)throw new IOException("Piper lỗi tổng hợp · "+rc);
            for(int i=0;i<1024;i++){
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                float[] samples=engine.nativeSynthesizeNext(handle);if(samples==null)break;
                if(samples.length==0)continue;
                int rate=engine.nativeLastChunkSampleRate(handle);
                if(rate<8000||rate>96000||(sampleRate!=0&&sampleRate!=rate))throw new IOException("Piper trả sample rate lỗi");
                sampleRate=rate;
                if((long)pcm.size()+samples.length*2L>8*1024*1024-44)throw new IOException("Âm thanh Piper quá dài");
                byte[] b=new byte[samples.length*2];
                for(int k=0;k<samples.length;k++){
                    float v=samples[k];int x=Float.isNaN(v)?0:Math.round(Math.max(-1f,Math.min(1f,v))*32767f);
                    b[k*2]=(byte)x;b[k*2+1]=(byte)(x>>>8);
                }
                pcm.write(b);
                if(i==1023)throw new IOException("Quá nhiều đoạn âm thanh Piper");
            }
        }finally{engine.nativeEndSession(handle);}
        if(pcm.size()==0)throw new IOException("Piper không trả âm thanh");
        return wav(pcm.toByteArray(),sampleRate);
    }
    private void ensure(PiperModels.Model model)throws Exception{
        if(!available(context))throw new IOException("Piper Runtime chưa cài");
        loadNative(context);
        if(handle!=0&&loaded.equals(model.id))return;
        long start=android.os.SystemClock.elapsedRealtime();
        if(handle==0||!loaded.equals(model.id)){
            release("đổi model");
            File data=stageEspeak(context);
            if(!PiperLexicons.missing(data,model.info.phonemeVoice).isEmpty())throw new IOException("Thiếu từ điển eSpeak · nhập gói bổ sung trong Piper Native");
            try{engine=new PiperEngine();handle=engine.nativeCreate(model.model.getAbsolutePath(),model.config.getAbsolutePath(),data.getAbsolutePath(),null,null,Math.max(1,Math.min(2,Runtime.getRuntime().availableProcessors())));}
            catch(LinkageError e){throw new IOException("Không nạp được Piper native",e);}
            if(handle==0)throw new IOException("Piper không mở được model ONNX/JSON");
            loaded=model.id;touch();BridgeLog.add("Piper "+engine.nativeVersion()+" · "+model.label);
        }
        BridgeLog.add("Piper · nạp model "+(android.os.SystemClock.elapsedRealtime()-start)+" ms");
    }
    void importLexicons(android.net.Uri uri)throws Exception{
        Future<?> task=WORK.submit(()->{
            File data=stageEspeak(context);
            try(InputStream in=context.getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Không đọc được gói từ điển");
                release("đổi từ điển");PiperLexicons.install(in,data);
            }
            return null;
        });
        try{task.get();}catch(InterruptedException e){task.cancel(true);throw e;}
        catch(ExecutionException e){Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("Lỗi từ điển",cause);}
    }
    static boolean lexiconsInstalled(Context c){return PiperLexicons.complete(PiperNativePack.available(c)?PiperNativePack.data(c):new File(c.getFilesDir(),"piper-espeak-0295dce"));}
    static byte[] wav(byte[] pcm,int rate)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream(44+pcm.length);
        out.write(new byte[]{'R','I','F','F'});le32(out,36+pcm.length);out.write(new byte[]{'W','A','V','E','f','m','t',' '});le32(out,16);
        le16(out,1);le16(out,1);le32(out,rate);le32(out,rate*2);le16(out,2);le16(out,16);out.write(new byte[]{'d','a','t','a'});le32(out,pcm.length);out.write(pcm);return out.toByteArray();
    }
    private static void le32(OutputStream out,int x)throws IOException{for(int i=0;i<4;i++)out.write(x>>>(i*8));}
    private static void le16(OutputStream out,int x)throws IOException{out.write(x);out.write(x>>>8);}
    private void release(String reason){if(handle!=0){try{engine.nativeDestroy(handle);}finally{handle=0;loaded="";BridgeLog.add("Piper · giải phóng model · "+reason);}}engine=null;}
    void unload(){WORK.execute(()->{if(!PiperModels.ENGINE.equals(TtsChoices.prefs(context).getString("ttsEngine","")))release("đổi bộ máy TTS");});}
    // Process-owned session survives normal service shutdown.
    private static File stageEspeak(Context c)throws IOException{
        if(PiperNativePack.available(c))return PiperNativePack.data(c);
        File dir=new File(c.getFilesDir(),"piper-espeak-0295dce");
        if(new File(dir,".complete").isFile()&&new File(dir,"phontab").isFile()&&new File(dir,"vi_dict").isFile())return dir;
        File temp=new File(c.getFilesDir(),"piper-espeak-stage");PiperModels.erase(temp);PiperModels.erase(dir);
        if(!temp.mkdirs())throw new IOException("Không tạo được dữ liệu eSpeak");
        try{
            copyAssets(c.getAssets(),"espeak-ng-data",temp);
            if(!new File(temp,"phontab").isFile()||!new File(temp,"vi_dict").isFile())throw new IOException("Thiếu dữ liệu eSpeak");
            if(!new File(temp,".complete").createNewFile()||!temp.renameTo(dir))throw new IOException("Không lưu được eSpeak");
            return dir;
        }finally{PiperModels.erase(temp);}
    }
    private static void copyAssets(AssetManager assets,String path,File out)throws IOException{
        String[] children=assets.list(path);
        if(children!=null&&children.length>0){if(!out.isDirectory()&&!out.mkdirs())throw new IOException("Không tạo được eSpeak");for(String child:children)copyAssets(assets,path+"/"+child,new File(out,child));}
        else try(InputStream in=assets.open(path);OutputStream dst=new FileOutputStream(out)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)dst.write(b,0,n);}
    }
}
