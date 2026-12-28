package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.runtime.PiperCatalog;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.SherpaLoader;

import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Reuses the pinned, installed Sherpa JNI runtime; no new native library or MPV filter. */
final class AsrVad implements AutoCloseable {
    static final String URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx";
    static final long SIZE=643854;
    static final String SHA="9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6";
    static final String PROFILE="silero-v4-adaptive-v2:"+SHA;
    private final Vad vad;
    private AsrVad(Vad v){vad=v;}
    static File file(Context c){return new File(AsrModels.root(c),"silero-vad-v4.onnx");}
    static boolean installed(Context c){File f=file(c);return f.isFile()&&f.length()==SIZE;}
    static void install(Context c,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        File dest=file(c),root=dest.getParentFile();
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Không tạo được thư mục ASR");
        File tmp=new File(root,"tmp-"+UUID.randomUUID());
        try{
            PiperCatalog.download(job,URL,tmp,SIZE,progress);
            if(tmp.length()!=SIZE||!SHA.equals(PiperModels.sha(tmp)))throw new IOException("Model VAD sai SHA-256");
            job.check();Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{tmp.delete();}
    }
    static AsrVad open(Context c)throws Exception{
        if(!AsrRuntime.installed(c)||!installed(c))throw new IOException("Chưa cài runtime/model VAD");
        File model=file(c);
        if(!SHA.equals(PiperModels.sha(model)))throw new IOException("Model VAD sai SHA-256");
        SherpaLoader.prepare(AsrRuntime.file(c));
        VadModelConfig config=new VadModelConfig();config.setSampleRate(VadWindow.RATE);config.setNumThreads(1);config.setProvider("cpu");
        SileroVadModelConfig silero=config.getSileroVadModelConfig();silero.setModel(model.getPath());silero.setWindowSize(VadWindow.FRAME);
        // Favor speech recall over maximum filtering; a separate classifier is not implemented.
        silero.setThreshold(.40f);silero.setMinSpeechDuration(.128f);silero.setMinSilenceDuration(.35f);silero.setMaxSpeechDuration(8f);
        return new AsrVad(new Vad(null,config));
    }
    List<VadWindow> select(float[] pcm)throws InterruptedException{
        if(pcm.length<VadWindow.MIN_GATE)return Collections.singletonList(VadWindow.whole(pcm.length));
        vad.reset();List<long[]> spans=new ArrayList<>();int count=0;float[] frame=new float[VadWindow.FRAME];
        for(int i=0;i<pcm.length;i+=frame.length){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            int n=Math.min(frame.length,pcm.length-i);System.arraycopy(pcm,i,frame,0,n);if(n<frame.length)Arrays.fill(frame,n,frame.length,0);
            vad.acceptWaveform(frame);
        }
        vad.flush();
        while(!vad.empty()){
            if(++count>64)throw new IllegalArgumentException("Too many VAD segments");
            SpeechSegment s=vad.front();long a=s.getStart(),b=a+s.getSamples().length;vad.pop();
            if(a<0||b<=a||a>=pcm.length||b>(long)pcm.length+VadWindow.FRAME)throw new IllegalArgumentException("Invalid VAD offsets");
            spans.add(new long[]{a,b});
        }
        return VadWindow.segments(pcm.length,spans);
    }
    public void close(){vad.release();}
}
