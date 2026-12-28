package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.runtime.PiperCatalog;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.SherpaLoader;
import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Optional, conservative AudioSet gate on the existing Sherpa JNI runtime. */
final class AsrClassifier implements AutoCloseable {
    static final String URL="https://huggingface.co/k2-fsa/sherpa-onnx-ced-mini-audio-tagging-2024-04-19/resolve/main/model.int8.onnx";
    static final long SIZE=10451715;
    static final String SHA="ff29f39f9fbe637f72535160e9d006d61d872fdab0fce838672265b9b38cf946";
    static final String LABEL_SHA="cdd1049833c4b86127c2773ac0d14a2754b6a6d0d1798002ed5c66e699708429";
    static final String PROFILE="ced-mini-int8-gate-v1:"+SHA;
    private final AudioTagging model;
    private AsrClassifier(AudioTagging m){model=m;}
    static File file(Context c){return new File(AsrModels.root(c),"ced-mini-audioset-int8.onnx");}
    static boolean installed(Context c){File f=file(c);return f.isFile()&&f.length()==SIZE;}
    static void install(Context c,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        File dest=file(c),root=dest.getParentFile();
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Không tạo được thư mục ASR");
        File tmp=new File(root,"tmp-"+UUID.randomUUID());
        try{
            PiperCatalog.download(job,URL,tmp,SIZE,progress);
            if(tmp.length()!=SIZE||!SHA.equals(PiperModels.sha(tmp)))throw new IOException("CED sai SHA-256");
            job.check();Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{tmp.delete();}
    }
    static AsrClassifier open(Context c)throws Exception{
        if(!AsrRuntime.installed(c)||!installed(c)||!SHA.equals(PiperModels.sha(file(c))))throw new IOException("CED chưa cài hoặc sai SHA-256");
        File labels=new File(AsrModels.root(c),"ced-labels-v1.csv");
        if(!labels.isFile()||!LABEL_SHA.equals(PiperModels.sha(labels))){
            File tmp=new File(labels.getParentFile(),"tmp-"+UUID.randomUUID());
            try(InputStream in=c.getAssets().open("ced-audioset-labels.csv")){
                Files.copy(in,tmp.toPath(),StandardCopyOption.REPLACE_EXISTING);
                if(!LABEL_SHA.equals(PiperModels.sha(tmp)))throw new IOException("AudioSet labels sai SHA-256");
                Files.move(tmp.toPath(),labels.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            }finally{tmp.delete();}
        }
        if(Files.readAllLines(labels.toPath()).size()!=528)throw new IOException("AudioSet labels không đủ");
        SherpaLoader.prepare(AsrRuntime.file(c));
        AudioTaggingConfig cfg=new AudioTaggingConfig();
        cfg.getModel().setCed(file(c).getPath());cfg.getModel().setNumThreads(1);cfg.getModel().setProvider("cpu");
        cfg.setLabels(labels.getPath());cfg.setTopK(527);
        return new AsrClassifier(new AudioTagging(null,cfg));
    }
    boolean reject(float[] pcm)throws InterruptedException{
        if(pcm.length<24000)return false;
        // At most 3-second slices; retain a mixed segment when any slice may contain speech.
        int pieces=Math.max(1,(pcm.length+47999)/48000);
        for(int i=0;i<pieces;i++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            OfflineStream stream=model.createStream();
            try{
                float[] part=pieces==1?pcm:Arrays.copyOfRange(pcm,i*pcm.length/pieces,(i+1)*pcm.length/pieces);
                stream.acceptWaveform(part,16000);
                float speech=0,other=0;
                AudioEvent[] events=model.compute(stream,527);
                if(events==null||events.length!=527)return false;
                for(AudioEvent e:events){
                    int n=e.getIndex();float score=e.getProb();
                    if(!Float.isFinite(score))return false;
                    if(n>=0&&n<=15&&n!=6||n==68||n==70)speech=Math.max(speech,score);
                    if(n>=16&&n<=26||n>=37&&n<=39||n>=41&&n<=50)other=Math.max(other,score);
                }
                if(!VadWindow.nonSpeech(speech,other))return false;
            }finally{stream.release();}
        }
        return true;
    }
    public void close(){model.release();}
}
