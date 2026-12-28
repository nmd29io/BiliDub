package io.nmd29.wvttsbridge.player_ui;

import org.json.*;
import java.util.*;

/** Versioned, bounded data only. No reflection, code, URLs, or arbitrary callbacks. */
final class PlayerUiConfig {
    private static Set<String> set(String... values){return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(values)));}
    static final String KEY="playerUiConfigV1";
    static final String[] MODES={"portrait","fullscreen","mini","floating"};
    static final Set<String> MAIN=set("minimize","settings","captions","play","time","space","quality","fullscreen","back10","forward10","speed","volume","pip","background","transcript","recovery","general","ttsMute","asrToggle","translateToggle","share","comments","related","series","author","subtitleApi","textRules");
    static final Set<String> MINI=set("play","close","expand","back10","forward10");
    static final Set<String> ACTIONS=set("minimize","settings","captions","play","quality","fullscreen","fullscreenMenu","back10","forward10","speed","volume","pip","background","transcript","recovery","general","ttsMute","asrToggle","translateToggle","share","close","expand","controls","comments","related","series","author","subtitleApi","textRules","ttsVoice","asrOptions","translationOptions","subtitleTracks");
    static final Set<String> CHAIN=set("captions","back10","forward10","ttsMute","controls");
    static final Set<String> CONDITIONS=set("always","ready","playing","paused","video","captions");
    static final Set<String> PROTECTED=set("settings","play","close","time","space","quality");
    static final String DEFAULT="{\"version\":1,\"profiles\":{\"portrait\":{\"left\":[\"minimize\",\"background\",\"ttsMute\",\"asrToggle\"],\"right\":[\"translateToggle\",\"captions\",\"settings\"],\"bottom\":[\"play\",\"time\",\"space\",\"speed\",\"quality\",\"fullscreen\"]},\"fullscreen\":{\"left\":[\"minimize\",\"background\",\"ttsMute\",\"asrToggle\"],\"right\":[\"translateToggle\",\"captions\",\"settings\"],\"bottom\":[\"play\",\"time\",\"space\",\"speed\",\"quality\",\"fullscreen\"]},\"mini\":{\"bottom\":[\"play\",\"close\"]},\"floating\":{\"bottom\":[\"play\",\"close\"]}},\"buttons\":{},\"gesture\":{\"tap\":[\"controls\"],\"doubleLeft\":[\"back10\"],\"doubleRight\":[\"forward10\"],\"doubleCenter\":[\"play\"],\"hold\":true,\"swipe\":true,\"pinch\":true},\"fadeMs\":150,\"hideMs\":4000,\"buttonDp\":44}";
    static final class Profile {
        final List<String> left,right,bottom;
        Profile(List<String> l,List<String> r,List<String> b){left=l;right=r;bottom=b;}
    }
    static final class Binding {
        final List<String> click,hold;
        final String when;
        Binding(List<String> c,List<String> h,String w){click=c;hold=h;when=w;}
    }
    final Map<String,Profile> profiles=new LinkedHashMap<>();
    final Map<String,Binding> buttons=new LinkedHashMap<>();
    final Map<String,List<String>> gestures=new LinkedHashMap<>();
    final boolean hold,swipe,pinch;
    final int fadeMs,hideMs,buttonDp;
    final String json;
    private PlayerUiConfig(JSONObject root)throws JSONException{
        keys(root,set("version","profiles","buttons","gesture","fadeMs","hideMs","buttonDp"));
        if(integer(root,"version",1,1)!=1)throw new IllegalArgumentException("version");
        JSONObject p=root.getJSONObject("profiles");keys(p,set(MODES));
        for(String mode:MODES){
            JSONObject v=p.getJSONObject(mode);boolean main=mode.equals("portrait")||mode.equals("fullscreen");
            keys(v,main?set("left","right","bottom"):set("bottom"));
            List<String> left=main?list(v.getJSONArray("left"),MAIN,4):Collections.emptyList(),right=main?list(v.getJSONArray("right"),MAIN,3):Collections.emptyList(),bottom=list(v.getJSONArray("bottom"),main?MAIN:MINI,main?8:mode.equals("mini")?3:2);
            if(left.size()+right.size()>7)throw new IllegalArgumentException("top: tối đa 7 nút");
            Set<String> all=new HashSet<>();
            for(List<String> group:Arrays.asList(left,right,bottom))for(String id:group)if(!all.add(id))throw new IllegalArgumentException("Nút trùng: "+id);
            if(!all.contains("play")||!all.contains(main?"settings":"close"))throw new IllegalArgumentException("Thiếu play/settings hoặc play/close: "+mode);
            for(String id:Arrays.asList("time","space","quality"))if(all.contains(id)&&!bottom.contains(id))throw new IllegalArgumentException(id+" phải ở bottom");
            profiles.put(mode,new Profile(left,right,bottom));
        }
        JSONObject b=root.getJSONObject("buttons");
        for(Iterator<String> it=b.keys();it.hasNext();){
            String id=it.next();if(!MAIN.contains(id)&&!MINI.contains(id)||id.equals("time")||id.equals("space"))throw new IllegalArgumentException("Nút không hợp lệ: "+id);
            JSONObject v=b.getJSONObject(id);keys(v,set("click","hold","when"));
            List<String> click=v.has("click")?actions(v.getJSONArray("click")):defaultClick(id);
            List<String> longPress=v.has("hold")?actions(v.getJSONArray("hold")):defaultHold(id);
            String when=v.has("when")?v.getString("when"):"always";
            if(!CONDITIONS.contains(when)||PROTECTED.contains(id)&&!when.equals("always"))throw new IllegalArgumentException("Điều kiện không hợp lệ: "+id);
            if(set("settings","play","close").contains(id)&&!click.equals(defaultClick(id)))throw new IllegalArgumentException("Giữ hành động chính của "+id);
            buttons.put(id,new Binding(click,longPress,when));
        }
        JSONObject g=root.getJSONObject("gesture");keys(g,set("tap","doubleLeft","doubleRight","doubleCenter","hold","swipe","pinch"));
        for(String id:Arrays.asList("tap","doubleLeft","doubleRight","doubleCenter"))gestures.put(id,actions(g.getJSONArray(id)));
        hold=g.getBoolean("hold");swipe=g.getBoolean("swipe");pinch=g.getBoolean("pinch");
        fadeMs=integer(root,"fadeMs",0,500);hideMs=integer(root,"hideMs",0,15000);buttonDp=integer(root,"buttonDp",40,56);
        if(hideMs>0&&!gestures.get("tap").contains("controls"))throw new IllegalArgumentException("Cần tap → controls để mở điều khiển khi tự ẩn");
        json=root.toString(2);
    }
    static PlayerUiConfig parse(String raw)throws JSONException{
        if(raw==null||raw.length()>24000)throw new IllegalArgumentException("Cấu hình quá lớn");
        return new PlayerUiConfig(new JSONObject(raw));
    }
    static PlayerUiConfig migrated(String raw)throws JSONException{
        JSONObject root=new JSONObject(raw),profiles=root.getJSONObject("profiles");
        for(String mode:Arrays.asList("portrait","fullscreen")){
            JSONObject p=profiles.getJSONObject(mode);
            if(p.getJSONArray("left").toString().equals("[\"minimize\",\"ttsMute\",\"asrToggle\"]")&&p.getJSONArray("right").toString().equals("[\"translateToggle\",\"captions\",\"settings\"]")&&p.getJSONArray("bottom").toString().equals("[\"play\",\"time\",\"space\",\"quality\",\"fullscreen\"]"))
                p.put("left",new JSONArray("[\"minimize\",\"background\",\"ttsMute\",\"asrToggle\"]"));
            if(p.getJSONArray("left").toString().equals("[\"minimize\"]")&&p.getJSONArray("right").toString().equals("[\"captions\",\"settings\"]")&&p.getJSONArray("bottom").toString().equals("[\"play\",\"time\",\"space\",\"quality\",\"fullscreen\"]")){
                p.put("left",new JSONArray("[\"minimize\",\"background\",\"ttsMute\",\"asrToggle\"]"));p.put("right",new JSONArray("[\"translateToggle\",\"captions\",\"settings\"]"));
            }
            if(p.getJSONArray("left").toString().equals("[\"minimize\",\"background\",\"ttsMute\",\"asrToggle\"]")&&p.getJSONArray("right").toString().equals("[\"translateToggle\",\"captions\",\"settings\"]")&&p.getJSONArray("bottom").toString().equals("[\"play\",\"time\",\"space\",\"quality\",\"fullscreen\"]"))
                p.put("bottom",new JSONArray("[\"play\",\"time\",\"space\",\"speed\",\"quality\",\"fullscreen\"]"));
        }
        for(String profile:MODES){
            JSONObject p=profiles.getJSONObject(profile);
            for(String side:Arrays.asList("left","right","bottom"))if(p.has(side))p.put(side,withoutLegacyMode(p.getJSONArray(side)));
            if(!p.has("left"))continue;
            boolean hasCaption=false,hasAsr=false;
            for(String side:Arrays.asList("left","right","bottom")){
                JSONArray ids=p.getJSONArray(side);for(int i=0;i<ids.length();i++){
                    if("captions".equals(ids.optString(i)))hasCaption=true;
                    if("asrToggle".equals(ids.optString(i)))hasAsr=true;
                }
            }
            // Upgrade existing merged layouts while preserving custom positions and bounds.
            if(hasCaption&&!hasAsr){
                if(p.getJSONArray("left").length()<4)p.getJSONArray("left").put("asrToggle");
                else if(p.getJSONArray("right").length()<3)p.getJSONArray("right").put("asrToggle");
                else if(p.getJSONArray("bottom").length()<8)p.getJSONArray("bottom").put("asrToggle");
            }
        }
        JSONObject buttons=root.getJSONObject("buttons");
        buttons.remove("mode");
        for(Iterator<String> it=buttons.keys();it.hasNext();){
            JSONObject binding=buttons.getJSONObject(it.next());
            for(String action:Arrays.asList("click","hold"))if(binding.has(action)){
                JSONArray before=binding.getJSONArray(action),after=withoutLegacyMode(before);
                if(action.equals("click")&&before.length()>0&&after.length()==0)binding.remove(action);
                else binding.put(action,after);
            }
        }
        JSONObject gesture=root.getJSONObject("gesture");
        for(String id:Arrays.asList("tap","doubleLeft","doubleRight","doubleCenter"))gesture.put(id,withoutLegacyMode(gesture.getJSONArray(id)));
        return parse(root.toString());
    }
    private static JSONArray withoutLegacyMode(JSONArray source)throws JSONException{
        JSONArray result=new JSONArray();for(int i=0;i<source.length();i++)if(!"mode".equals(source.optString(i)))result.put(source.get(i));return result;
    }
    static PlayerUiConfig defaults(){try{return parse(DEFAULT);}catch(JSONException e){throw new AssertionError(e);}}
    Binding binding(String id){Binding b=buttons.get(id);return b!=null?b:new Binding(defaultClick(id),defaultHold(id),"always");}
    private static List<String> defaultClick(String id){return Arrays.asList(id);}
    private static List<String> defaultHold(String id){
        if(id.equals("captions"))return Arrays.asList("subtitleTracks");
        if(id.equals("ttsMute"))return Arrays.asList("ttsVoice");
        if(id.equals("asrToggle"))return Arrays.asList("asrOptions");
        if(id.equals("translateToggle"))return Arrays.asList("translationOptions");
        if(id.equals("minimize"))return Arrays.asList("pip");
        if(id.equals("fullscreen"))return Arrays.asList("fullscreenMenu");
        return Collections.emptyList();
    }
    private static int integer(JSONObject o,String key,int min,int max)throws JSONException{
        Object v=o.get(key);if(!(v instanceof Number)||((Number)v).doubleValue()!=((Number)v).intValue())throw new IllegalArgumentException(key);
        int n=((Number)v).intValue();if(n<min||n>max)throw new IllegalArgumentException(key+" ngoài phạm vi");return n;
    }
    private static void keys(JSONObject o,Set<String> allowed){for(Iterator<String> i=o.keys();i.hasNext();){String k=i.next();if(!allowed.contains(k))throw new IllegalArgumentException("Thuộc tính không hỗ trợ: "+k);}}
    private static List<String> list(JSONArray a,Set<String> allowed,int max)throws JSONException{
        if(a.length()>max)throw new IllegalArgumentException("Quá nhiều mục");
        ArrayList<String> result=new ArrayList<>();for(int i=0;i<a.length();i++){Object v=a.get(i);if(!(v instanceof String)||!allowed.contains(v))throw new IllegalArgumentException("ID không hỗ trợ");result.add((String)v);}
        return Collections.unmodifiableList(result);
    }
    private static List<String> actions(JSONArray a)throws JSONException{
        List<String> r=list(a,ACTIONS,4);
        for(int i=0;i+1<r.size();i++)if(!CHAIN.contains(r.get(i)))throw new IllegalArgumentException("Hành động chuyển trạng thái phải ở cuối");
        return r;
    }
    interface ActionHost {boolean run(String id);}
    static void dispatch(List<String> actions,ActionHost host){for(String id:actions)if(!host.run(id))break;}
    static boolean visible(String condition,boolean ready,boolean playing,boolean video,boolean captions){
        switch(condition){case "ready":return ready;case "playing":return ready&&playing;case "paused":return ready&&!playing;case "video":return video;case "captions":return captions;default:return true;}
    }
}
