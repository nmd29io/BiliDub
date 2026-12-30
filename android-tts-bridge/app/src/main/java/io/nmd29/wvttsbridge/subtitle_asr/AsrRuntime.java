package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.runtime.PiperCatalog;
import io.nmd29.wvttsbridge.runtime.PiperModels;

import android.content.Context;
import java.io.*;
import java.util.zip.*;

public final class AsrRuntime {
    public static final String VERSION="2.0.4";
    public static final String URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar";
    static final String AAR_SHA="0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087";
    public static final String SHA="98d8000a40d5593fe0d1d9f513d6ef383c10a912a000a2158fd0869058d981bd";
    public static final long AAR_SIZE=42076452, SIZE=26528000;
    public static File file(Context c){return new File(c.getFilesDir(),"asr-runtime-"+VERSION+"/libsherpa-onnx-jni.so");}
    public static boolean staticInstalled(Context c){return file(c).isFile()&&file(c).length()==SIZE;}
    public static boolean installed(Context c){return staticInstalled(c)||io.nmd29.wvttsbridge.runtime.TranslationRuntime.ready(c);}
    public static void install(Context c,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        File dst=file(c),dir=dst.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Không tạo được runtime ASR");
        if(dir.getUsableSpace()<AAR_SIZE+SIZE+8*1024*1024)throw new IOException("Không đủ bộ nhớ trống");
        File aar=File.createTempFile("sherpa-", ".aar",dir),tmp=File.createTempFile("sherpa-", ".so",dir);
        try{
            PiperCatalog.download(job,URL,aar,AAR_SIZE,progress);
            if(aar.length()!=AAR_SIZE||!AAR_SHA.equals(PiperModels.sha(aar)))throw new IOException("Runtime AAR sai SHA-256");
            job.check();
            try(ZipFile zip=new ZipFile(aar)){
                ZipEntry entry=zip.getEntry("jni/arm64-v8a/libsherpa-onnx-jni.so");
                if(entry==null||entry.getSize()!=SIZE)throw new IOException("Thiếu runtime ARM64");
                try(InputStream in=zip.getInputStream(entry);OutputStream out=new FileOutputStream(tmp)){
                    byte[] buf=new byte[65536];long total=0;int n;
                    while((n=in.read(buf))!=-1){job.check();total+=n;if(total>SIZE)throw new IOException("Runtime quá lớn");out.write(buf,0,n);}
                }
            }
            if(tmp.length()!=SIZE||!SHA.equals(PiperModels.sha(tmp)))throw new IOException("Runtime sai SHA-256");
            job.check();
            if(!tmp.setReadOnly())throw new IOException("Không khóa được runtime");
            java.nio.file.Files.move(tmp.toPath(),dst.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        }finally{aar.delete();tmp.delete();}
    }
}
