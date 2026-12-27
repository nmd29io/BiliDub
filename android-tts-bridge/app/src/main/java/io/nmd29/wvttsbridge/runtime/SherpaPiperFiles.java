package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.narration.VoiceCommit;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Owned by the serial TTS worker. A failed probe never replaces the installed voice. */
final class SherpaPiperFiles implements AutoCloseable {
    final File model,tokens;
    final JSONObject config;
    final boolean pending;
    private final File original,stage,tokenStage;
    SherpaPiperFiles(PiperModels.Model source)throws Exception{
        config=new JSONObject(PiperConfig.read(source.config));
        original=source.model;
        File dir=original.getParentFile();
        stage=new File(dir,".voice-vits.tmp.onnx");
        tokenStage=new File(dir,".tokens.tmp");
        tokens=new File(dir,"tokens.txt");
        close();
        pending=!PiperOnnx.ready(original);
        model=pending?stage:original;
        if(!pending&&tokens.length()>0)return;
        try{
            if(pending){
                if(dir.getUsableSpace()<original.length()+8L*1024*1024)
                    throw new IOException("Thiếu dung lượng chuyển model. Giữ nguyên giọng gốc.");
                // Keep PiperHub identity even on installations predating sha256.txt.
                PiperModels.hash(source);
            }
            writeTokens(config.getJSONObject("phoneme_id_map"),tokenStage);
            VoiceCommit.replace(tokenStage,tokens);
            if(!pending)return;
            Map<String,String> metadata=new LinkedHashMap<>();
            metadata.put("model_type","vits");metadata.put("comment","piper");
            metadata.put("sample_rate",String.valueOf(source.info.sampleRate));
            metadata.put("n_speakers",String.valueOf(source.info.speakers));
            metadata.put("language",source.info.language.isEmpty()?"und":source.info.language);
            metadata.put("voice",source.info.phonemeVoice);
            metadata.put("add_blank","0");
            PiperOnnx.stage(original,stage,metadata);
        }catch(Exception e){close();throw e;}
    }
    void publish(float[] samples,int rate,int expected)throws IOException{
        if(pending)VoiceCommit.publish(stage,original,samples,rate,expected);
    }
    static void writeTokens(JSONObject map,File file)throws Exception{
        if(!map.has("_")||!map.has("^")||!map.has("$"))throw new IOException("Thiếu ký hiệu Piper _ ^ $");
        try(Writer out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file),StandardCharsets.UTF_8))){
            for(Iterator<String> it=map.keys();it.hasNext();){
                String symbol=it.next();
                JSONArray ids=map.getJSONArray(symbol);
                if(ids.length()!=1||symbol.codePointCount(0,symbol.length())!=1||
                   Character.isSurrogate(symbol.charAt(0))&&symbol.length()==1||Character.isISOControl(symbol.codePointAt(0)))
                    throw new IOException("Bảng âm vị không tương thích Sherpa VITS");
                out.write(symbol+" "+ids.getInt(0)+"\n");
            }
        }
    }
    public void close(){stage.delete();tokenStage.delete();}
}
