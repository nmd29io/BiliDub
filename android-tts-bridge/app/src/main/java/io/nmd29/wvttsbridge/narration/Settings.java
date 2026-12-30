package io.nmd29.wvttsbridge.narration;

import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public final class Settings {
    static final String INDEX_URL="https://index-translate.bilibili.com/v1";
    static final String INDEX_35B="Index-Translate-35B-A3B", INDEX_9B="Index-Translate-9B";
    public static final int INDEX=0, STV=1, OFF=2, CUSTOM=3;
    public final String model, prompt, provider, customName, customUrl, customModel, indexName, indexUrl, indexModel, style, stylePrompt, glossary;
    final int indexBatch,customBatch;
    public final boolean context;
    public final boolean translate,stvDoh,apiDoh;
    public final String target, offlineModel;
    public final int batch;

    public static synchronized Settings load(File dir) throws Exception {
        JSONObject j=read(dir);if("microsoft".equals(j.optString("engine"))||j.has("voice")){j.put("engine","android");j.remove("voice");write(dir,j);}return new Settings(j);
    }

    public static final String[] TARGETS={"vi","en","zh","ja","ko"};
    public static final String[] TARGET_LABELS={"Tiếng Việt","English","中文","日本語","한국어"};
    public String targetLanguage(){return isApi()?target:"vi";}
    public boolean isOffline(){return !offlineModel.isEmpty();}
    public static synchronized Settings online(File dir,boolean manual)throws Exception{JSONObject j=read(dir);j.remove("offlineModel");if(manual)j.put("translate",true);return new Settings(j);}
    String targetName(){return new String[]{"Vietnamese","English","Chinese","Japanese","Korean"}[java.util.Arrays.asList(TARGETS).indexOf(targetLanguage())];}
    public static synchronized Settings manual(File dir)throws Exception{return online(dir,true);}
    public static synchronized void setTranslateEnabled(File dir,boolean enabled)throws Exception{JSONObject j=read(dir).put("translate",enabled);new Settings(j);write(dir,j);}
    public static synchronized void setTarget(File dir,String target)throws Exception{JSONObject j=read(dir).put("targetLanguage",target);new Settings(j);write(dir,j);}
    private static JSONObject read(File dir) throws Exception {
        File file=new File(dir,"settings.json");
        if(!file.exists()){
            JSONObject defaults=new JSONObject().put("engine","android")
                .put("translate",true).put("model",INDEX_35B)
                .put("prompt","Translate each Chinese subtitle into natural Vietnamese.").put("batch",8);
            Files.write(file.toPath(),defaults.toString(2).getBytes(StandardCharsets.UTF_8));
        }
        if(file.length()>32768)throw new IllegalArgumentException("Settings too large");
        return new JSONObject(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));
    }

    public Settings(JSONObject j)throws Exception {
        String engine=j.optString("engine","android");
        if(!"microsoft".equals(engine)&&!"android".equals(engine))throw new IllegalArgumentException("Invalid engine");
        if(!(j.get("translate") instanceof Boolean)||!(j.get("batch") instanceof Integer))
            throw new IllegalArgumentException("Invalid translation settings");
        translate=j.getBoolean("translate");
        target=j.optString("targetLanguage","vi");if(!java.util.Arrays.asList(TARGETS).contains(target))throw new IllegalArgumentException("Ngôn ngữ đích không hợp lệ");
        stvDoh=j.optBoolean("stvDoh",true);apiDoh=j.optBoolean("apiDoh",true);
        provider=j.optString("provider","index");
        offlineModel=j.optString("offlineModel","");
        if(!offlineModel.isEmpty()&&!offlineModel.matches("[a-z0-9-]{1,100}"))throw new IllegalArgumentException("Invalid offline model");
        if(!"index".equals(provider)&&!"stv".equals(provider)&&!"custom".equals(provider))throw new IllegalArgumentException("Invalid translation provider");
        customName=j.optString("customName","API tùy chỉnh").trim();
        customUrl=j.optString("customUrl","").trim();customModel=j.optString("customModel","").trim();
        // Legacy Index selections retain their model and batch; the user's custom API remains independent.
        model=j.getString("model").trim();
        indexName=j.optString("indexName","Index Translate").trim();
        indexUrl=j.optString("indexUrl",INDEX_URL).trim();
        indexModel=j.optString("indexModel",model).trim();
        indexBatch=j.optInt("indexBatch",j.getInt("batch"));
        customBatch=j.optInt("customBatch",8);
        style=j.optString("style","auto");stylePrompt=j.optString("stylePrompt","").trim();glossary=j.optString("glossary","").trim();context=j.optBoolean("context",true);
        if(java.util.Arrays.asList(STYLE_KEYS).indexOf(style)<0||stylePrompt.length()>2000||glossary.length()>2000||"custom".equals(style)&&stylePrompt.isEmpty())throw new IllegalArgumentException("Phong cách dịch không hợp lệ");
        batch=isOffline()?1:isApi()?profileBatch(isIndex()):j.getInt("batch");
        validateProfile(indexName,indexUrl,indexModel,indexBatch);
        if("custom".equals(provider))validateProfile(customName,customUrl,customModel,customBatch);
        prompt=j.getString("prompt").trim();
        if(batch<1||batch>(isApi()?32:8)||model.isEmpty()||model.length()>100||prompt.isEmpty()||prompt.length()>2000)
            throw new IllegalArgumentException("Invalid translation settings");
    }

    static final String[] TRANSLATORS={"Index Translate","Sáng Tác Việt","Tắt dịch","API tùy chỉnh"};
    String[] translators(){String[] names=TRANSLATORS.clone();names[INDEX]=indexName;names[CUSTOM]=customName.isEmpty()?TRANSLATORS[CUSTOM]:customName;return names;}
    boolean isIndex(){return "index".equals(provider);}
    public boolean isApi(){return !isOffline()&&(isIndex()||"custom".equals(provider));}
    String profileName(boolean preset){return preset?indexName:customName;}
    String profileUrl(boolean preset){return preset?indexUrl:customUrl;}
    String profileModel(boolean preset){return preset?indexModel:customModel;}
    int profileBatch(boolean preset){return preset?indexBatch:customBatch;}
    String apiUrl(){return profileUrl(isIndex());}
    public String apiModel(){return profileModel(isIndex());}
    static void validateProfile(String name,String url,String model,int batch){
        endpoint(url);
        if(name.isEmpty()||name.length()>80||!validModel(model)||batch<1||batch>32)throw new IllegalArgumentException("Kiểm tra tên, model và batch (1–32)");
    }
    public static boolean validModel(String id){
        if(id.isEmpty()||id.length()>200)return false;
        for(int i=0;i<id.length();i++)if(Character.isISOControl(id.charAt(i)))return false;
        return true;
    }
    static final String[] STYLE_KEYS={"auto","modern","historical","anime","gaming","literal","custom"};
    static final String[] STYLES={"Tự động theo ngữ cảnh","Hiện đại / tự nhiên","Cổ trang / tiên hiệp","Anime / hội thoại","Gaming / thuật ngữ game","Sát nghĩa","Prompt tùy chỉnh"};
    public static synchronized void select(File dir,int choice)throws Exception{
        JSONObject j=read(dir);
        if(choice<0||choice>=TRANSLATORS.length)throw new IllegalArgumentException();
        j.put("translate",choice!=OFF);
        if(choice!=OFF){j.remove("offlineModel");j.put("provider",choice==STV?"stv":choice==CUSTOM?"custom":"index");}
        new Settings(j);
        write(dir,j);
    }
    public static synchronized void selectOffline(File dir,String id)throws Exception{
        JSONObject j=read(dir).put("offlineModel",id).put("translate",true);new Settings(j);write(dir,j);
    }
    public static synchronized void setStvDoh(File dir,boolean enabled)throws Exception{JSONObject j=read(dir);j.put("stvDoh",enabled);new Settings(j);write(dir,j);}
    public static synchronized void setApiDoh(File dir,boolean enabled)throws Exception{JSONObject j=read(dir).put("apiDoh",enabled);new Settings(j);write(dir,j);}
    private static void write(File dir,JSONObject j)throws Exception{
        File tmp=new File(dir,"settings.tmp");
        Files.write(tmp.toPath(),j.toString(2).getBytes(StandardCharsets.UTF_8));
        Files.move(tmp.toPath(),new File(dir,"settings.json").toPath(),
            java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
    public int selection(){
        if(!translate)return OFF;
        if(isOffline())return -1;
        if("stv".equals(provider))return STV;
        return isIndex()?INDEX:CUSTOM;
    }
    public String translationLabel(){return translate&&isOffline()?("hachimi2-30-qt-int8-v1".equals(offlineModel)?"Hachimi2-30-QT INT8":offlineModel)+" · Offline":translate&&isApi()?profileName(isIndex())+" · "+apiModel():TRANSLATORS[selection()];}
    public boolean same(Settings other){
        return other!=null&&translate==other.translate&&stvDoh==other.stvDoh&&apiDoh==other.apiDoh&&batch==other.batch
            &&cacheProfile().equals(other.cacheProfile());
    }
    public static String endpoint(String raw){
        okhttp3.HttpUrl url=okhttp3.HttpUrl.parse(raw.trim());
        if(url==null||!url.username().isEmpty()||!url.password().isEmpty()||url.query()!=null||url.fragment()!=null)throw new IllegalArgumentException("Base URL không hợp lệ");
        boolean local="localhost".equals(url.host())||"127.0.0.1".equals(url.host());
        if(!url.isHttps()&&!local)throw new IllegalArgumentException("Dùng HTTPS; HTTP chỉ hỗ trợ localhost");
        String normalized=url.toString();while(normalized.endsWith("/"))normalized=normalized.substring(0,normalized.length()-1);
        return normalized.endsWith("/chat/completions")?normalized:normalized+"/chat/completions";
    }
    static String modelsEndpoint(String raw){
        String chat=endpoint(raw);
        return chat.substring(0,chat.length()-"/chat/completions".length())+"/models";
    }
    static synchronized void configureApi(File dir,boolean preset,String name,String url,String model,int batch)throws Exception{
        String prefix=preset?"index":"custom";
        JSONObject j=read(dir);j.remove("offlineModel");j.put(prefix+"Name",name.trim()).put(prefix+"Url",url.trim()).put(prefix+"Model",model.trim()).put(prefix+"Batch",batch).put("provider",prefix).put("translate",true);
        new Settings(j);write(dir,j);
    }
    static synchronized void configureCustom(File dir,String name,String url,String model,int batch)throws Exception{
        configureApi(dir,false,name,url,model,batch);
    }
    static synchronized void configureStyle(File dir,String key,String custom,String glossary,boolean context)throws Exception{
        JSONObject j=read(dir);j.put("style",key).put("stylePrompt",custom.trim()).put("glossary",glossary.trim()).put("context",context);new Settings(j);write(dir,j);
    }
    public String cacheProfile(){
        if(!translate)return "untranslated";
        if(isOffline())return CueContext.hash("offline-translation-v1",offlineModel,"zh","vi","greedy-1");
        if("stv".equals(provider))return CueContext.hash("profile-v2","stv",String.valueOf(batch));
        String normalized=endpoint(apiUrl());
        // Preserve the legacy default Index cache identity, but isolate any edited endpoint.
        String scope=isIndex()&&normalized.equals(endpoint(INDEX_URL))?"index":normalized;
        String base=CueContext.hash("profile-v2",provider,scope,
            apiModel(),prompt,style,"custom".equals(style)?stylePrompt:"",glossary,Boolean.toString(context),String.valueOf(batch));
        return "vi".equals(target)?base:CueContext.hash(base,"target",target);
    }
    String styleInstruction(){
        switch(style){
            case "modern":return "Use natural modern Vietnamese speech and appropriate contemporary pronouns.";
            case "historical":return "Use appropriate historical/xianxia Vietnamese vocabulary and address terms, unless context indicates otherwise.";
            case "anime":return "Use natural conversational Vietnamese for anime, preserve character relationships and names.";
            case "gaming":return "Preserve established game terms, names and player slang.";
            case "literal":return "Prioritize literal meaning while keeping Vietnamese understandable.";
            case "custom":return stylePrompt;
            default:return "Infer genre and relationships from context; keep Vietnamese pronouns, character names and terminology consistent.";
        }
    }
    public boolean translates(String source){return translate&&!targetLanguage().equals(source)&&("zh".equals(source)||isApi()&&source!=null&&!"none".equals(source)&&source.matches("[a-z]{2,8}"));}
    public String language(String source){
        if(translates(source))source=targetLanguage();
        if("auto".equals(source))source=targetLanguage();
        if("vi".equals(source))return "vi-VN";
        if("zh".equals(source))return "zh-CN";
        if("en".equals(source))return "en-US";
        if("ja".equals(source))return "ja-JP";
        if("ko".equals(source))return "ko-KR";
        if("yue".equals(source))return "yue-HK";
        // Bilibili may supply other valid language codes; do not reject their raw CC.
        if(source!=null&&!"none".equals(source)&&source.matches("[a-z]{2,8}"))return source;
        throw new IllegalArgumentException("Ngôn ngữ phụ đề không hỗ trợ");
    }
}
