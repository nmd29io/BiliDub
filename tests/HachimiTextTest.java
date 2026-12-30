package io.nmd29.wvttsbridge.runtime;
import org.json.*;
public final class HachimiTextTest {
    static void eq(String actual,String expected){if(!expected.equals(actual))throw new AssertionError(actual+" != "+expected);}
    public static void main(String[] args)throws Exception{
        JSONObject config=new JSONObject()
            .put("protect",new JSONArray().put("乾"))
            .put("keep_in_simplified",new JSONArray().put("後"))
            .put("detection",new JSONObject().put("min_chars",2).put("share",0.2))
            .put("char_map",new JSONObject().put("乾","干").put("後","后").put("國","国").put("臺","台"))
            .put("phrases",new JSONObject().put("臺國","台湾").put("臺國後","台湾后").put("乾國","错误"));
        HachimiText conv=new HachimiText(config);
        eq(conv.convert("國乾後"),"国乾後"); // light: protects ambiguous characters and names
        eq(conv.convert("臺國後乾"),"台湾后乾"); // full: longest phrase
        eq(conv.convert("简体和English😀"),"简体和English😀");
        eq(conv.convert("乾國臺"),"乾国台"); // protected phrase never applies
        System.out.println("PASS Hachimi2 model-specific T2S normalization");
    }
}
