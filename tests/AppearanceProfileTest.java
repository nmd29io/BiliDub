package io.nmd29.wvttsbridge.shell;

import org.json.JSONObject;

public final class AppearanceProfileTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static void reject(String json)throws Exception{
        try{new AppearanceProfile(json);throw new AssertionError("accepted "+json);}catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args)throws Exception{
        AppearanceProfile base=AppearanceProfile.defaults();check(base.pack.equals("original")&&base.iconDp==24&&base.slashDp==2.5&&base.loadingMs==1000);
        AppearanceProfile custom=new AppearanceProfile("{\"pack\":\"lucide\",\"palette\":{\"primary\":\"#82D7CA\"},\"overrides\":{\"captions\":\"original\"},\"text\":{\"pinyin\":\"both\"},\"loadingStyle\":\"pulse\"}");
        check(custom.pack.equals("lucide")&&custom.iconDp==24&&custom.overrides.getString("captions").equals("original")&&custom.text.getString("pinyin").equals("both"));
        check(new AppearanceProfile(custom.json.toString()).loadingStyle.equals("pulse"));
        check(new AppearanceProfile("{\"overrides\":{\"asr_off\":\"lucide\"}}").overrides.getString("asr_off").equals("lucide"));
        check(AppearanceProfile.IDS.containsAll(java.util.Arrays.asList("storage","runtime","appearance","diagnostics","about","theme","icon_pack","motion","dictionary","chevron","typography","save")));
        reject("{\"pack\":\"../outside\"}");reject("{\"palette\":{\"primary\":\"url(https://example.com)\"}}");reject("{\"overrides\":{\"bad\":\"lucide\"}}");reject("{\"loadingMs\":0}");reject("{\"iconDp\":100}");reject("{\"slashDp\":5}");reject("{\"text\":{\"pinyin\":\"script\"}}");reject("{\"code\":\"execute\"}");
        AppearanceProfile oldDark=new AppearanceProfile("{\"palette\":{\"surface\":\"#211122\",\"text\":\"#F7E6F0\"}}");
        check(oldDark.paletteFor(true,false).has("surface")&&!oldDark.paletteFor(false,false).has("surface"));
        AppearanceProfile separated=new AppearanceProfile("{\"lightPalette\":{\"primary\":\"#663399\"},\"darkPalette\":{\"primary\":\"#FF99BB\"},\"amoledPalette\":{\"background\":\"#000000\"}}");
        check(separated.paletteFor(false,false).getString("primary").equals("#663399")&&separated.paletteFor(true,false).getString("primary").equals("#FF99BB")&&separated.paletteFor(true,true).has("background"));
        System.out.println("PASS appearance profile validation and default migration");
    }
}
