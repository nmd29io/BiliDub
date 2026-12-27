package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.history_storage.TitleRepository;
import okhttp3.*;
import org.json.*;
import java.util.concurrent.atomic.AtomicInteger;
final class FeedTitlesTest {
    static void check(boolean v,String name){if(!v)throw new AssertionError(name);}
    public static void main(String[] args)throws Exception{
        Settings cfg=TranslationContextTest.config("custom","modern","test",true);
        check(TitleRepository.needsTranslation("中文 title")&&!TitleRepository.needsTranslation("Video tiếng Việt"),"Han detection");
        check(!TitleRepository.key(cfg,"中文").equals(TitleRepository.key(TranslationContextTest.config("custom","modern","other",true),"中文")),"model isolation");
        AtomicInteger calls=new AtomicInteger();
        OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{
            calls.incrementAndGet();Request r=chain.request();
            okio.Buffer b=new okio.Buffer();r.body().writeTo(b);String body=b.readUtf8();
            check(body.contains("numbered video titles")&&!body.contains("dubbing")&&!body.contains("Previous dialogue")&&!body.contains("Bearer"),"title-only request");
            check("Bearer fixture".equals(r.header("Authorization"))&&r.header("Cookie")==null,"no Bilibili credentials");
            return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(ResponseBody.create(MediaType.parse("application/json"),"{\"choices\":[{\"message\":{\"content\":\"[1] Phim mới\\n[0] Trò chơi\"}}]}")).build();
        }).build();
        Softsub s=new Softsub(cfg,client,"fixture");
        JSONArray in=new JSONArray().put("游戏").put("新电影");
        JSONArray out=s.titles(in);
        check("Trò chơi".equals(out.getString(0))&&"Phim mới".equals(out.getString(1)),"ordered translation");
        s.titles(in);check(calls.get()==1,"title cache");
        s.stop();System.out.println("PASS title prompt, title cache, ordering, language eligibility and cookie isolation");
    }
}
