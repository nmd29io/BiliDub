package io.nmd29.wvttsbridge.catalog;

import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded process-local confirmed state, keyed by platform, account and entity.
 * All callers are on the main thread; begin/finish form a single-flight operation. */
final class SocialRepository {
    private static final long TTL=120_000;
    private static final int MAX=256;
    private static final Map<String,Entry> entries=new LinkedHashMap<>(32,.75f,true);
    private static final class Entry {Object value;long at;boolean pending;}
    static String key(String platform,String scope,String kind,String id){return platform+":"+scope+":"+kind+":"+id;}
    static Object get(String key){Entry e=entries.get(key);return e!=null&&System.currentTimeMillis()-e.at<TTL?e.value:null;}
    static boolean pending(String key){Entry e=entries.get(key);return e!=null&&e.pending;}
    static boolean begin(String key,boolean force){
        Entry e=entries.get(key);
        if(e!=null&&(e.pending||!force&&get(key)!=null))return false;
        if(e==null){e=new Entry();entries.put(key,e);}
        e.pending=true;trim();return true;
    }
    static void finish(String key,Object value){
        Entry e=entries.get(key);if(e==null||!e.pending)return;
        e.pending=false;e.value=value;e.at=System.currentTimeMillis();trim();
    }
    private static void trim(){
        java.util.Iterator<Map.Entry<String,Entry>> it=entries.entrySet().iterator();
        while(entries.size()>MAX&&it.hasNext())if(!it.next().getValue().pending)it.remove();
    }
}
