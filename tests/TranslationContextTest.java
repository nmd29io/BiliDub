package io.nmd29.wvttsbridge.narration;

import org.json.*;
import okhttp3.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class TranslationContextTest {
    static void check(boolean x,String m){if(!x)throw new AssertionError(m);}
    public static Settings config(String provider,String style,String model,boolean context)throws Exception{
        return new Settings(new JSONObject().put("translate",true).put("batch",8).put("model","Index-Translate-35B-A3B").put("prompt","Natural Vietnamese")
            .put("provider",provider).put("customName","My API").put("customUrl","https://example.com/v1").put("customModel",model).put("customBatch",12).put("style",style).put("context",context));
    }
    public static void main(String[] args)throws Exception{
        Settings cfg=config("custom","modern","x",true);
        check(cfg.batch==12&&cfg.selection()==Settings.CUSTOM,"custom config");
        check(Settings.endpoint("https://example.com/v1/").equals("https://example.com/v1/chat/completions"),"endpoint");
        check(Settings.endpoint("https://example.com/v1/chat/completions").endsWith("/chat/completions"),"full endpoint");
        try{Settings.endpoint("http://evil.example/v1");throw new AssertionError("cleartext remote");}catch(IllegalArgumentException expected){}
        try{Settings.endpoint("https://user:pass@host/v1");throw new AssertionError("URL credentials");}catch(IllegalArgumentException expected){}
        check(!cfg.cacheProfile().equals(config("custom","gaming","x",true).cacheProfile()),"style isolation");
        check(!cfg.cacheProfile().equals(config("custom","modern","y",true).cacheProfile()),"model isolation");
        check(config("index","modern","x",true).cacheProfile().equals(config("index","modern","y",true).cacheProfile()),"index not invalidated by separate custom model");
        String[] original={"你好","谢谢","再见"},translated={"Xin chào",null,null};
        CueContext ctx=CueContext.from("track","Video name",1,1,original,translated,false);
        check(ctx.previous.contains("Xin chào")&&ctx.following.contains("再见"),"context");
        AtomicInteger calls=new AtomicInteger();
        OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{
            calls.incrementAndGet();
            Request req=chain.request();check(req.url().toString().equals("https://example.com/v1/chat/completions"),"custom URL");
            check("Bearer test-secret".equals(req.header("Authorization")),"auth");
            okio.Buffer buf=new okio.Buffer();req.body().writeTo(buf);String payload=buf.readUtf8();
            check(payload.contains("Video name")&&payload.contains("Xin chào")&&payload.contains("modern Vietnamese")&&!payload.contains("test-secret"),"prompt context / secret");
            return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(ResponseBody.create(MediaType.parse("application/json"),"{\"choices\":[{\"message\":{\"content\":\"[0] Cảm ơn\"}}]}")).build();
        }).build();
        Softsub soft=new Softsub(cfg,client,"test-secret");JSONArray arr=new JSONArray().put("谢谢");
        check(soft.batch(arr,ctx,false).getString(0).equals("Cảm ơn"),"response");
        soft.batch(arr,ctx,false);check(calls.get()==1,"RAM hit");
        soft.batch(arr,ctx,true);check(calls.get()==2,"retry bypass");
        check(!CueContext.track("/a","zh",null,original,new double[]{0,1,2},new double[]{1,2,3}).equals(CueContext.track("/b","zh",null,original,new double[]{0,1,2},new double[]{1,2,3})),"track isolation");
        soft.stop();System.out.println("PASS custom API endpoint/auth/context, style cache isolation, retry bypass and track identity");
    }
}

