package io.nmd29.wvttsbridge.narration;
import java.util.*;
import org.json.*;
import okhttp3.*;
class StvFallbackTest {
 public static void main(String[] args)throws Exception{
  Settings cfg=new Settings(new JSONObject().put("translate",true).put("batch",8).put("provider","stv").put("model","Index-Translate-35B-A3B").put("prompt","test"));
  List<String> hosts=new ArrayList<>();
  OkHttpClient mock=new OkHttpClient.Builder().addInterceptor(chain->{
   Request req=chain.request();hosts.add(req.url().host());
   if(req.url().host().equals(Softsub.STV_PRIMARY))throw new java.net.UnknownHostException("fixture DNS");
   return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(ResponseBody.create(MediaType.parse("text/plain"),"[0] Xin chào\n")).build();
  }).build();
  Softsub stv=new Softsub(cfg,mock);
  try{
   if(!stv.first("zh",new JSONArray().put("你好")).equals("Xin chào"))throw new AssertionError();
   if(!hosts.equals(Arrays.asList(Softsub.STV_PRIMARY,Softsub.STV_BACKUP)))throw new AssertionError(hosts);
   stv.first("zh",new JSONArray().put("谢谢"));
   if(!hosts.equals(Arrays.asList(Softsub.STV_PRIMARY,Softsub.STV_BACKUP,Softsub.STV_BACKUP)))throw new AssertionError(hosts);
   if(!Softsub.stvRequest(Softsub.STV_BACKUP,"abc").url().isHttps())throw new AssertionError();
  }finally{stv.stop();}
  System.out.println("PASS STV DNS failure, verified alternate URL and sticky backup");
 }
}
