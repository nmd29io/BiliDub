package io.nmd29.wvttsbridge.subtitle_asr;

import android.content.Context;
import io.nmd29.wvttsbridge.runtime.HuggingFaceModels;
import io.nmd29.wvttsbridge.runtime.SpeechRuntimePack;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import org.json.*;

/** Owned by the existing serial ASR resident model; never loads Sherpa. */
final class TinyAsrRuntime implements AsrRecognizer {
    private long handle;
    private final String language;
    TinyAsrRuntime(Context c,AsrConfig cfg)throws Exception{
        language=cfg.language;
        File src=HuggingFaceModels.verifiedModel(c,cfg.model);
        SpeechRuntimePack pack=SpeechRuntimePack.TINYASR;
        pack.prepare(c);
        File tmp=File.createTempFile("tinyasr-",".tzf",c.getCacheDir());
        try{
            try(InputStream in=new GZIPInputStream(new FileInputStream(src));OutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[65536];long size=0;int n;
                while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();size+=n;if(size>256L*1024*1024)throw new IOException("Model TinyASR quá lớn");out.write(b,0,n);}
            }
            handle=nativeOpen(tmp.getPath(),pack.file(c,"silero_vad.onnx").getPath(),language);
            if(handle==0)throw new IOException("Không nạp được TinyASR");
        }finally{tmp.delete();}
    }
    public String detectedLanguage(){return language;}
    public String recognize(float[] pcm)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        byte[] bytes=nativeDecode(handle,pcm);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        JSONArray pieces=new JSONArray(new String(bytes,StandardCharsets.UTF_8));StringBuilder result=new StringBuilder();
        for(int i=0;i<pieces.length();i++){
            JSONArray words=pieces.getJSONArray(i);
            for(int k=0;k<words.length();k++){JSONObject token=words.getJSONObject(k);String word=token.getString("text");
                if(word.isEmpty())continue;
                if(result.length()>0&&!token.optBoolean("join")&&!language.equals("zh")&&!language.equals("yue")&&!language.equals("ja")&&!Character.isWhitespace(word.charAt(0)))result.append(' ');
                result.append(word);
            }
        }
        return result.toString().trim();
    }
    public void close(){if(handle!=0){nativeClose(handle);handle=0;}}
    private static native long nativeOpen(String path,String vad,String language)throws IOException;
    private static native byte[] nativeDecode(long handle,float[] pcm)throws IOException;
    private static native void nativeClose(long handle);
}
