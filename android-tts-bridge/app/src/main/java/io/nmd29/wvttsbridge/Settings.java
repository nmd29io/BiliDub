package io.nmd29.wvttsbridge;

import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

final class Settings {
    final String model, prompt, provider, customName, customUrl, customModel, style, stylePrompt, glossary;
    final boolean context;
    final boolean translate,stvDoh;
    final int batch;

    static synchronized Settings load(File dir) throws Exception {
        JSONObject j=read(dir);if("microsoft".equals(j.optString("engine"))||j.has("voice")){j.put("engine","android");j.remove("voice");write(dir,j);}return new Settings(j);
    }

    private static JSONObject read(File dir) throws Exception {
        File file=new File(dir,"settings.json");
        if(!file.exists()){
            JSONObject defaults=new JSONObject().put("engine","android")
                .put("translate",true).put("model","Index-Translate-35B-A3B")
                .put("prompt","Translate each Chinese subtitle into natural Vietnamese.").put("batch",8);
            Files.write(file.toPath(),defaults.toString(2).getBytes(StandardCharsets.UTF_8));
        }
        if(file.length()>32768)throw new IllegalArgumentException("Settings too large");
        return new JSONObject(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));
    }

    Settings(JSONObject j)throws Exception {
        String engine=j.optString("engine","android");
        if(!"microsoft".equals(engine)&&!"android".equals(engine))throw new IllegalArgumentException("Invalid engine");
        if(!(j.get("translate") instanceof Boolean)||!(j.get("batch") instanceof Integer))
            throw new IllegalArgumentException("Invalid translation settings");
        translate=j.getBoolean("translate");
        stvDoh=j.optBoolean("stvDoh",true);
        provider=j.optString("provider","index");
        if(!"index".equals(provider)&&!"stv".equals(provider)&&!"custom".equals(provider))throw new IllegalArgumentException("Invalid translation provider");
        customName=j.optString("customName","API tùy chỉnh").trim();
        customUrl=j.optString("customUrl","").trim();customModel=j.optString("customModel","").trim();
        style=j.optString("style","auto");stylePrompt=j.optString("stylePrompt","").trim();glossary=j.optString("glossary","").trim();context=j.optBoolean("context",true);
        if(java.util.Arrays.asList(STYLE_KEYS).indexOf(style)<0||stylePrompt.length()>2000||glossary.length()>2000||"custom".equals(style)&&stylePrompt.isEmpty())throw new IllegalArgumentException("Phong cách dịch không hợp lệ");
        batch="custom".equals(provider)?j.optInt("customBatch",8):j.getInt("batch");
        if("custom".equals(provider)){endpoint(customUrl);if(customModel.isEmpty()||customModel.length()>200||customName.isEmpty()||customName.length()>80)throw new IllegalArgumentException("Thiếu cấu hình API");}
        model=j.getString("model").trim();
        prompt=j.getString("prompt").trim();
        if(batch<1||batch>("custom".equals(provider)?32:8)||model.isEmpty()||model.length()>100||prompt.isEmpty()||prompt.length()>2000)
            throw new IllegalArgumentException("Invalid translation settings");
    }

    static final String[] TRANSLATORS={"Index 35B","Index 9B","Sáng Tác Việt","Tắt dịch","API tùy chỉnh"};
    static final String[] STYLE_KEYS={"auto","modern","historical","anime","gaming","literal","custom"};
    static final String[] STYLES={"Tự động theo ngữ cảnh","Hiện đại / tự nhiên","Cổ trang / tiên hiệp","Anime / hội thoại","Gaming / thuật ngữ game","Sát nghĩa","Prompt tùy chỉnh"};
    static synchronized void select(File dir,int choice)throws Exception{
        JSONObject j=read(dir);
        if(choice<0||choice>=TRANSLATORS.length)throw new IllegalArgumentException();
        j.put("translate",choice!=3);
        if(choice!=3)j.put("provider",choice==2?"stv":choice==4?"custom":"index");
        if(choice==0||choice==1)j.put("model",choice==0?"Index-Translate-35B-A3B":"Index-Translate-9B");
        new Settings(j);
        write(dir,j);
    }
    static synchronized void setStvDoh(File dir,boolean enabled)throws Exception{JSONObject j=read(dir);j.put("stvDoh",enabled);new Settings(j);write(dir,j);}
    private static void write(File dir,JSONObject j)throws Exception{
        File tmp=new File(dir,"settings.tmp");
        Files.write(tmp.toPath(),j.toString(2).getBytes(StandardCharsets.UTF_8));
        Files.move(tmp.toPath(),new File(dir,"settings.json").toPath(),
            java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
    int selection(){
        if(!translate)return 3;
        if("stv".equals(provider))return 2;
        if("custom".equals(provider))return 4;
        if("Index-Translate-9B".equals(model))return 1;
        return "Index-Translate-35B-A3B".equals(model)?0:-1;
    }
    String translationLabel(){if(translate&&"custom".equals(provider))return customName+" · "+customModel;int i=selection();return i>=0?TRANSLATORS[i]:model;}
    boolean same(Settings other){
        return other!=null&&translate==other.translate&&stvDoh==other.stvDoh&&batch==other.batch
            &&cacheProfile().equals(other.cacheProfile());
    }
    static String endpoint(String raw){
        okhttp3.HttpUrl url=okhttp3.HttpUrl.parse(raw.trim());
        if(url==null||!url.username().isEmpty()||!url.password().isEmpty()||url.query()!=null||url.fragment()!=null)throw new IllegalArgumentException("Base URL không hợp lệ");
        boolean local="localhost".equals(url.host())||"127.0.0.1".equals(url.host());
        if(!url.isHttps()&&!local)throw new IllegalArgumentException("Dùng HTTPS; HTTP chỉ hỗ trợ localhost");
        String normalized=url.toString();while(normalized.endsWith("/"))normalized=normalized.substring(0,normalized.length()-1);
        return normalized.endsWith("/chat/completions")?normalized:normalized+"/chat/completions";
    }
    static synchronized void configureCustom(File dir,String name,String url,String model,int batch)throws Exception{
        JSONObject j=read(dir);j.put("customName",name.trim()).put("customUrl",url.trim()).put("customModel",model.trim()).put("customBatch",batch).put("provider","custom").put("translate",true);
        new Settings(j);write(dir,j);
    }
    static synchronized void configureStyle(File dir,String key,String custom,String glossary,boolean context)throws Exception{
        JSONObject j=read(dir);j.put("style",key).put("stylePrompt",custom.trim()).put("glossary",glossary.trim()).put("context",context);new Settings(j);write(dir,j);
    }
    String cacheProfile(){
        if(!translate)return "untranslated";
        if("stv".equals(provider))return CueContext.hash("profile-v2","stv",String.valueOf(batch));
        return CueContext.hash("profile-v2",provider,"custom".equals(provider)?endpoint(customUrl):"index",
            "custom".equals(provider)?customModel:model,prompt,style,"custom".equals(style)?stylePrompt:"",glossary,Boolean.toString(context),String.valueOf(batch));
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
    String language(String source){
        if("vi".equals(source))return "vi-VN";
        if(!"zh".equals(source))throw new IllegalArgumentException("Expected vi or zh");
        if(translate)return "vi-VN";
        return "zh-CN";
    }
}
