package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.runtime.PiperCatalog;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
public final class AsrModelsTest{
    static void check(boolean yes,String reason){if(!yes)throw new AssertionError(reason);}
    public static void main(String[] args)throws Exception{
        String raw=new String(Files.readAllBytes(Paths.get("project/android-tts-bridge/app/src/main/assets/asr-models.json")),java.nio.charset.StandardCharsets.UTF_8);
        List<AsrModels.Pack> packs=AsrModels.parse(raw);check(packs.size()==1,"only SenseVoice");
        AsrModels.Pack sense=packs.get(0);check(sense.parts.size()==2&&sense.languages.contains("Nhật")&&sense.languages.contains("Hàn")&&sense.languages.contains("Anh")&&sense.languages.contains("Trung"),"four languages");
        check(sense.size==239549735L&&sense.url(sense.parts.get(0)).contains(sense.revision),"size and pinned URL");
        try{AsrModels.parse(raw.replace("sensevoice-int8","../escape"));throw new AssertionError("unsafe ID accepted");}catch(IOException expected){}
        File root=Files.createTempDirectory("asr-model-test").toFile();
        try{
            byte[] bytes={97,98,99};String sha="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
            AsrModels.Part a=new AsrModels.Part("tokens.txt",3,sha),b=new AsrModels.Part("model.onnx",3,sha);
            AsrModels.Pack small=new AsrModels.Pack("test","Test","ZH","offline","test/repo","0123456789012345678901234567890123456789",Arrays.asList(a,b),6);
            File dir=new File(root,small.id);dir.mkdir();Files.write(new File(dir,a.name).toPath(),bytes);Files.write(new File(dir,b.name).toPath(),bytes);
            AsrModels.verify(new File(dir,a.name),a);check(!AsrModels.installed(root,small),"incomplete package");
            Files.write(new File(dir,".complete").toPath(),small.revision.getBytes("UTF-8"));check(AsrModels.installed(root,small),"complete package");
            Files.write(new File(dir,a.name).toPath(),new byte[]{1,2,3});
            try{AsrModels.verify(new File(dir,a.name),a);throw new AssertionError("wrong SHA accepted");}catch(IOException expected){}
            AsrModels.delete(root,small);check(!dir.exists(),"delete");
            PiperCatalog.Job j=new PiperCatalog.Job();j.cancel();try{AsrModels.install(root,small,j,null);throw new AssertionError("cancel ignored");}catch(IOException expected){}
            check(root.list().length==0,"no partial files");
        }finally{PiperModels.erase(root);}
        System.out.println("PASS ASR catalogue, language coverage, pins, hash, install marker, cancellation, delete and path limits");
    }
}
