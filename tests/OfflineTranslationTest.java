package io.nmd29.wvttsbridge.narration;

import org.json.*;
import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;

public final class OfflineTranslationTest {
    static void check(boolean result,String msg){if(!result)throw new AssertionError(msg);}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("offline-mt").toFile();
        try{
            Settings.select(dir,Settings.STV);
            Settings online=Settings.load(dir);String onlineCache=online.cacheProfile();
            Settings.selectOffline(dir,"hachimi2-30-qt-int8-v1");
            Settings offline=Settings.load(dir);
            check(offline.isOffline()&&!offline.isApi()&&offline.batch==1,"offline independent config");
            check(offline.translates("zh")&&!offline.translates("ja")&&!offline.translates("vi"),"zh only");
            check(!offline.cacheProfile().equals(onlineCache),"cache isolation");
            check(Settings.manual(dir).cacheProfile().equals(onlineCache),"existing title cache preserved");
            AtomicInteger calls=new AtomicInteger();
            Softsub s=new Softsub(offline,"",(id,text,active)->{
                check(id.equals(offline.offlineModel)&&active.getAsBoolean()&&text.equals("你好"),"raw cue, not numbered prompt");
                calls.incrementAndGet();return "Xin chào";
            });
            check(s.first("zh",new JSONArray().put("你好")).equals("Xin chào")&&calls.get()==1,"offline dispatch");
            check(s.first("ja",new JSONArray().put("日本語")).equals("日本語")&&calls.get()==1,"unsupported unchanged");
            try{s.titles(new JSONArray().put("你好"));throw new AssertionError("title leak");}catch(java.io.IOException expected){}
            s.stop();
            try{s.first("zh",new JSONArray().put("你好"));throw new AssertionError("stopped ran");}catch(java.io.IOException expected){}
            Softsub missing=new Softsub(offline,"");
            try{missing.first("zh",new JSONArray().put("你好"));throw new AssertionError("missing runtime fallback");}catch(java.io.IOException expected){}finally{missing.stop();}
            Settings.setTranslateEnabled(dir,false);check(!Settings.load(dir).translate,"off");
            Settings.setTranslateEnabled(dir,true);check(Settings.load(dir).cacheProfile().equals(offline.cacheProfile()),"restore selected offline model");
            Settings.selectOffline(dir,"future-model-revision-2");
            check(!Settings.load(dir).cacheProfile().equals(offline.cacheProfile()),"revision isolation");
            Settings.select(dir,Settings.STV);check(Settings.load(dir).cacheProfile().equals(onlineCache),"switch back preserves cache");
        }finally{for(File f:dir.listFiles())f.delete();dir.delete();}
        System.out.println("PASS offline model selection, language routing, independent cache and no network fallback");
    }
}
