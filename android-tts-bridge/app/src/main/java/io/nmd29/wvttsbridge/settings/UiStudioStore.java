package io.nmd29.wvttsbridge.settings;

import org.json.*;
import java.util.*;

/** Atomic v2 envelope and rollback, with the existing v1 player validator injected.
 * This layer has no Activity, Android view, playback or network dependencies. */
public final class UiStudioStore {
    public static final String BACKUP="appUiPreviousV2";
    private final PreferenceStore prefs;
    private final PreferenceStore.Key<String> appKey=PreferenceStore.key(AppUiConfig.KEY,AppUiConfig.DEFAULT);
    private final PreferenceStore.Key<String> playerKey;
    private final PreferenceStore.Key<String> backupKey=PreferenceStore.key(BACKUP,"");
    private final Validator validator;
    public interface Validator {String canonical(String raw)throws Exception;}
    public static final class Snapshot {
        public final AppUiConfig app;
        public final String playerJson,json;
        private Snapshot(AppUiConfig app,String player)throws JSONException{
            this.app=app;playerJson=player;
            JSONObject root=new JSONObject(app.json);root.put("player",new JSONObject(player));json=root.toString(2);
        }
    }
    public UiStudioStore(PreferenceStore prefs,String playerKey,String playerDefault,Validator validator){
        this.prefs=prefs;this.playerKey=PreferenceStore.key(playerKey,playerDefault);this.validator=validator;
    }
    public Snapshot defaults()throws Exception{return new Snapshot(AppUiConfig.defaults(),validator.canonical(playerKey.fallback));}
    public Snapshot current()throws Exception{
        AppUiConfig app=AppUiConfig.read(prefs);String player;
        try{player=validator.canonical(prefs.get(playerKey));}catch(Exception e){player=validator.canonical(playerKey.fallback);}
        return new Snapshot(app,player);
    }
    public Snapshot parse(String raw)throws Exception{
        if(raw==null||raw.length()>56000)throw new IllegalArgumentException("Studio JSON too large");
        JSONObject root=new JSONObject(raw);Object version=root.get("version");
        if(!(version instanceof Number))throw new IllegalArgumentException("Invalid schema version");
        if(((Number)version).doubleValue()==1)return new Snapshot(AppUiConfig.read(prefs),validator.canonical(raw));
        if(((Number)version).doubleValue()!=2)throw new IllegalArgumentException("Unsupported schema version");
        Set<String> keys=new HashSet<>(Arrays.asList("version","surfaces","tokens","player"));
        for(Iterator<String> i=root.keys();i.hasNext();)if(!keys.remove(i.next()))throw new IllegalArgumentException("Unsupported field");
        if(!keys.isEmpty())throw new IllegalArgumentException("Missing field");
        String player=validator.canonical(root.getJSONObject("player").toString());
        root.remove("player");return new Snapshot(AppUiConfig.parse(root.toString()),player);
    }
    public Snapshot previous()throws Exception{
        String saved=prefs.get(backupKey);if(saved.isEmpty())throw new IllegalArgumentException("No previous configuration");
        return parse(saved);
    }
    /** Validated preferences commit together. On apply failure restore the previous pair and views. */
    public synchronized void apply(Snapshot next,Runnable applyViews)throws Exception{
        Snapshot old=current();String oldBackup=prefs.get(backupKey);
        try{
            if(!prefs.edit().put(appKey,next.app.json).put(playerKey,next.playerJson).put(backupKey,old.json).commit())throw new IllegalStateException("Cannot save configuration");
            applyViews.run();
        }catch(Exception error){
            boolean restored=prefs.edit().put(appKey,old.app.json).put(playerKey,old.playerJson).put(backupKey,oldBackup).commit();
            try{applyViews.run();}catch(RuntimeException rollback){error.addSuppressed(rollback);}
            if(!restored)error.addSuppressed(new IllegalStateException("Configuration rollback could not be saved"));
            throw error;
        }
    }
}
