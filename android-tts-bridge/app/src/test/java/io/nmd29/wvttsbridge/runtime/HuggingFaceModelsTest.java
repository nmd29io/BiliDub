package io.nmd29.wvttsbridge.runtime;

import android.app.Application;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,manifest=Config.NONE,application=Application.class)
public class HuggingFaceModelsTest {
    private static final String SHA="533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59";
    private static final String REV="0123456789abcdef0123456789abcdef01234567";
    private JSONObject lfs(String path,long bytes,String hash)throws Exception{
        return new JSONObject().put("rfilename",path).put("size",bytes).put("lfs",new JSONObject().put("size",bytes).put("sha256",hash));
    }
    private JSONObject json(String id,String rev,JSONObject... files)throws Exception{
        JSONArray parts=new JSONArray();for(JSONObject file:files)parts.put(file);
        return new JSONObject().put("id",id).put("sha",rev).put("private",false).put("siblings",parts);
    }
    private void rejects(HuggingFacePolicy.Spec spec,JSONObject data)throws Exception{
        try{HuggingFaceModels.parse(spec,data);fail("Expected invalid manifest");}catch(java.io.IOException expected){}
    }
    @Test public void tinyRequiresOfficialRevisionAndDigest()throws Exception{
        HuggingFacePolicy.Spec spec=HuggingFacePolicy.tiny("zh");
        JSONObject model=lfs("models/zh.tzf.gz",37_200_000,SHA);
        JSONObject data=json(spec.repo,spec.revision,model,lfs("models/vi.tzf.gz",36_800_000,"0".repeat(64)));
        HuggingFaceModels.Pack pack=HuggingFaceModels.parse(spec,data);
        assertEquals(1,pack.parts.size());assertEquals("zh.tzf.gz",pack.parts.get(0).name());assertEquals(37_200_000,pack.bytes);
        rejects(spec,json(spec.repo,REV,model));
        rejects(spec,json(spec.repo,spec.revision,model,model));
        rejects(spec,json(spec.repo,spec.revision,lfs("models/zh.tzf.gz",37_200_000,"0".repeat(64))));
        rejects(spec,json("evil/other",spec.revision,model));
        rejects(spec,json(spec.repo,spec.revision,lfs("models/../zh.tzf.gz",37_200_000,SHA)));
    }
    @Test public void donglaoRequiresBothFilesAndRealHash()throws Exception{
        HuggingFacePolicy.Spec spec=HuggingFacePolicy.dong();
        JSONObject model=lfs("student-q8_0.gguf",62_000_000,"a".repeat(64));
        JSONObject phonemes=new JSONObject().put("rfilename","phonemes.json").put("size",100).put("blobId","b".repeat(40));
        HuggingFaceModels.Pack pack=HuggingFaceModels.parse(spec,json(spec.repo,REV,model,phonemes));
        assertEquals(62_000_100,pack.bytes);assertEquals(2,pack.parts.size());assertFalse(pack.parts.get(1).lfs);
        rejects(spec,json(spec.repo,REV,model));
        rejects(spec,json(spec.repo,REV,model,new JSONObject().put("rfilename","phonemes.json").put("size",100)));
        rejects(spec,json(spec.repo,REV,lfs("student-q8_0.gguf",HuggingFacePolicy.MAX_FILE+1,"a".repeat(64)),phonemes));
        rejects(spec,json(spec.repo,"main",model,phonemes));
    }
    @Test public void incompleteFolderNotInstalledAndOtherModelsUntouched()throws Exception{
        Application app=RuntimeEnvironment.getApplication();HuggingFacePolicy.Spec spec=HuggingFacePolicy.dong();
        File dir=HuggingFaceModels.directory(app,spec),sibling=new File(dir.getParentFile(),"viettiny-preserve");
        dir.mkdirs();sibling.mkdirs();Files.write(new File(dir,"student-q8_0.gguf").toPath(),"broken".getBytes(StandardCharsets.UTF_8));
        try{
            assertFalse(HuggingFaceModels.entry(app,spec).installed);
            assertFalse(HuggingFaceModels.entry(app,spec).selected);
            HuggingFaceModels.remove(app,spec);
            assertFalse(dir.exists());assertTrue(sibling.isDirectory());
        }finally{sibling.delete();}
    }
}
