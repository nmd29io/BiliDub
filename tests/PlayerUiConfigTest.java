package io.nmd29.wvttsbridge.player_ui;
import org.json.*;
import java.util.*;

final class PlayerUiConfigTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static JSONObject fresh()throws Exception{return new JSONObject(PlayerUiConfig.DEFAULT);}
    static void reject(JSONObject o)throws Exception{
        try{PlayerUiConfig.parse(o.toString());}catch(IllegalArgumentException|JSONException expected){return;}
        throw new AssertionError("accepted invalid config: "+o);
    }
    public static void main(String[] args)throws Exception{
        PlayerUiConfig d=PlayerUiConfig.defaults();
        check(d.profiles.size()==4&&d.profiles.get("portrait").bottom.equals(Arrays.asList("play","time","space","speed","quality","fullscreen")),"default transport");
        check(d.profiles.get("portrait").left.contains("background")&&d.binding("background").click.contains("background")&&d.binding("background").hold.isEmpty()&&d.binding("quality").hold.isEmpty(),"headphone click/hold");
        check(d.binding("minimize").hold.equals(Arrays.asList("pip"))&&d.gestures.get("doubleCenter").equals(Arrays.asList("play")),"default gesture");
        check(d.binding("ttsMute").hold.contains("ttsVoice")&&d.binding("asrToggle").hold.contains("asrOptions")&&d.binding("translateToggle").hold.contains("translationOptions"),"quick options");
        check(d.binding("captions").hold.equals(Arrays.asList("subtitleTracks")),"caption hold opens tracks");
        JSONObject old=fresh();old.getJSONObject("profiles").getJSONObject("portrait").put("left",new JSONArray("[\"minimize\"]")).put("right",new JSONArray("[\"captions\",\"settings\"]")).put("bottom",new JSONArray("[\"play\",\"time\",\"space\",\"quality\",\"fullscreen\"]"));
        check(PlayerUiConfig.migrated(old.toString()).profiles.get("portrait").bottom.contains("speed")&&PlayerUiConfig.migrated(old.toString()).profiles.get("portrait").left.contains("asrToggle"),"legacy default migrates");
        JSONObject legacyMode=fresh();
        legacyMode.getJSONObject("profiles").getJSONObject("portrait").getJSONArray("left").put("mode");
        legacyMode.getJSONObject("buttons").put("mode",new JSONObject())
            .put("background",new JSONObject().put("hold",new JSONArray().put("mode")))
            .put("quality",new JSONObject().put("click",new JSONArray().put("mode")));
        legacyMode.getJSONObject("gesture").put("doubleLeft",new JSONArray().put("back10").put("mode"));
        reject(legacyMode);
        PlayerUiConfig migratedMode=PlayerUiConfig.migrated(legacyMode.toString());
        check(!migratedMode.profiles.get("portrait").left.contains("mode")&&migratedMode.binding("background").hold.isEmpty(),"remove legacy mode without resetting custom layout");
        check(migratedMode.binding("quality").click.equals(Arrays.asList("quality"))&&migratedMode.gestures.get("doubleLeft").equals(Arrays.asList("back10")),"preserve remaining actions");
        check(PlayerUiConfig.parse(migratedMode.json).json.equals(migratedMode.json),"mode migration roundtrip");
        JSONObject duplicate=fresh();duplicate.getJSONObject("profiles").getJSONObject("portrait").getJSONArray("left").put("asrToggle");
        reject(duplicate);
        JSONObject merged=fresh();merged.getJSONObject("profiles").getJSONObject("portrait").put("left",new JSONArray().put("minimize").put("background").put("ttsMute"));
        check(PlayerUiConfig.migrated(merged.toString()).profiles.get("portrait").left.contains("asrToggle"),"restore separate context-aware ASR control");
        check(PlayerUiState.showTranscriptSync(true,false,true,false),"offscreen cue shows sync regardless of follow/play state");
        check(!PlayerUiState.showTranscriptSync(true,false,true,true),"partially visible cue hides sync");
        check(!PlayerUiState.showTranscriptSync(true,true,true,false),"selection stays uninterrupted");
        check(!PlayerUiState.showTranscriptSync(false,false,true,false),"closed sheet hides sync");
        check(!PlayerUiState.showTranscriptSync(true,false,false,false),"no current cue hides sync");
        check(PlayerUiState.sheetBottomInset(800,300,800,750)==300,"collapsed sheet keeps controls inside viewport");
        check(PlayerUiState.sheetBottomInset(800,100,800,750)==100,"dragging follows visible viewport");
        check(PlayerUiState.sheetBottomInset(800,0,800,750)==0,"expanded sheet has no clipped bottom");
        check(PlayerUiState.sheetBottomInset(800,800,800,750)==750,"hidden sheet clamps padding");
        double[] starts={4,12,23};
        check(PlayerUiState.cueAtOrBefore(3,0,i->starts[i])==0,"before speech targets first cue");
        check(PlayerUiState.cueAtOrBefore(3,20,i->starts[i])==1,"silent gap targets previous cue");
        check(PlayerUiState.cueAtOrBefore(3,23,i->starts[i])==2,"exact timestamp targets cue");
        check(PlayerUiState.cueAtOrBefore(0,10,i->0)==-1,"no rows no sync");
        check(PlayerUiState.cueAtOrBefore(3,10,i->Double.NaN)==-1,"stale lazy rows do not crash sync");
        check(PlayerUiState.showAsr(0,false)&&!PlayerUiState.showAsr(1,false)&&PlayerUiState.showAsr(2,false)&&PlayerUiState.showAsr(1,true),"ASR visible when CC is unknown, absent or ASR is selected");
        JSONObject valid=fresh();valid.getJSONObject("profiles").getJSONObject("portrait").put("left",new JSONArray("[\"minimize\"]"));valid.getJSONObject("profiles").getJSONObject("portrait").put("bottom",new JSONArray("[\"play\",\"time\",\"volume\",\"ttsMute\",\"fullscreen\"]"));
        valid.getJSONObject("buttons").put("volume",new JSONObject().put("click",new JSONArray("[\"captions\",\"volume\"]")).put("when","ready"));
        PlayerUiConfig c=PlayerUiConfig.parse(valid.toString());
        List<String> calls=new ArrayList<>();PlayerUiConfig.dispatch(c.binding("volume").click,id->{calls.add(id);return true;});
        check(calls.equals(Arrays.asList("captions","volume")),"chain order");
        calls.clear();PlayerUiConfig.dispatch(c.binding("volume").click,id->{calls.add(id);return false;});
        check(calls.equals(Arrays.asList("captions")),"chain abort");
        check(!PlayerUiConfig.visible("ready",false,true,true,true)&&PlayerUiConfig.visible("paused",true,false,true,false),"state binding");
        check(PlayerUiConfig.parse(c.json).profiles.get("portrait").bottom.equals(c.profiles.get("portrait").bottom),"roundtrip");
        JSONObject bad=fresh();bad.put("script","evil");reject(bad);
        bad=fresh();bad.put("version",2);reject(bad);
        bad=fresh();bad.put("fadeMs",99999);reject(bad);
        bad=fresh();bad.getJSONObject("profiles").getJSONObject("portrait").put("left",new JSONArray("[\"play\"]"));reject(bad);
        bad=fresh();bad.getJSONObject("profiles").getJSONObject("mini").put("bottom",new JSONArray("[\"play\"]"));reject(bad);
        bad=fresh();bad.getJSONObject("buttons").put("settings",new JSONObject().put("click",new JSONArray("[\"close\"]")));reject(bad);
        bad=fresh();bad.getJSONObject("buttons").put("captions",new JSONObject().put("click",new JSONArray("[\"launchUrl\"]")));reject(bad);
        bad=fresh();bad.getJSONObject("buttons").put("captions",new JSONObject().put("click",new JSONArray("[\"close\",\"play\"]")));reject(bad);
        bad=fresh();bad.getJSONObject("gesture").put("tap",new JSONArray());reject(bad);
        bad=fresh();bad.getJSONObject("profiles").getJSONObject("portrait").put("left",new JSONArray("[\"time\"]"));reject(bad);
        System.out.println("PASS dynamic UI default, profile validation, action allowlist, state predicates, recovery and roundtrip");
    }
}
