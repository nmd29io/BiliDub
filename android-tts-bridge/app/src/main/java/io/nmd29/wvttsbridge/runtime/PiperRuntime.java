package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.subtitle_asr.AsrRuntime;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.PiperPhones;
import io.nmd29.wvttsbridge.playback.PlaybackService;
import io.nmd29.wvttsbridge.SherpaLoader;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.narration.ViSpeech;
import io.nmd29.wvttsbridge.narration.NghiLexicon;
import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.util.concurrent.*;

/** Serial native runtime with persistent ONNX session, return standard PCM16 WAV. */
public final class PiperRuntime {
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"BiliDub-Piper");t.setDaemon(true);return t;});
    private final Context context;
    private OfflineTts engine;private VietTinyText vietTinyText;private String phonemeVoice="";private volatile String loaded="";
    private volatile long lastUse;private long lastTrimLog;
    private final java.util.concurrent.atomic.AtomicBoolean trimPending=new java.util.concurrent.atomic.AtomicBoolean(false);
    private static PiperRuntime shared;
    private final java.util.concurrent.atomic.AtomicBoolean warming=new java.util.concurrent.atomic.AtomicBoolean(false);
    private PiperRuntime(Context context){this.context=context.getApplicationContext();}
    public static synchronized PiperRuntime get(Context c){if(shared==null)shared=new PiperRuntime(c);return shared;}
    public static boolean available(Context c){return AsrRuntime.installed(c)&&PiperNativePack.available(c);}
    private volatile NghiLexicon speechLexicon;
    private NghiLexicon effectiveLexicon;private String customCsv;
    private synchronized NghiLexicon speechLexicon()throws IOException{
        if(speechLexicon==null){
            try(InputStream words=context.getAssets().open("nghitts/non-vietnamese-words.csv");InputStream acronyms=context.getAssets().open("nghitts/acronyms.csv")){
                speechLexicon=NghiLexicon.load(words,acronyms);
            }
        }
        String csv=context.getSharedPreferences(NghiLexicon.PREFS,Context.MODE_PRIVATE).getString(NghiLexicon.KEY,"");
        if(effectiveLexicon==null||!csv.equals(customCsv)){effectiveLexicon=speechLexicon.withOverrides(csv);customCsv=csv;}
        return effectiveLexicon;
    }
    public String spoken(PiperModels.Model model,String text)throws IOException{
        String lang=model.info.phonemeVoice.isEmpty()?model.info.language:model.info.phonemeVoice;
        return lang.startsWith("vi")?ViSpeech.normalize(text,speechLexicon()):text;
    }
    static void deleteDownloaded(Context c)throws Exception{
        if(PlaybackService.currentMedia()!=null)throw new IOException("Đóng video trước khi xóa Piper runtime");
        if(PiperModels.ENGINE.equals(TtsChoices.prefs(c).getString("ttsEngine","")))TtsChoices.prefs(c).edit().putString("ttsEngine","").remove("ttsVoice").apply();
        Future<?> task=WORK.submit(()->{PiperRuntime current; synchronized(PiperRuntime.class){current=shared;}if(current!=null&&!VietTinyModels.ID.equals(current.loaded))current.release("xóa runtime");PiperNativePack.delete(c);return null;});
        task.get();
    }
    private static final java.util.concurrent.atomic.AtomicBoolean deferred=new java.util.concurrent.atomic.AtomicBoolean();
    public static void resumeMigration(Context c){if(deferred.getAndSet(false))migrateInstalled(c);}
    private static boolean busy(){
        if(!PlaybackService.playbackInUse())return false;
        deferred.set(true);return true;
    }
    /** Backfill one voice per worker turn. Playback and manual preview keep priority. */
    public static void migrateInstalled(Context c){
        Context app=c.getApplicationContext();
        WORK.execute(()->{
            PiperNativePack.removeLegacy(app);
            if(!available(app))return;
            migrateNext(app,PiperModels.list(app).iterator());
        });
    }
    private static void migrateNext(Context app,java.util.Iterator<PiperModels.Model> queue){
        while(queue.hasNext()){
            PiperModels.Model model=queue.next();
            if(!model.model.isFile())continue;
            try{if(PiperOnnx.ready(model.model)&&new File(model.model.getParentFile(),"tokens.txt").length()>0)continue;}
            catch(IOException e){continue;}
            WORK.execute(()->{
                if(busy()||!available(app))return;
                migrateOne(app,model);migrateNext(app,queue);
            });
            break;
        }
    }
    private static void migrateOne(Context app,PiperModels.Model model){
        if(!model.model.isFile()||!available(app))return;
        // A process killed in native initialization must not continuously reopen the same voice at startup.
        File guard=new File(model.model.getParentFile(),".sherpa-probe");
        if(guard.exists()){
            new File(guard.getParentFile(),".voice-vits.tmp.onnx").delete();
            return;
        }
        PiperRuntime probe=new PiperRuntime(app);
        try{
            if(PiperOnnx.ready(model.model)&&new File(model.model.getParentFile(),"tokens.txt").length()>0)return;
            probe.ensure(model,true);
        }catch(Exception|LinkageError e){BridgeLog.add("Sherpa · giữ model gốc · "+model.label+" · "+e.getClass().getSimpleName());}
        finally{probe.release("xong kiểm tra");}
    }
    public static void installed(Context c,PiperModels.Model model){
        Context app=c.getApplicationContext();
        WORK.execute(()->{if(!busy())migrateOne(app,model);});
    }
    static void warmSelected(Context c){if(available(c)||VietTinyModels.ready(c))get(c).warm();}
    static void unloadSelected(Runnable done){WORK.execute(()->{
        try{PiperRuntime current;synchronized(PiperRuntime.class){current=shared;}if(current!=null)current.release("thủ công");}
        catch(Exception|LinkageError e){BridgeLog.add("Piper · lỗi giải phóng model");}
        finally{done.run();}
    });}
    public static synchronized void releaseMemory(){if(shared!=null)shared.unload();}
    public static synchronized void trimMemory(String reason){if(shared!=null)shared.requestTrim(reason,true);}
    static synchronized void trimIdle(){if(shared!=null)shared.requestTrim("không còn video",false);}
    private void touch(){lastUse=android.os.SystemClock.elapsedRealtime();}
    private void afterUse(){touch();if(!PlaybackService.playbackInUse())ModelMemory.scheduleIdleTrim();}
    private void requestTrim(String reason,boolean pressure){
        if(!trimPending.compareAndSet(false,true))return;
        WORK.execute(()->{try{
            if(engine==null)return;
            long now=android.os.SystemClock.elapsedRealtime();
            if(PiperRetention.canTrim(PlaybackService.playbackInUse(),warming.get(),now-lastUse,pressure)){
                release("bộ nhớ · "+reason);
            }else if(now-lastTrimLog>=5000){
                lastTrimLog=now;BridgeLog.add((VietTinyModels.ID.equals(loaded)?"VietTiny · giữ model đang dùng · ":"Piper · giữ model đang dùng · ")+reason);
            }
        }finally{trimPending.set(false);}});
    }
    private boolean selectedVietTiny(){return VietTinyModels.ENGINE.equals(TtsChoices.prefs(context).getString("ttsEngine",""));}
    private String requestedModel(){
        String selected=TtsChoices.prefs(context).getString("ttsEngine","");
        if(VietTinyModels.ENGINE.equals(selected))return VietTinyModels.ready(context)?VietTinyModels.ID:"";
        if(PiperModels.ENGINE.equals(selected)&&available(context))return TtsChoices.prefs(context).getString("ttsVoice","");
        return "";
    }
    public void warm(){
        final String requested=requestedModel();
        if(requested.isEmpty()||requested.equals(loaded)||!warming.compareAndSet(false,true))return;
        WORK.execute(()->{try{
            if(!requested.equals(requestedModel()))return;
            if(selectedVietTiny())ensureVietTiny(true);else ensure(PiperModels.selected(context),true);
        }catch(Exception|LinkageError e){BridgeLog.add("Sherpa TTS · nạp trước chưa thành công · "+e.getClass().getSimpleName());}
        finally{warming.set(false);if(!requested.equals(requestedModel()))warm();else if(!PlaybackService.playbackInUse())ModelMemory.scheduleIdleTrim();}});
    }
    /** VietTiny uses the same verified Sherpa session and serial worker, without eSpeak. */
    public byte[] synthesizeVietTiny(String voice,String text,boolean explicitPreview)throws Exception{
        if(VietTinyModels.sid(voice)<0)throw new IOException("Giọng VietTiny không hợp lệ");
        touch();Future<byte[]> task=WORK.submit(()->{touch();try{return runVietTiny(voice,text,explicitPreview);}finally{afterUse();}});
        try{return task.get();}
        catch(InterruptedException e){task.cancel(true);throw e;}
        catch(ExecutionException e){Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("VietTiny · "+cause.getClass().getSimpleName(),cause);}
    }
    private void ensureVietTiny(boolean automatic)throws Exception{
        if(!VietTinyModels.ready(context))throw new IOException("Cài VietTiny, QuickJS và ONNX Runtime chung trong Quản lý model");
        File dir=VietTinyModels.directory(context),guard=new File(dir,".native-load");
        if(automatic&&guard.exists())throw new IOException("VietTiny cần thử giọng thủ công sau lần nạp gián đoạn");
        if(engine!=null&&VietTinyModels.ID.equals(loaded)&&vietTinyText!=null)return;
        release("đổi model");
        VietTinyModels.verify(context);
        SherpaLoader.prepare(context);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        OfflineTtsConfig cfg=new OfflineTtsConfig();cfg.getModel().setNumThreads(2);
        cfg.setMaxNumSentences(1);
        OfflineTtsVitsModelConfig vits=cfg.getModel().getVits();
        vits.setModel(new File(dir,"model.onnx").getAbsolutePath());vits.setTokens(new File(dir,"tokens.txt").getAbsolutePath());
        if(!guard.exists()&&!guard.createNewFile())throw new IOException("Không tạo được dấu kiểm tra VietTiny");
        OfflineTts candidate=null;VietTinyText frontend=null;
        try{
            VietTinyRuntimePack.prepare(context);
            try(InputStream js=context.getAssets().open("viettiny/g2p.js");InputStream dict=new FileInputStream(new File(dir,"lexicon.txt.gz"));InputStream tokens=new FileInputStream(new File(dir,"tokens.txt"))){
                frontend=new VietTinyText(js,dict,tokens,new File(SharedOrtPack.directory(context),"libonnxruntime.so").getCanonicalPath(),new File(dir,"letters.onnx").getCanonicalPath());
            }
            candidate=new OfflineTts(null,cfg);
            if(candidate.sampleRate()!=VietTinyModels.SAMPLE_RATE||candidate.numSpeakers()!=2*VietTinyModels.VOICE_COUNT)
                throw new IOException("VietTiny không khớp 24 giọng / 48 cấu hình nhịp");
            engine=candidate;vietTinyText=frontend;loaded=VietTinyModels.ID;touch();
        }finally{try{try{if(engine!=candidate&&candidate!=null)candidate.release();}finally{if(frontend!=null&&vietTinyText!=frontend)frontend.close();}}finally{guard.delete();}}
        BridgeLog.add("Sherpa "+AsrRuntime.VERSION+" · "+VietTinyModels.TITLE);
    }
    private byte[] runVietTiny(String voice,String text,boolean explicitPreview)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        ensureVietTiny(!explicitPreview);
        int sid=VietTinyModels.sid(voice);if(sid<0)throw new IOException("Giọng VietTiny không hợp lệ");
        ByteArrayOutputStream pcm=new ByteArrayOutputStream();
        File guard=new File(VietTinyModels.directory(context),".native-load");
        if(!guard.exists()&&!guard.createNewFile())throw new IOException("Không tạo được dấu kiểm tra VietTiny");
        try{
        for(VietTinyText.Sentence sentence:vietTinyText.prepare(text)){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            GenerationConfig cfg=new GenerationConfig();cfg.setSid(sid+(sentence.english?VietTinyModels.VOICE_COUNT:0));cfg.setSilenceScale(1.0f);
            cfg.setPhonemeCodepoints(new int[][]{sentence.phones});
            GeneratedAudio audio=engine.generateWithConfig("",cfg);
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            float[] samples=audio.getSamples();
            if(samples==null||samples.length==0||audio.getSampleRate()!=VietTinyModels.SAMPLE_RATE||
                samples.length>(8*1024*1024-44-pcm.size())/2)throw new IOException("VietTiny trả âm thanh không hợp lệ");
            byte[] data=new byte[samples.length*2];
            for(int i=0;i<samples.length;i++){
                float f=samples[i];if(!Float.isFinite(f))throw new IOException("VietTiny trả mẫu âm thanh không hợp lệ");
                int x=Math.round(Math.max(-1f,Math.min(1f,f))*32767f);data[2*i]=(byte)x;data[2*i+1]=(byte)(x>>>8);
            }pcm.write(data);
        }
        if(pcm.size()==0)throw new IOException("VietTiny không có âm thanh");
        return wav(pcm.toByteArray(),VietTinyModels.SAMPLE_RATE);
        }catch(InterruptedException|InterruptedIOException e){throw e;}
        catch(Exception|LinkageError e){release("VietTiny");throw e;}finally{guard.delete();}
    }
    static void removeVietTiny(Context c)throws Exception{
        Future<?> task=WORK.submit(()->{
            if(VietTinyModels.ENGINE.equals(TtsChoices.prefs(c).getString("ttsEngine","")))throw new IOException("Chọn bộ máy TTS khác trước khi xóa VietTiny");
            PiperRuntime current;synchronized(PiperRuntime.class){current=shared;}
            if(current!=null&&VietTinyModels.ID.equals(current.loaded))current.release("xóa VietTiny");
            MpvRuntimePack.delete(VietTinyModels.directory(c));return null;
        });
        try{task.get();}catch(InterruptedException e){task.cancel(true);throw e;}
        catch(ExecutionException e){Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("Lỗi xóa VietTiny",cause);}
    }
    public byte[] synthesize(String text)throws Exception{
        
        PiperModels.Model model=PiperModels.selected(context);
        int speaker=TtsChoices.prefs(context).getInt("piperSpeaker",0);
        return synthesize(model,text,speaker);
    }
    public byte[] synthesize(PiperModels.Model model,String text,int speaker)throws Exception{
        return synthesizePrepared(model,spoken(model,text),speaker);
    }
    /** Prepared text must also be the text used by the callers for their audio cache key. */
    public byte[] synthesizePrepared(PiperModels.Model model,String text,int speaker)throws Exception{
        touch();
        Future<byte[]> task=WORK.submit(()->{touch();try{return run(model,text,speaker);}finally{afterUse();}});
        try{return task.get();}
        catch(InterruptedException e){task.cancel(true);throw e;}
        catch(ExecutionException e){Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("Sherpa TTS · "+cause,cause);}
    }
    private byte[] run(PiperModels.Model model,String text,int speaker)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        if(text==null||text.trim().isEmpty()||text.length()>4096)throw new IOException("Văn bản Piper không hợp lệ");
        ensure(model);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        GeneratedAudio audio=generate(engine,model,phonemeVoice,text,speaker);
        float[] samples=audio.getSamples();
        byte[] pcm=new byte[samples.length*2];
        for(int i=0;i<samples.length;i++){
            int x=Math.round(Math.max(-1f,Math.min(1f,samples[i]))*32767f);
            pcm[2*i]=(byte)x;pcm[2*i+1]=(byte)(x>>>8);
        }
        return wav(pcm,audio.getSampleRate());
    }
    private GeneratedAudio generate(OfflineTts tts,PiperModels.Model model,String voice,String text,int speaker)throws Exception{
        GenerationConfig cfg=new GenerationConfig();
        cfg.setSid(Math.max(0,Math.min(model.info.speakers-1,speaker)));
        int[][] phones=voice.isEmpty()?new int[][]{java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFD).codePoints().toArray()}:
            PiperPhones.convert(stageEspeak(context),voice,text);
        cfg.setPhonemeCodepoints(phones);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        GeneratedAudio audio=tts.generateWithConfig("",cfg);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        float[] samples=audio.getSamples();
        if(samples==null||samples.length==0||samples.length>(8*1024*1024-44)/2||audio.getSampleRate()!=model.info.sampleRate)
            throw new IOException("Sherpa TTS trả âm thanh không hợp lệ");
        return audio;
    }
    private void ensure(PiperModels.Model model)throws Exception{ensure(model,false);}
    private void ensure(PiperModels.Model model,boolean automatic)throws Exception{
        if(!AsrRuntime.installed(context))throw new IOException("Cài ONNX Runtime chung cho TTS, ASR và dịch");
        if(engine!=null&&loaded.equals(model.id))return;
        release("đổi model");
        SherpaLoader.prepare(context);
        String voice=model.info.phonemeVoice;
        if(!voice.isEmpty()){
            File data=stageEspeak(context);
            if(!PiperLexicons.missing(data,voice).isEmpty())throw new IOException("Thiếu từ điển eSpeak");
        }
        File guard=new File(model.model.getParentFile(),".sherpa-probe");
        if(automatic&&guard.isFile()&&!PiperOnnx.ready(model.model))throw new IOException("Lần thử trước bị gián đoạn. Hãy nghe thử giọng để tiếp tục.");
        try(SherpaPiperFiles files=new SherpaPiperFiles(model)){
            OfflineTtsConfig cfg=new OfflineTtsConfig();
            cfg.getModel().setNumThreads(2);
            OfflineTtsVitsModelConfig vits=cfg.getModel().getVits();
            vits.setModel(files.model.getAbsolutePath());vits.setTokens(files.tokens.getAbsolutePath());
            org.json.JSONObject inf=files.config.optJSONObject("inference");
            if(inf!=null){
                vits.setNoiseScale(scale(inf,"noise_scale",.667f));
                vits.setNoiseScaleW(scale(inf,"noise_w",.8f));
                vits.setLengthScale(scale(inf,"length_scale",1f));
            }
            if(files.pending&&!guard.exists()&&!guard.createNewFile())throw new IOException("Không thể đánh dấu thử giọng");
            OfflineTts candidate=new OfflineTts(null,cfg);
            try{
                if(candidate.sampleRate()!=model.info.sampleRate||candidate.numSpeakers()!=model.info.speakers)
                    throw new IOException("Sherpa TTS không khớp giọng Piper");
                if(files.pending){
                    String sample=voice.startsWith("vi")||model.info.language.startsWith("vi")?"Xin chào.":"Hello.";
                    GeneratedAudio probe=generate(candidate,model,voice,sample,0);
                    files.publish(probe.getSamples(),probe.getSampleRate(),model.info.sampleRate);
                    BridgeLog.add("Sherpa · đã chuyển và thử giọng "+model.label);
                }
                engine=candidate;loaded=model.id;phonemeVoice=voice;touch();
            }finally{if(engine!=candidate)candidate.release();}
        }catch(LinkageError e){throw new IOException("Lỗi JNI Sherpa TTS",e);}finally{guard.delete();}
        BridgeLog.add("Sherpa "+AsrRuntime.VERSION+" · Piper VITS · "+model.label);
    }
    private static float scale(org.json.JSONObject o,String key,float fallback){
        double n=o.optDouble(key,fallback);
        return n>=0&&n<=5&&(n>0||!"length_scale".equals(key))?(float)n:fallback;
    }
    void importLexicons(android.net.Uri uri)throws Exception{
        Future<?> task=WORK.submit(()->{
            File data=stageEspeak(context);
            try(InputStream in=context.getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Không đọc được gói từ điển");
                if(!VietTinyModels.ID.equals(loaded))release("đổi từ điển");PiperLexicons.install(in,data);
            }
            return null;
        });
        try{task.get();}catch(InterruptedException e){task.cancel(true);throw e;}
        catch(ExecutionException e){Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("Lỗi từ điển",cause);}
    }
    static boolean lexiconsInstalled(Context c){return PiperLexicons.complete(PiperNativePack.data(c));}
    public static byte[] wav(byte[] pcm,int rate)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream(44+pcm.length);
        out.write(new byte[]{'R','I','F','F'});le32(out,36+pcm.length);out.write(new byte[]{'W','A','V','E','f','m','t',' '});le32(out,16);
        le16(out,1);le16(out,1);le32(out,rate);le32(out,rate*2);le16(out,2);le16(out,16);out.write(new byte[]{'d','a','t','a'});le32(out,pcm.length);out.write(pcm);return out.toByteArray();
    }
    private static void le32(OutputStream out,int x)throws IOException{for(int i=0;i<4;i++)out.write(x>>>(i*8));}
    private static void le16(OutputStream out,int x)throws IOException{out.write(x);out.write(x>>>8);}
    private void release(String reason){
        OfflineTts old=engine;VietTinyText frontend=vietTinyText;String label=VietTinyModels.ID.equals(loaded)?"VietTiny · giải phóng model · ":"Piper · giải phóng model · ";engine=null;vietTinyText=null;loaded="";phonemeVoice="";
        try{if(old!=null){old.release();BridgeLog.add(label+reason);}}finally{if(frontend!=null)frontend.close();}
    }
    public void unload(){WORK.execute(()->{if(engine!=null&&!loaded.equals(requestedModel()))release("đổi bộ máy TTS");});}
    // Process-owned session survives normal service shutdown.
    private static File stageEspeak(Context c)throws IOException{
        if(PiperNativePack.available(c))return PiperNativePack.data(c);
        throw new IOException("Cần cài dữ liệu phát âm eSpeak");
    }
}
