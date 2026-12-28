package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.narration.TtsChoices;

import android.content.Context;
import android.content.SharedPreferences;

public final class AsrConfig {
    static final String[] LANGUAGES={"auto","zh","en","ja","ko","yue","vi"};
    static final String[] LANGUAGE_LABELS={"Tự phát hiện","Tiếng Trung","Tiếng Anh","Tiếng Nhật","Tiếng Hàn","Tiếng Quảng Đông","Tiếng Việt"};
    public final String mode,model,language,url,apiModel;public final boolean vad,classifier;
    public AsrConfig(SharedPreferences p,String defaultModel){
        vad=p.getBoolean("asrVad",true);classifier=p.getBoolean("asrClassifier",false);mode=p.getString("asrMode","offline");model=p.getString("asrModel",defaultModel);
        language=p.getString("asrLanguage",defaultLanguage(model,mode));url=p.getString("asrUrl","");apiModel=p.getString("asrApiModel","whisper-1");
    }
    public static AsrConfig read(Context c){
        SharedPreferences p=TtsChoices.prefs(c);String lang=p.getString("asrLanguage",defaultLanguage(p.getString("asrModel","zipformer-zh-int8"),p.getString("asrMode","offline")));
        String fallback="ko".equals(lang)?"zipformer-ko-int8":"en".equals(lang)?"zipformer-zh-en-int8":"zh".equals(lang)?"zipformer-zh-int8":"sensevoice-int8";
        if(!p.contains("asrModel"))try{
            String other=null;for(AsrModels.Pack pack:AsrModels.list(c))if(compatible(pack,lang)&&AsrModels.installed(AsrModels.root(c),pack)){
                if(pack.id.equals(fallback)){other=fallback;break;}if(other==null)other=pack.id;
            }if(other!=null)fallback=other;
        }catch(Exception ignored){}
        return new AsrConfig(p,fallback);
    }
    private static String defaultLanguage(String model,String mode){return "api".equals(mode)||model.startsWith("sensevoice")||model.contains("-zh-en-")?"auto":model.contains("-ko-")?"ko":"zh";}
    String languageLabel(){
        int i=java.util.Arrays.asList(LANGUAGES).indexOf(language);return i<0?language:LANGUAGE_LABELS[i];
    }
    public String summary(Context c){
        if("off".equals(mode))return "Tắt";
        if("api".equals(mode))return "API · "+languageLabel()+" · "+(url.isEmpty()?"Chưa cấu hình":apiModel);
        String label="Offline · "+languageLabel()+" · ";
        if(!AsrRuntime.installed(c))return label+"Chưa cài runtime";
        try{for(AsrModels.Pack p:AsrModels.list(c))if(p.id.equals(model)){
            if(!compatible(p,language))return label+"Model không tương thích";
            return label+(AsrModels.installed(AsrModels.root(c),p)?p.name+" · Đã cài":"Chưa tải model");
        }}catch(Exception ignored){return label+"Lỗi danh mục model";}
        return label+"Chưa chọn model";
    }
    public static String endpoint(String url){
        String raw=url.trim();while(raw.endsWith("/"))raw=raw.substring(0,raw.length()-1);
        if(raw.endsWith("/audio/transcriptions"))raw=raw.substring(0,raw.length()-"/audio/transcriptions".length());
        String chat=Settings.endpoint(raw);return chat.substring(0,chat.length()-"/chat/completions".length())+"/audio/transcriptions";
    }
    static String detected(String value){
        String v=value==null?"":value.trim().toLowerCase(java.util.Locale.ROOT).replace("<|","").replace("|>","");
        switch(v){case "chinese":case "cmn":return "zh";case "english":case "eng":return "en";case "japanese":case "jpn":return "ja";case "korean":case "kor":return "ko";case "cantonese":return "yue";case "vietnamese":case "vie":return "vi";default:return language(v)?v:"auto";}
    }
    static String bilingual(String text){return text.codePoints().anyMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN)?"zh":text.codePoints().anyMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.LATIN)?"en":"auto";}
    public static boolean language(String s){return java.util.Arrays.asList(LANGUAGES).contains(s);}
    static boolean compatible(AsrModels.Pack p,String lang){
        if(p.id.startsWith("sensevoice"))return !"vi".equals(lang);
        if(p.id.contains("-zh-en-"))return "auto".equals(lang)||"zh".equals(lang)||"en".equals(lang);
        return p.id.contains("-zh-")?"zh".equals(lang):p.id.contains("-ko-")&&"ko".equals(lang);
    }
}
