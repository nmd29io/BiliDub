package io.nmd29.wvttsbridge.runtime;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Original Piper configuration. Sherpa metadata is generated only when loading. */
public final class PiperConfig {
    public final String name,language,phonemeVoice;
    final int sampleRate;public final int speakers;
    private PiperConfig(String name,String language,String phonemeVoice,int sampleRate,int speakers){
        this.name=name;this.language=language;this.phonemeVoice=phonemeVoice;this.sampleRate=sampleRate;this.speakers=speakers;
    }
    static final int MAX_CONFIG=2*1024*1024;
    public static PiperConfig parse(String text,String fallback)throws Exception{
        JSONObject j=new JSONObject(text);
        JSONObject audio=j.getJSONObject("audio");
        int rate=audio.getInt("sample_rate");
        if(rate<8000||rate>96000)throw new IOException("Sample rate không hợp lệ");
        String type=j.optString("phoneme_type","espeak");
        if(!"espeak".equals(type)&&!"text".equals(type))throw new IOException("Chỉ hỗ trợ Piper chuẩn (espeak / text)");
        JSONObject e=j.optJSONObject("espeak");
        String lang=e==null?"":e.optString("voice","");
        String phonemeVoice="espeak".equals(type)?lang:"";
        if("espeak".equals(type)&&lang.isEmpty())throw new IOException("Thiếu espeak.voice");
        JSONObject language=j.optJSONObject("language");
        if(language!=null&&!language.optString("code").isEmpty())lang=language.optString("code");
        JSONObject map=j.getJSONObject("phoneme_id_map");
        int symbols=j.getInt("num_symbols");
        if(symbols<1||symbols>100000||map.length()<3)throw new IOException("Bảng âm vị không hợp lệ");
        for(java.util.Iterator<String> keys=map.keys();keys.hasNext();){
            JSONArray ids=map.getJSONArray(keys.next());
            if(ids.length()==0)throw new IOException("ID âm vị trống");
            for(int i=0;i<ids.length();i++){int id=ids.getInt(i);if(id<0||id>=symbols)throw new IOException("ID âm vị ngoài phạm vi");}
        }
        int n=j.optInt("num_speakers",1);
        if(n<1||n>10000)throw new IOException("Số giọng không hợp lệ");
        String name=j.optString("dataset",fallback).trim();if(name.isEmpty())name=fallback;
        return new PiperConfig(name,lang,phonemeVoice,rate,n);
    }
    public static String read(File f)throws IOException{
        try(InputStream in=new FileInputStream(f)){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
            while((n=in.read(b))!=-1){if(out.size()+n>MAX_CONFIG)throw new IOException("JSON quá lớn");out.write(b,0,n);}
            String s=new String(out.toByteArray(),StandardCharsets.UTF_8);return s.startsWith("\ufeff")?s.substring(1):s;
        }
    }
}
