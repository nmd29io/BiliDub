package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.history_storage.FeedCache;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import java.util.function.Consumer;
import org.json.JSONArray;
final class WebCatalogAccess {
    interface Request extends AutoCloseable {List<? extends VideoListItem> browse(WebSource.Config config)throws Exception;void close();}
    static final class Snapshot {
        final List<? extends VideoListItem> rows;final int first,top;final long updated;
        Snapshot(WebSnapshot v){rows=Collections.unmodifiableList(new ArrayList<>(v.rows));first=v.first;top=v.top;updated=v.updated;}
    }
    private final Context app;private final SharedPreferences prefs;
    WebCatalogAccess(Context c){app=c.getApplicationContext();prefs=app.getSharedPreferences("web_sources_v1",0);}
    List<WebSource.Config> sources(){
        List<WebSource.Config> result=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString("sources","[]"));Set<String> ids=new HashSet<>();
        for(int i=0;i<a.length()&&result.size()<WebSource.MAX_SOURCES;i++)try{WebSource.Config c=WebSource.Config.read(a.getJSONObject(i));if(ids.add(c.id))result.add(c);}catch(Exception ignored){}}catch(Exception ignored){}return result;
    }
    String selected(){return prefs.getString("selected","");}
    void persist(List<WebSource.Config> sources,WebSource.Config selected){try{JSONArray a=new JSONArray();for(WebSource.Config c:sources)a.put(c.json());prefs.edit().putString("sources",a.toString()).putString("selected",selected==null?"":selected.id).apply();}catch(Exception ignored){}}
    Request open(){WebSource source=new WebSource();return new Request(){public List<? extends VideoListItem> browse(WebSource.Config config)throws Exception{return source.browse(config);}public void close(){source.close();}};}
    void save(String key,List<VideoListItem> rows,int first,int top,long updated,long epoch){try{List<WebVideoMetadata.Item> copy=new ArrayList<>();for(VideoListItem row:rows){if(!(row instanceof WebVideoMetadata.Item))return;copy.add((WebVideoMetadata.Item)row);}FeedCache.saveWeb(app,key,new WebSnapshot(copy,first,top,updated).encode(),epoch);}catch(Exception ignored){}}
    void read(String key,long epoch,Consumer<Snapshot> result){FeedCache.readWeb(app,key,epoch,bytes->{Snapshot snapshot=null;try{WebSnapshot value=WebSnapshot.decode(bytes,System.currentTimeMillis());if(value!=null)snapshot=new Snapshot(value);}catch(Exception ignored){}result.accept(snapshot);});}
    void remove(String key){FeedCache.removeWeb(app,key);}
}
