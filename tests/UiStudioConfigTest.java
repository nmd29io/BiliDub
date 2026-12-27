package io.nmd29.wvttsbridge.settings;

import io.nmd29.wvttsbridge.player_ui.PlayerUiConfig;
import org.json.*;
import java.util.*;

final class UiStudioConfigTest {
    static void ok(boolean value,String message){if(!value)throw new AssertionError(message);}
    static final class Memory implements PreferenceStore {
        final Map<String,Object> values=new HashMap<>();
        @SuppressWarnings("unchecked") public <T>T get(Key<T> k){return (T)values.getOrDefault(k.name,k.fallback);}
        public Editor edit(){return new Editor(){
            final Map<String,Object> next=new HashMap<>(values);
            public <T>Editor put(Key<T> k,T v){next.put(k.name,v);return this;}
            public Editor remove(Key<?> k){next.remove(k.name);return this;}
            public void apply(){commit();}
            public boolean commit(){values.clear();values.putAll(next);return true;}
        };}
        public void subscribe(Listener l){} public void unsubscribe(Listener l){}
    }
    static void rejects(UiStudioStore store,JSONObject root)throws Exception{
        try{store.parse(root.toString());throw new AssertionError("accepted "+root);}catch(JSONException|IllegalArgumentException expected){}
    }
    public static void main(String[] args)throws Exception{
        Memory prefs=new Memory();UiStudioStore store=new UiStudioStore(prefs,PlayerUiConfig.KEY,PlayerUiConfig.defaultJson(),PlayerUiConfig::canonicalJson);
        UiStudioStore.Snapshot baseline=store.current();ok(baseline.app.order("shell.header").size()==4,"default");
        JSONObject v2=new JSONObject(baseline.json);v2.getJSONObject("surfaces").put("shell.header",new JSONArray("[\"link\",\"title\",\"search\",\"settings\"]"));
        v2.getJSONObject("tokens").put("sheetOpenMs",100);
        UiStudioStore.Snapshot next=store.parse(v2.toString());store.apply(next,()->{});
        ok(store.current().app.order("shell.header").get(0).equals("link"),"reorder");
        ok(store.current().app.number("sheetOpenMs")==100,"token");
        ok(store.previous().app.order("shell.header").get(0).equals("title"),"backup");
        UiStudioStore.Snapshot v1=store.parse(PlayerUiConfig.defaultJson());ok(v1.app.number("sheetOpenMs")==100,"v1 import retains app layout");
        try{store.apply(baseline,()->{throw new IllegalStateException("native apply failed");});throw new AssertionError("failure ignored");}catch(IllegalStateException expected){}
        ok(store.current().app.number("sheetOpenMs")==100,"rollback retained previous config");
        JSONObject bad=new JSONObject(baseline.json);bad.getJSONObject("surfaces").put("shell.header",new JSONArray("[\"title\",\"search\",\"link\",\"link\"]"));rejects(store,bad);
        bad=new JSONObject(baseline.json);bad.getJSONObject("tokens").put("sheetRadiusDp",1000);rejects(store,bad);
        bad=new JSONObject(baseline.json);bad.getJSONObject("tokens").put("cardMetadata","true");rejects(store,bad);
        bad=new JSONObject(baseline.json);bad.put("script","evil");rejects(store,bad);
        bad=new JSONObject(baseline.json);bad.getJSONObject("player").getJSONObject("buttons").put("settings",new JSONObject().put("click",new JSONArray("[\"close\"]")));rejects(store,bad);
        prefs.edit().put(PreferenceStore.key(AppUiConfig.KEY,AppUiConfig.DEFAULT),"invalid").commit();ok(store.current().app.number("sheetOpenMs")==220,"corrupt falls back");
        System.out.println("PASS v2 registry, bounds, v1 preservation, transactional apply, backup and rollback");
    }
}
