package io.nmd29.wvttsbridge.narration;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;
import org.json.*;

public final class ApiModelsTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void fail(Call call,String expected)throws Exception{
        try{ApiModels.fetch(call);throw new AssertionError("Accepted invalid response");}
        catch(ApiModels.Failure e){check(e.getMessage().contains(expected),"Wrong failure: "+e.getMessage());}
    }
    private static OkHttpClient fixture(int code,String body,AtomicInteger calls){
        return ApiModels.client().newBuilder().addInterceptor(chain->{
            calls.incrementAndGet();
            check("GET".equals(chain.request().method())&&chain.request().body()==null,"Discovery must use GET only");
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("fixture")
                .body(ResponseBody.create(MediaType.parse("application/json"),body)).build();
        }).build();
    }
    public static void main(String[] args)throws Exception{
        String api="https://example.com/gateway/v1";
        for(String u:Arrays.asList(api,api+"/",api+"/chat/completions",api+"/chat/completions/"))
            check(Settings.modelsEndpoint(u).equals(api+"/models"),"Normalize "+u);
        check(Settings.modelsEndpoint("http://127.0.0.1:8080/v1").equals("http://127.0.0.1:8080/v1/models"),"Local API");
        for(String u:Arrays.asList("http://example.com/v1","https://u:p@example.com/v1","https://example.com/v1?key=secret","https://example.com/v1#x")){
            try{ApiModels.request(u,"");throw new AssertionError("Insecure endpoint");}catch(IllegalArgumentException expected){}
        }
        Request req=ApiModels.request(api+"/chat/completions","fixture-token");
        check(req.url().toString().equals(api+"/models")&&"Bearer fixture-token".equals(req.header("Authorization"))&&"application/json".equals(req.header("Accept")),"GET model auth");
        check(ApiModels.request(api,"").header("Authorization")==null,"No auth for keyless endpoint");
        try{ApiModels.request(api,"bad\r\nkey");throw new AssertionError("Invalid key");}catch(IllegalArgumentException expected){}
        AtomicInteger calls=new AtomicInteger();OkHttpClient ok=fixture(200,"{\"data\":[{\"id\":\"g/a\"},{\"id\":\"g/a\"},{\"id\":\"b\"},{\"id\":5},{\"id\":\"\"},{\"x\":\"ignored\"}]}",calls);
        check(!ok.followRedirects()&&!ok.followSslRedirects(),"No redirects with credentials");
        check(ApiModels.fetch(ok.newCall(req)).equals(Arrays.asList("g/a","b"))&&calls.get()==1,"Parse model IDs/deduplicate");
        fail(fixture(401,"secret",calls).newCall(req),"HTTP 401");
        fail(fixture(403,"secret",calls).newCall(req),"HTTP 403");
        fail(fixture(404,"secret",calls).newCall(req),"không hỗ trợ");
        fail(fixture(500,"secret",calls).newCall(req),"HTTP 500");
        fail(fixture(200,"{\"data\":[]}",calls).newCall(req),"không trả về model");
        fail(fixture(200,"<html>",calls).newCall(req),"không tương thích");
        fail(fixture(200,"x".repeat(ApiModels.MAX_BODY+1),calls).newCall(req),"quá lớn");
        Path dir=Files.createTempDirectory("index-profile");
        try{
            Settings fresh=Settings.load(dir.toFile());
            check(fresh.selection()==Settings.INDEX&&fresh.apiUrl().equals(Settings.INDEX_URL)&&fresh.apiModel().equals(Settings.INDEX_35B)&&fresh.batch==8,"Fresh preset");
            JSONObject old=new JSONObject().put("translate",true).put("batch",8).put("provider","index")
                .put("model",Settings.INDEX_9B).put("prompt","Natural Vietnamese").put("customName","Other")
                .put("customUrl",api).put("customModel","old-custom").put("customBatch",17).put("style","modern").put("context",false);
            Files.writeString(dir.resolve("settings.json"),old.toString());
            Settings legacy=Settings.load(dir.toFile());
            String oldHash=CueContext.hash("profile-v2","index","index",Settings.INDEX_9B,legacy.prompt,legacy.style,"",legacy.glossary,"false","8");
            check(legacy.apiModel().equals(Settings.INDEX_9B)&&legacy.cacheProfile().equals(oldHash)&&legacy.profileBatch(false)==17,"Legacy Index and custom config/cache preserved");
            Settings.configureApi(dir.toFile(),true,"Edited Index","https://edited.example/v1",Settings.INDEX_9B,8);
            Settings changed=Settings.load(dir.toFile());
            check(changed.apiUrl().equals("https://edited.example/v1")&&!changed.cacheProfile().equals(oldHash),"Edited endpoint cache isolation");
            Settings.configureApi(dir.toFile(),true,"Edited Index","https://edited.example/v1","new-index",12);
            Settings index=Settings.load(dir.toFile());
            check(index.batch==12&&index.apiModel().equals("new-index")&&index.customModel.equals("old-custom"),"Editable preset/model/batch");
            OkHttpClient chat=ApiModels.client().newBuilder().addInterceptor(chain->{
                Request r=chain.request();check(r.url().toString().equals("https://edited.example/v1/chat/completions"),"Edited preset chat URL");
                check("Bearer index-token".equals(r.header("Authorization")),"Edited preset auth");
                okio.Buffer b=new okio.Buffer();r.body().writeTo(b);
                check(new JSONObject(b.readUtf8()).getString("model").equals("new-index"),"Edited preset chat model");
                return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create(MediaType.parse("application/json"),"{\"choices\":[{\"message\":{\"content\":\"[0] Xin chào\"}}]}")).build();
            }).build();
            Softsub soft=new Softsub(index,chat,"index-token");
            check(soft.batch(new JSONArray().put("你好")).getString(0).equals("Xin chào"),"Preset uses compatible chat transport");soft.stop();
            Settings.select(dir.toFile(),Settings.CUSTOM);Settings custom=Settings.load(dir.toFile());
            check(custom.selection()==Settings.CUSTOM&&custom.apiModel().equals("old-custom")&&custom.batch==17,"Existing custom slot unaffected");
            Settings.select(dir.toFile(),Settings.OFF);check(!Settings.load(dir.toFile()).translate,"Off");
            Settings.select(dir.toFile(),Settings.STV);check(!Settings.load(dir.toFile()).isApi()&&Settings.load(dir.toFile()).batch==8,"STV unchanged");
            Settings.select(dir.toFile(),Settings.INDEX);Settings reopened=Settings.load(dir.toFile());
            check(reopened.apiModel().equals("new-index")&&reopened.batch==12&&reopened.context==false&&"modern".equals(reopened.style),"Preset survives switching");
            Settings.configureApi(dir.toFile(),true,"Index Translate",Settings.INDEX_URL,Settings.INDEX_9B,8);
            check(Settings.load(dir.toFile()).cacheProfile().equals(oldHash),"Restoring built-in config reuses legacy cache");
        }finally{Files.deleteIfExists(dir.resolve("settings.json"));Files.deleteIfExists(dir.resolve("settings.tmp"));Files.deleteIfExists(dir);}
        System.out.println("PASS model discovery GET/auth, response/error limits, editable Index migration and cache/profile isolation");
    }
}
