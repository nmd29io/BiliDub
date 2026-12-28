package io.nmd29.wvttsbridge.narration;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import org.json.*;

/** Optional OpenAI-compatible model discovery. Never submits a completion or changes settings. */
final class ApiModels {
    static final int MAX_BODY=2*1024*1024,MAX_MODELS=5000;
    static final class Failure extends IOException {
        Failure(String message){super(message);}
    }
    static OkHttpClient client(){
        return new OkHttpClient.Builder().callTimeout(12,TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
    }
    static OkHttpClient client(String raw,boolean doh){
        OkHttpClient client=client();return doh?client.newBuilder().dns(new io.nmd29.wvttsbridge.infrastructure.StvDns(HttpUrl.parse(Settings.modelsEndpoint(raw)).host())).build():client;
    }
    static Request request(String raw,String key){
        Request.Builder r=new Request.Builder().url(Settings.modelsEndpoint(raw)).get().header("Accept","application/json");
        if(!key.isEmpty()){
            if(key.length()>4096||key.contains("\r")||key.contains("\n"))throw new IllegalArgumentException("API key không hợp lệ");
            try{r.header("Authorization","Bearer "+key);}
            catch(IllegalArgumentException e){throw new IllegalArgumentException("API key không hợp lệ");}
        }
        return r.build();
    }
    static List<String> fetch(Call call)throws IOException{
        try(Response response=call.execute()){
            int code=response.code();
            if(code==401||code==403)throw new Failure("API key không được chấp nhận (HTTP "+code+")");
            if(code==404||code==405||code==501)throw new Failure("API không hỗ trợ lấy model (HTTP "+code+")");
            if(!response.isSuccessful())throw new Failure("Không lấy được model (HTTP "+code+")");
            ResponseBody body=response.body();
            if(body==null||body.source().request(MAX_BODY+1L))throw new Failure("Phản hồi model quá lớn hoặc không hợp lệ");
            return parse(body.string());
        }catch(Failure e){throw e;}
        catch(IOException e){throw new Failure("Không kết nối được API hoặc hết thời gian chờ");}
    }
    static List<String> parse(String raw)throws Failure{
        try{
            JSONArray data=new JSONObject(raw).getJSONArray("data");
            if(data.length()>MAX_MODELS)throw new Failure("Danh sách model quá lớn");
            LinkedHashSet<String> ids=new LinkedHashSet<>();
            for(int i=0;i<data.length();i++){
                JSONObject item=data.optJSONObject(i);
                if(item==null)continue;
                Object value=item.opt("id");
                if(value instanceof String&&Settings.validModel((String)value)&&!((String)value).trim().isEmpty())ids.add(((String)value).trim());
            }
            if(ids.isEmpty())throw new Failure("API không trả về model nào");
            return new ArrayList<>(ids);
        }catch(JSONException e){throw new Failure("Phản hồi danh sách model không tương thích OpenAI");}
    }
}
