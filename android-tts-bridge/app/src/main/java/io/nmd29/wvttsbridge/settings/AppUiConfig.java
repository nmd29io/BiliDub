package io.nmd29.wvttsbridge.settings;

import org.json.*;
import java.util.*;

/** Immutable, data-only registry for native UI surfaces. No code, URLs, or arbitrary actions. */
public final class AppUiConfig {
    public static final String KEY="appUiConfigV2";
    public static final String DEFAULT="{\"version\":2,\"surfaces\":{\"shell.header\":[\"title\",\"search\",\"settings\",\"link\"],\"shell.navigation\":[\"explore\",\"following\",\"personal\"],\"home.dashboard\":[\"profile\",\"settings\",\"library\",\"tools\"],\"home.tools\":[\"voice\",\"translation\",\"asr\"],\"home.settings\":[\"accounts\",\"player\",\"translation\",\"voice\",\"asr\",\"captions\",\"storage\",\"appearance\",\"studio\",\"diagnostics\",\"about\"],\"player.tabs\":[\"info\",\"comments\",\"transcript\",\"series\"],\"player.sheet\":[\"handle\",\"heading\"],\"explore.biliTabs\":[\"recommend\",\"popular\"],\"explore.xTabs\":[\"forYou\",\"following\"],\"explore.options\":[\"translate\",\"account\"],\"explore.search\":[\"back\",\"query\",\"search\"],\"library.tabs\":[\"history\",\"likes\",\"saved\"],\"history.toolbar\":[\"search\",\"layout\",\"menu\"],\"history.tabs\":[\"account\",\"device\"],\"account.bilibili\":[\"title\",\"status\",\"qr\",\"login\",\"cookie\",\"verify\",\"logout\",\"back\"],\"video.card\":[\"cover\",\"text\"],\"video.details\":[\"title\",\"metadata\",\"translation\"],\"web.header\":[\"source\",\"add\",\"manage\"],\"web.controls\":[\"status\",\"refresh\",\"layout\"],\"catalog.footer\":[\"refresh\",\"more\"],\"author.tabs\":[\"video\",\"following\",\"followers\"],\"comments.toolbar\":[\"status\",\"sort\",\"refresh\"],\"comments.body\":[\"toolbar\",\"translate\",\"list\"],\"player.info\":[\"title\",\"owner\",\"translation\",\"metadata\",\"social\"],\"player.transcriptHeader\":[\"search\",\"follow\",\"textRules\"],\"player.transcriptLayers\":[\"original\",\"translated\",\"pinyin\"],\"player.transcriptBody\":[\"header\",\"layers\",\"notice\",\"list\"],\"player.series\":[\"sort\",\"episodes\"],\"settings.bilibili\":[\"account\",\"quality\"],\"settings.x\":[\"account\",\"quality\"],\"settings.player\":[\"mode\",\"decoder\",\"mini\"],\"settings.background\":[\"autoPip\",\"backgroundAudio\"],\"settings.volume\":[\"video\",\"tts\",\"duck\"],\"settings.translation\":[\"translator\",\"style\",\"test\"],\"settings.voice\":[\"engine\",\"voice\",\"androidTts\",\"textRules\",\"preview\"],\"settings.sync\":[\"merge\",\"adaptive\"],\"settings.captions\":[\"enabled\",\"size\"],\"settings.storage\":[\"history\",\"runtime\",\"cache\",\"ram\"],\"settings.diagnostics\":[\"log\",\"deep\"],\"runtime.modules\":[\"mpv\",\"piper\",\"sherpa\"],\"runtime.actions\":[\"primary\",\"options\"],\"piper.header\":[\"title\",\"close\"],\"piper.sources\":[\"hub\",\"nghi\"],\"piper.import\":[\"model\",\"config\",\"import\",\"lexicon\"],\"piper.modelRow\":[\"label\",\"options\"],\"piper.sampleRow\":[\"label\",\"listen\",\"delete\"],\"asr.header\":[\"title\",\"close\"],\"asr.configuration\":[\"mode\",\"language\",\"summary\",\"runtime\",\"vad\",\"vadModel\",\"vadInfo\",\"message\"],\"asr.modelRow\":[\"info\",\"choose\",\"operation\"]},\"tokens\":{\"headerHeightDp\":56,\"headerCollapse\":true,\"headerSnapMs\":150,\"navLabels\":true,\"homePaddingDp\":16,\"homeCategoryRadiusDp\":16,\"homeCategoryMinDp\":66,\"homeRowMinDp\":52,\"transitionMs\":-1,\"tabHeightDp\":48,\"tabSwipe\":true,\"sheetRadiusDp\":24,\"sheetTitleSp\":18,\"sheetHandleDp\":36,\"sheetOpenMs\":220,\"sheetCloseMs\":180,\"sheetSnapMs\":220,\"sheetSwipeDp\":56,\"sheetBodyDrag\":true,\"cardCornerDp\":18,\"thumbCornerDp\":12,\"cardGapDp\":8,\"cardBottomGapDp\":10,\"cardTextScalePct\":100,\"cardMetadata\":true,\"cardSubtitleBadge\":true,\"feedPaddingDp\":12,\"accountPaddingDp\":20,\"accountButtonDp\":48,\"transcriptTextSp\":16,\"transcriptTimeSp\":12,\"transcriptRowPaddingDp\":12,\"managerPaddingDp\":16,\"managerButtonDp\":48}}";
    public static final String TOKEN_SPEC="{\"headerHeightDp\":[56,56,72],\"headerCollapse\":[true],\"headerSnapMs\":[150,0,500],\"navLabels\":[true],\"homePaddingDp\":[16,8,28],\"homeCategoryRadiusDp\":[16,8,32],\"homeCategoryMinDp\":[66,56,90],\"homeRowMinDp\":[52,48,84],\"transitionMs\":[-1,-1,500],\"tabHeightDp\":[48,40,64],\"tabSwipe\":[true],\"sheetRadiusDp\":[24,0,36],\"sheetTitleSp\":[18,14,24],\"sheetHandleDp\":[36,24,64],\"sheetOpenMs\":[220,0,500],\"sheetCloseMs\":[180,0,500],\"sheetSnapMs\":[220,0,500],\"sheetSwipeDp\":[56,40,100],\"sheetBodyDrag\":[true],\"cardCornerDp\":[18,0,32],\"thumbCornerDp\":[12,0,24],\"cardGapDp\":[8,0,24],\"cardBottomGapDp\":[10,0,24],\"cardTextScalePct\":[100,80,125],\"cardMetadata\":[true],\"cardSubtitleBadge\":[true],\"feedPaddingDp\":[12,0,24],\"accountPaddingDp\":[20,12,32],\"accountButtonDp\":[48,48,64],\"transcriptTextSp\":[16,14,24],\"transcriptTimeSp\":[12,10,16],\"transcriptRowPaddingDp\":[12,8,20],\"managerPaddingDp\":[16,8,28],\"managerButtonDp\":[48,48,64]}";
    private static final JSONObject TEMPLATE=object(DEFAULT),SPEC=object(TOKEN_SPEC);
    private static final AppUiConfig BASE=base();
    private final Map<String,List<String>> surfaces;
    private final Map<String,Object> tokens;
    public final String json;
    private static JSONObject object(String json){try{return new JSONObject(json);}catch(JSONException e){throw new ExceptionInInitializerError(e);}}
    private static AppUiConfig base(){try{return new AppUiConfig(TEMPLATE);}catch(JSONException e){throw new ExceptionInInitializerError(e);}}
    public static AppUiConfig defaults(){return BASE;}
    public static AppUiConfig read(PreferenceStore prefs){try{return parse(prefs.get(PreferenceStore.key(KEY,DEFAULT)));}catch(Exception e){return BASE;}}
    public static AppUiConfig parse(String raw)throws JSONException{
        if(raw==null||raw.length()>32000)throw new IllegalArgumentException("App UI config too large");
        return new AppUiConfig(new JSONObject(raw));
    }
    private AppUiConfig(JSONObject root)throws JSONException{
        keys(root,new HashSet<>(Arrays.asList("version","surfaces","tokens")),"config");
        integer(root.get("version"),2,2,"version");
        JSONObject s=root.getJSONObject("surfaces"), expected=TEMPLATE.getJSONObject("surfaces");
        keys(s,keySet(expected),"surfaces");
        Map<String,List<String>> orders=new LinkedHashMap<>();
        for(String name:keySet(expected)){
            List<String> known=strings(expected.getJSONArray(name)),actual=strings(s.getJSONArray(name));
            if(actual.size()!=known.size()||!new HashSet<>(actual).equals(new HashSet<>(known)))throw new IllegalArgumentException("Invalid or missing registered control: "+name);
            orders.put(name,Collections.unmodifiableList(actual));
        }
        JSONObject t=root.getJSONObject("tokens");keys(t,keySet(SPEC),"tokens");
        Map<String,Object> values=new LinkedHashMap<>();
        for(String name:keySet(SPEC)){
            JSONArray rule=SPEC.getJSONArray(name);Object value=t.get(name);
            if(rule.get(0) instanceof Boolean){if(!(value instanceof Boolean))throw new IllegalArgumentException("Expected boolean: "+name);values.put(name,value);}
            else values.put(name,integer(value,rule.getInt(1),rule.getInt(2),name));
        }
        surfaces=Collections.unmodifiableMap(orders);tokens=Collections.unmodifiableMap(values);json=root.toString(2);
    }
    private static Set<String> keySet(JSONObject root){Set<String> out=new LinkedHashSet<>();for(Iterator<String> i=root.keys();i.hasNext();)out.add(i.next());return out;}
    private static void keys(JSONObject actual,Set<String> expected,String name){if(!keySet(actual).equals(expected))throw new IllegalArgumentException("Unsupported or missing field: "+name);}
    private static List<String> strings(JSONArray a)throws JSONException{
        if(a.length()>64)throw new IllegalArgumentException("Too many nodes");
        List<String> list=new ArrayList<>();for(int i=0;i<a.length();i++){Object item=a.get(i);if(!(item instanceof String))throw new IllegalArgumentException("Invalid node ID");list.add((String)item);}return list;
    }
    private static int integer(Object v,int min,int max,String name){
        if(!(v instanceof Number)||((Number)v).doubleValue()!=((Number)v).intValue())throw new IllegalArgumentException("Expected integer: "+name);
        int n=((Number)v).intValue();if(n<min||n>max)throw new IllegalArgumentException("Out of range: "+name);return n;
    }
    public List<String> order(String surface){List<String> value=surfaces.get(surface);if(value==null)throw new IllegalArgumentException(surface);return value;}
    public int number(String token){return (Integer)tokens.get(token);}
    public boolean flag(String token){return (Boolean)tokens.get(token);}
}
