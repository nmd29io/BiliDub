package io.nmd29.wvttsbridge.shell;

import org.json.*;
import java.util.*;

/** Data-only companion to the existing Dynamic UI profile. */
final class AppearanceProfile {
    static final String ORIGINAL="original";
    static final String[] BADGE_PROGRESS={"ring","pie"};
    static final String[] BADGE_SHAPES={"round","square"};
    static final String[] BADGE_PROGRESS_LABELS={"Vòng","Pie (phủ nền)"};
    static final String[] BADGE_SHAPE_LABELS={"Tròn","Vuông bo góc"};
    static final String[] ICONS={"play","pause","translate","captions","volume","fullscreen","collapse","transcript","down","close","settings","search","link","share","text_edit","series","sync","asr","refresh","audio_only","favorite","bookmark","user_add","user_check","up","comments","thumb_up","playback_speed","video_quality","pinyin","tts","pip","previous","next","back","explore","following","history","account","captions_off","asr_off","volume_off","tts_off","translate_off","pinyin_off","audio_only_off","storage","runtime","appearance","diagnostics","about","theme","icon_pack","motion","preset","import","export","chevron","dictionary","reset","typography","save"};
    static final Set<String> IDS=new HashSet<>(Arrays.asList(ICONS));
    static final Set<String> COLORS=new HashSet<>(Arrays.asList("primary","secondary","tertiary","background","surface","text","muted","outline","inactive","loading","error","onPrimary"));
    static final String DEFAULT="{\"pack\":\"original\",\"palette\":{},\"lightPalette\":null,\"darkPalette\":null,\"amoledPalette\":null,\"overrides\":{},\"text\":{},\"iconDp\":24,\"strokeScale\":1,\"slashDp\":2.5,\"badgeProgress\":\"pie\",\"badgeShape\":\"round\",\"loadingStyle\":\"ring\",\"loadingMs\":1000,\"loadingDp\":1.9,\"fadeMs\":150,\"cornerDp\":16,\"textSp\":13}";
    final JSONObject json,palette,overrides,text;
    final String pack,loadingStyle,badgeProgress,badgeShape;final int iconDp,loadingMs,fadeMs,cornerDp,textSp;final float strokeScale,slashDp,loadingDp;
    AppearanceProfile(String raw)throws JSONException{
        if(raw==null||raw.length()>24000)throw new IllegalArgumentException("Cấu hình quá lớn");
        JSONObject defaults=new JSONObject(DEFAULT),in=new JSONObject(raw);for(Iterator<String> it=in.keys();it.hasNext();){String k=it.next();if(!defaults.has(k))throw new IllegalArgumentException("Thuộc tính lạ: "+k);defaults.put(k,in.get(k));}
        json=defaults;pack=id(json.getString("pack"));palette=json.getJSONObject("palette");overrides=json.getJSONObject("overrides");text=json.getJSONObject("text");
        validatePalette(palette);
        for(String key:new String[]{"lightPalette","darkPalette","amoledPalette"})if(!json.isNull(key))validatePalette(json.getJSONObject(key));
        for(Iterator<String> it=overrides.keys();it.hasNext();){String k=it.next();if(!IDS.contains(k))throw new IllegalArgumentException("Icon ID: "+k);id(overrides.getString(k));}
        for(Iterator<String> it=text.keys();it.hasNext();){String k=it.next();if(!Arrays.asList("playback_speed","video_quality","pinyin").contains(k)||!Arrays.asList("text","icon","both").contains(text.getString(k)))throw new IllegalArgumentException("Kiểu chữ: "+k);}
        iconDp=(int)range("iconDp",16,32,true);strokeScale=(float)range("strokeScale",.5,2,false);slashDp=(float)range("slashDp",1,4,false);
        // Retired modes are presentation-only. Migrate legacy presets without resetting other settings.
        String oldBadge=json.getString("badgeProgress");
        if("percent".equals(oldBadge)||"icon".equals(oldBadge))json.put("badgeProgress","pie");
        badgeProgress=json.getString("badgeProgress");if(!Arrays.asList(BADGE_PROGRESS).contains(badgeProgress))throw new IllegalArgumentException("badgeProgress");
        badgeShape=json.getString("badgeShape");if(!Arrays.asList(BADGE_SHAPES).contains(badgeShape))throw new IllegalArgumentException("badgeShape");
        loadingStyle=json.getString("loadingStyle");if(!Arrays.asList("ring","pulse","blink","none").contains(loadingStyle))throw new IllegalArgumentException("loadingStyle");
        loadingMs=(int)range("loadingMs",400,3000,true);loadingDp=(float)range("loadingDp",1,4,false);fadeMs=(int)range("fadeMs",0,500,true);cornerDp=(int)range("cornerDp",0,32,true);textSp=(int)range("textSp",11,18,true);
    }
    private static void validatePalette(JSONObject colors)throws JSONException{
        for(Iterator<String> it=colors.keys();it.hasNext();){String k=it.next();if(!COLORS.contains(k)||!colors.getString(k).matches("#[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Màu không hợp lệ: "+k);}
    }
    static String paletteKey(boolean dark,boolean amoled){return amoled?"amoledPalette":dark?"darkPalette":"lightPalette";}
    JSONObject paletteFor(boolean dark,boolean amoled){
        JSONObject exact=json.optJSONObject(paletteKey(dark,amoled));if(exact!=null)return exact;
        if(amoled)return new JSONObject();
        String bg=palette.optString("background",palette.optString("surface",""));
        String text=palette.optString("text","");
        if(!bg.isEmpty()&&isDark(bg)!=dark||bg.isEmpty()&&!text.isEmpty()&&isDark(text)==dark)return new JSONObject();
        return palette;
    }
    private static boolean isDark(String hex){
        int n=Integer.parseInt(hex.substring(1),16);return ((n>>16)&255)*299+((n>>8)&255)*587+(n&255)*114<128000;
    }
    static String id(String value){if(!value.matches("[a-z0-9][a-z0-9_-]{0,39}"))throw new IllegalArgumentException("ID không hợp lệ");return value;}
    private double range(String key,double min,double max,boolean integer)throws JSONException{Object v=json.get(key);if(!(v instanceof Number))throw new IllegalArgumentException(key);double n=((Number)v).doubleValue();if(!Double.isFinite(n)||n<min||n>max||integer&&n!=Math.floor(n))throw new IllegalArgumentException(key);return n;}
    static AppearanceProfile defaults(){try{return new AppearanceProfile(DEFAULT);}catch(JSONException e){throw new AssertionError(e);}}
}
