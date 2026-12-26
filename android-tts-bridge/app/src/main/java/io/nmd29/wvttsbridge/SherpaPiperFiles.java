package io.nmd29.wvttsbridge;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Scratch files belong to the serial TTS worker. Never modify the Piper catalogue or the imported pair. */
final class SherpaPiperFiles implements AutoCloseable {
    final File model,tokens;
    final JSONObject config;
    SherpaPiperFiles(File cache,PiperModels.Model source)throws Exception{
        config=new JSONObject(PiperConfig.read(source.config));
        File dir=new File(cache,"sherpa-piper-stage");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Không tạo được thư mục chuyển model");
        model=new File(dir,"voice.onnx");tokens=new File(dir,"tokens.txt");
        close();
        if(dir.getUsableSpace()<source.model.length()+8L*1024*1024)throw new IOException("Thiếu bộ nhớ tạm để chuyển giọng Piper");
        Map<String,String> metadata=new LinkedHashMap<>();
        metadata.put("model_type","vits");metadata.put("comment","piper");
        metadata.put("sample_rate",String.valueOf(source.info.sampleRate));
        metadata.put("n_speakers",String.valueOf(source.info.speakers));
        metadata.put("language",source.info.language.isEmpty()?"und":source.info.language);
        metadata.put("voice",source.info.phonemeVoice);
        metadata.put("add_blank","0");
        try{
            writeTokens(config.getJSONObject("phoneme_id_map"),tokens);
            PiperOnnx.convert(source.model,model,metadata);
        }catch(Exception e){close();throw e;}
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
    public void close(){model.delete();tokens.delete();}
}
