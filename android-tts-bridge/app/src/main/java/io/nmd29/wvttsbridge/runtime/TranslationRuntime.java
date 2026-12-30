package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import io.nmd29.wvttsbridge.SherpaLoader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.json.*;

/** One lazy resident decoder, no eager startup or concurrent native inference. */
public final class TranslationRuntime {
    private TranslationRuntime(){}
    private static volatile long handle;
    private static Map<String,Integer> vocab;
    private static String[] inverse;
    private static HachimiText convention;
    private static final ScheduledExecutorService IDLE=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"offline-mt-idle");t.setDaemon(true);return t;});
    private static ScheduledFuture<?> expiry;
    private static long epoch;
    public static boolean ready(Context c){return SharedOrtPack.installed(c)&&SharedOrtPack.cppAvailable(c)&&SherpaLoader.sharedAllowed();}
    public static String memoryStatus(){return handle==0?"Chưa nạp":"Hachimi2 · đã nạp";}
    @FunctionalInterface interface Verify {void run()throws Exception;}
    static synchronized String translate(Context c,File dir,String text,BooleanSupplier active,Verify verify)throws Exception{
        if(!active.getAsBoolean())throw new InterruptedIOException("Cancelled");
        if(expiry!=null)expiry.cancel(false);long token=++epoch;
        try{
            if(handle==0){
                verify.run();SherpaLoader.prepareShared(c);
                JSONObject v=read(dir,"vocab.json");Map<String,Integer> ids=new HashMap<>();String[] words=new String[11696];
                Iterator<String> keys=v.keys();while(keys.hasNext()){String word=keys.next();int id=v.getInt(word);if(id<0||id>=words.length||words[id]!=null)throw new IOException("Vocabulary không hợp lệ");words[id]=word;ids.put(word,id);}
                if(ids.size()!=words.length||!"</s>".equals(words[2])||!"<unk>".equals(words[3]))throw new IOException("Vocabulary không tương thích");
                HachimiText rules=new HachimiText(read(dir,"t2s_runtime_convention_v1.json"));
                long h=nativeOpen(dir.getAbsolutePath());if(h==0)throw new IOException("Không nạp được Hachimi2");
                handle=h;vocab=ids;inverse=words;convention=rules;
            }
            String converted=convention.convert(text.replaceAll("\\s+"," ").trim());
            byte[][] pieces=nativeEncode(handle,converted.getBytes(StandardCharsets.UTF_8));
            if(pieces.length>511)throw new IOException("Câu vượt 511 token, cần chia phụ đề");
            long[] input=new long[pieces.length+1];
            for(int i=0;i<pieces.length;i++)input[i]=vocab.getOrDefault(new String(pieces[i],StandardCharsets.UTF_8),3);
            input[input.length-1]=2;
            int[] output=nativeInfer(handle,input,active);
            if(!active.getAsBoolean())throw new InterruptedIOException("Cancelled");
            byte[][] decoded=new byte[output.length][];
            for(int i=0;i<output.length;i++){if(output[i]<0||output[i]>=inverse.length)throw new IOException("Token decoder không hợp lệ");decoded[i]=inverse[output[i]].getBytes(StandardCharsets.UTF_8);}
            return new String(nativeDecode(handle,decoded),StandardCharsets.UTF_8).trim().replaceAll("([“‘「『（(\\[]) +(?=\\p{L})","$1");
        }catch(LinkageError e){throw new IOException("JNI dịch không tương thích",e);}finally{expiry=IDLE.schedule(()->{synchronized(TranslationRuntime.class){if(token==epoch)unload();}},45,TimeUnit.SECONDS);}
    }
    public static synchronized void unload(){epoch++;if(expiry!=null){expiry.cancel(false);expiry=null;}if(handle!=0){nativeClose(handle);handle=0;}vocab=null;inverse=null;convention=null;}
    private static JSONObject read(File dir,String name)throws Exception{return new JSONObject(new String(Files.readAllBytes(new File(dir,name).toPath()),StandardCharsets.UTF_8));}
    // Native bridge links against the same dynamic ONNX Runtime as Sherpa; the APK ships neither.
    private static native long nativeOpen(String dir)throws IOException;
    private static native byte[][] nativeEncode(long handle,byte[] utf8)throws IOException;
    private static native int[] nativeInfer(long handle,long[] ids,BooleanSupplier active)throws IOException;
    private static native byte[] nativeDecode(long handle,byte[][] pieces)throws IOException;
    private static native void nativeClose(long handle);

}
