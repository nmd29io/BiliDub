package io.nmd29.wvttsbridge.runtime;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
public final class PiperCatalogTest {
    static void check(boolean x,String why){if(!x)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        String root=Files.isDirectory(Paths.get("src/android-tts-bridge/app/src/main/assets"))?"src/android-tts-bridge/app/src/main/assets/":"project/android-tts-bridge/app/src/main/assets/";
        String hub=new String(Files.readAllBytes(Paths.get(root+"piperhub-vi.json")),java.nio.charset.StandardCharsets.UTF_8);
        List<PiperCatalog.Voice> h=PiperCatalog.parseHub(hub);
        check(h.size()>70,"snapshot count");
        List<PiperCatalog.Voice> n=PiperCatalog.parseNghi(new String(Files.readAllBytes(Paths.get(root+"nghitts-vi.json")),java.nio.charset.StandardCharsets.UTF_8));
        check(n.size()>=16&&n.get(0).model.equals("https://nghitts.app/api/model/Ban%20Mai.onnx"),"NghiTTS names and URL");
        check(n.get(0).sample.equals("https://nghitts.app/demo/ban_mai_demo.wav"),"Nghi sample URL");
        check(PiperCatalog.nghiSample("adam").isEmpty(),"No mismatched sample");
        check(PiperCatalog.hubSample("nmh19xx/mhtools-piper-voices","hoaimy.onnx").endsWith("nmh19xx--mhtools-piper-voices__hoaimy__sp0__0.wav"),"Hub sample naming");
        check(PiperCatalog.encodePath("Ban Mai/giọng.onnx").startsWith("Ban%20Mai/gi"),"URL path encoding");
        check(h.stream().anyMatch(v->v.model.contains("congchualong/piper-voices/resolve/main/doanhdoanh.onnx")),"Doanhdoanh");
        JSONArray mock=new JSONArray();JSONObject model=new JSONObject().put("name","Voice").put("lang","vi").put("usable",true).put("repo","test/model").put("onnx","x.onnx").put("json","x.json");
        mock.put(model).put(model).put(new JSONObject(model.toString()).put("piperPlus",true)).put(new JSONObject(model.toString()).put("onnx","../etc.onnx"));
        check(PiperCatalog.parseHub(mock.toString()).size()==1,"duplicate and unsupported/path filter");
        check(PiperModels.canonical(new JSONObject("{\"b\":[1,2],\"a\":{\"z\":1,\"c\":2}}")).equals(PiperModels.canonical(new JSONObject("{\"a\":{\"c\":2,\"z\":1},\"b\":[1,2]}"))),"config canonicalization");
        check(!PiperModels.canonical(new JSONObject("{\"a\":1}")).equals(PiperModels.canonical(new JSONObject("{\"a\":2}"))),"distinct config");
        File f=File.createTempFile("model",".onnx");try{Files.write(f.toPath(),new byte[]{97,98,99});check(PiperModels.sha(f).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),"SHA256");}finally{f.delete();}
        PiperCatalog.Job job=new PiperCatalog.Job();job.cancel();try{job.check();throw new AssertionError("cancel");}catch(IOException expected){}
        // Regression: closing the source catalogue after download starts must not cancel the download.
        PiperCatalog.JobSlot catalogue=new PiperCatalog.JobSlot(),downloader=new PiperCatalog.JobSlot();
        PiperCatalog.Job loading=catalogue.begin();check(catalogue.complete(loading),"catalogue complete");
        PiperCatalog.Job downloading=downloader.begin();catalogue.cancel();downloading.check();
        check(downloader.busy()&&!catalogue.busy(),"dismiss isolation");
        check(!downloader.complete(loading)&&downloader.busy(),"late callback isolation");
        check(downloader.complete(downloading),"download complete");
        System.out.println("Piper catalogue: "+h.size()+" Hub; dedup, encoding, config hashes, cancel and dialog ownership OK");
    }
}
