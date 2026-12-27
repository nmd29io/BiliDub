package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.runtime.PiperOnnx;

import java.io.*;
import java.nio.file.*;

/** Same-directory atomic file publication. No delete-then-copy fallback. */
public final class VoiceCommit {
    public static void removeLegacy(File root)throws IOException{
        File lib=new File(root,"lib/arm64-v8a");
        if(!lib.isDirectory())return;
        if(!lib.getCanonicalFile().equals(new File(root.getCanonicalFile(),"lib/arm64-v8a")))throw new IOException("Unexpected library path");
        for(String name:new String[]{"libpiper_jni.so","libonnxruntime.so"}){
            File file=new File(lib,name);
            if(file.isFile())Files.deleteIfExists(file.toPath());
        }
        lib.delete();lib.getParentFile().delete();
    }
    public static void replace(File stage,File target)throws IOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        if(!stage.isFile()||!stage.getParentFile().equals(target.getParentFile()))throw new IOException("Sai vị trí model tạm");
        try(RandomAccessFile f=new RandomAccessFile(stage,"rw")){f.getFD().sync();}
        Files.move(stage.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    public static void publish(File stage,File original,float[] samples,int rate,int expected)throws IOException{
        if(!original.isFile()||!PiperOnnx.ready(stage)||samples==null||samples.length<expected/50||rate!=expected)
            throw new IOException("Không xác minh được model Sherpa");
        boolean sound=false;
        for(float value:samples){
            if(!Float.isFinite(value))throw new IOException("Mẫu âm thanh lỗi");
            if(Math.abs(value)>.0001f)sound=true;
        }
        if(!sound)throw new IOException("Model thử giọng không phát ra âm thanh");
        replace(stage,original);
    }
}
