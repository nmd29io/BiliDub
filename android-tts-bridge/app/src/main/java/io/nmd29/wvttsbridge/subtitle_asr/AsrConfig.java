package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.narration.TtsChoices;

import io.nmd29.wvttsbridge.runtime.HuggingFaceModels;
import android.content.Context;
import android.content.SharedPreferences;

public final class AsrConfig {
    static final String[] LANGUAGES={"auto","zh","en","ja","ko","yue","vi"};
    static final String[] LANGUAGE_LABELS={"Tự phát hiện","Tiếng Trung","Tiếng Anh","Tiếng Nhật","Tiếng Hàn","Tiếng Quảng Đông","Tiếng Việt"};
    public static final String MODEL="sensevoice-int8";
    public final String mode,model,language,url,apiModel;public final boolean vad;
    public AsrConfig(SharedPreferences p){
        vad=p.getBoolean("asrVad",true);mode=p.getString("asrMode","offline");model=HuggingFaceModels.isTiny(p.getString("asrModel",""))?p.getString("asrModel",""):MODEL;
        // Preserve the implicit language of older preferences as well as explicit selections.
        String previous=p.getString("asrModel","zipformer-zh-int8");
        language=p.getString("asrLanguage",defaultLanguage(previous,mode));url=p.getString("asrUrl","");apiModel=p.getString("asrApiModel","whisper-1");
    }
    public static AsrConfig read(Context c){
        SharedPreferences p=TtsChoices.prefs(c);AsrConfig config=new AsrConfig(p);
        if(!config.model.equals(p.getString("asrModel",""))||p.contains("asrClassifier")){
            SharedPreferences.Editor e=p.edit().putString("asrModel",config.model).remove("asrClassifier");
            if(!p.contains("asrLanguage"))e.putString("asrLanguage",config.language);
            e.apply();
        }
        return config;
    }
    private static String defaultLanguage(String model,String mode){return "api".equals(mode)||model.startsWith("sensevoice")||model.contains("-zh-en-")?"auto":model.contains("-ko-")?"ko":"zh";}
    public String languageLabel(){
        int i=java.util.Arrays.asList(LANGUAGES).indexOf(language);return i<0?language:LANGUAGE_LABELS[i];
    }
    public String summary(Context c){
        if("off".equals(mode))return "Tắt";
        if("api".equals(mode))return "API · "+languageLabel()+" · "+(url.isEmpty()?"Chưa cấu hình":apiModel);
        String label="Offline · "+languageLabel()+" · ";
        if(HuggingFaceModels.isTiny(model))return label+"TinyASR · "+(HuggingFaceModels.ready(c,model)&&HuggingFaceModels.tinyCompatible(model,language)?"Đã cài":"Cần model/runtime hoặc chọn ngôn ngữ phù hợp");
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
    public static boolean language(String s){return java.util.Arrays.asList(LANGUAGES).contains(s);}
    static boolean compatible(AsrModels.Pack p,String lang){
        return MODEL.equals(p.id)&&language(lang)&&!"vi".equals(lang);
    }
}
