package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.runtime.PiperOnnx;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public class VoiceCommitTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    interface Attempt {void run()throws Exception;}
    static void reject(Attempt work)throws Exception{
        try{work.run();throw new AssertionError("Unexpected publication");}catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("voice-commit");
        try{
            File voice=dir.resolve("voice.onnx").toFile(),stage=dir.resolve(".voice-vits.tmp").toFile();
            byte[] raw={8,8,58,2,8,1};
            Files.write(voice.toPath(),raw);
            Map<String,String> fields=Collections.singletonMap("comment","piper");
            check(!PiperOnnx.ready(voice));
            PiperOnnx.stage(voice,stage,fields);
            check(!PiperOnnx.ready(voice)&&PiperOnnx.ready(stage));
            float[] pcm=new float[1600];
            reject(()->VoiceCommit.publish(stage,voice,pcm,16000,16000));
            pcm[0]=Float.NaN;
            reject(()->VoiceCommit.publish(stage,voice,pcm,16000,16000));
            pcm[0]=.1f;
            reject(()->VoiceCommit.publish(stage,voice,pcm,8000,16000));
            Thread.currentThread().interrupt();
            try{reject(()->VoiceCommit.publish(stage,voice,pcm,16000,16000));}finally{Thread.interrupted();}
            check(Arrays.equals(Files.readAllBytes(voice.toPath()),raw));
            VoiceCommit.publish(stage,voice,pcm,16000,16000);
            check(PiperOnnx.ready(voice)&&!stage.exists());
            reject(()->PiperOnnx.stage(voice,stage,fields));
            check(!stage.exists());
            Path lib=Files.createDirectories(dir.resolve("lib/arm64-v8a"));
            Files.createFile(lib.resolve("libpiper_jni.so"));Files.createFile(lib.resolve("libonnxruntime.so"));
            Path unrelated=Files.createFile(lib.resolve("other.so"));
            Path dictionary=Files.createFile(Files.createDirectories(dir.resolve("assets/espeak-ng-data")).resolve("vi_dict"));
            VoiceCommit.removeLegacy(dir.toFile());VoiceCommit.removeLegacy(dir.toFile());
            check(!Files.exists(lib.resolve("libpiper_jni.so"))&&!Files.exists(lib.resolve("libonnxruntime.so")));
            check(Files.exists(unrelated)&&Files.exists(dictionary)&&PiperOnnx.ready(voice));
            System.out.println("PASS one-time atomic conversion, cancellation, silent/invalid audio rejection and scoped cleanup");
        }finally{
            try(java.util.stream.Stream<Path> paths=Files.walk(dir)){
                paths.sorted(Comparator.reverseOrder()).forEach(p->p.toFile().delete());
            }
        }
    }
}
