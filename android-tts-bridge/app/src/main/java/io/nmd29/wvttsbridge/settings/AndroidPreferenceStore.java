package io.nmd29.wvttsbridge.settings;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.IdentityHashMap;
import java.util.Map;

/** Single Android adapter; existing bridge XML remains the source of truth. */
public final class AndroidPreferenceStore implements PreferenceStore {
    private final SharedPreferences prefs;
    private final Map<Listener,SharedPreferences.OnSharedPreferenceChangeListener> listeners=new IdentityHashMap<>();
    public AndroidPreferenceStore(Context context){this(context,"bridge");}
    public AndroidPreferenceStore(Context context,String name){prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE);}
    @Override @SuppressWarnings("unchecked") public <T> T get(Key<T> key){
        Object value;
        if(key.fallback instanceof Boolean)value=prefs.getBoolean(key.name,(Boolean)key.fallback);
        else if(key.fallback instanceof Integer)value=prefs.getInt(key.name,(Integer)key.fallback);
        else if(key.fallback instanceof String)value=prefs.getString(key.name,(String)key.fallback);
        else throw new IllegalArgumentException("Unsupported preference type: "+key.name);
        return (T)value;
    }
    @Override public Editor edit(){
        SharedPreferences.Editor editor=prefs.edit();
        return new Editor(){
            public <T> Editor put(Key<T> key,T value){
                if(key.fallback instanceof Boolean)editor.putBoolean(key.name,(Boolean)value);
                else if(key.fallback instanceof Integer)editor.putInt(key.name,(Integer)value);
                else if(key.fallback instanceof String)editor.putString(key.name,(String)value);
                else throw new IllegalArgumentException("Unsupported preference type: "+key.name);
                return this;
            }
            public Editor remove(Key<?> key){editor.remove(key.name);return this;}
            public void apply(){editor.apply();}
            public boolean commit(){return editor.commit();}
        };
    }
    @Override public synchronized void subscribe(Listener listener){
        if(listeners.containsKey(listener))return;
        SharedPreferences.OnSharedPreferenceChangeListener bridge=(p,key)->listener.changed(this,key);
        listeners.put(listener,bridge);prefs.registerOnSharedPreferenceChangeListener(bridge);
    }
    @Override public synchronized void unsubscribe(Listener listener){
        SharedPreferences.OnSharedPreferenceChangeListener bridge=listeners.remove(listener);
        if(bridge!=null)prefs.unregisterOnSharedPreferenceChangeListener(bridge);
    }
}
