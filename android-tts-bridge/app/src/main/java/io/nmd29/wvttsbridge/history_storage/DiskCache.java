package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.runtime.PiperCatalog;
import io.nmd29.wvttsbridge.playback.PlaybackService;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.narration.Settings;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.io.*;
import java.util.*;

/** Private, bounded SQLite translation cache + atomic WAV files. */
public final class DiskCache extends SQLiteOpenHelper {
    private static DiskCache instance;
    public static synchronized DiskCache get(Context c){if(instance==null)instance=new DiskCache(c.getApplicationContext());return instance;}
    private final Context c;private final File audioDir,legacyAudioDir;
    private DiskCache(Context c){super(c,"translations-v1.db",null,3);this.c=c;audioDir=new File(c.getCacheDir(),AudioCacheMigration.DIRECTORY);legacyAudioDir=new File(c.getFilesDir(),AudioCacheMigration.DIRECTORY);}
    public synchronized long migrateAudio(){return AudioCacheMigration.migrate(legacyAudioDir,audioDir);}
    private File audioFile(String key){
        File current=new File(audioDir,key+".wav"),old=new File(legacyAudioDir,key+".wav");
        return !old.isFile()||AudioCacheMigration.valid(current)||!AudioCacheMigration.valid(old)?current:old;
    }
    private File[] audioFiles(java.io.FilenameFilter filter){
        ArrayList<File> result=new ArrayList<>();
        for(File dir:new File[]{audioDir,legacyAudioDir}){
            if(java.nio.file.Files.isSymbolicLink(dir.toPath()))continue;
            File[] found=dir.listFiles(filter);if(found!=null)for(File f:found)if(f.isFile()&&!java.nio.file.Files.isSymbolicLink(f.toPath()))result.add(f);
        }
        return result.toArray(new File[0]);
    }
    @Override public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE cues (scope TEXT NOT NULL, idx INTEGER NOT NULL, text TEXT NOT NULL, size INTEGER NOT NULL, touched INTEGER NOT NULL, PRIMARY KEY(scope,idx))");db.execSQL("CREATE INDEX cue_lru ON cues(touched)");createItems(db);createMediaIndex(db);}
    private static void createItems(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS cue_items (scope TEXT NOT NULL, cue_key TEXT NOT NULL, text TEXT NOT NULL, size INTEGER NOT NULL, touched INTEGER NOT NULL, PRIMARY KEY(scope,cue_key))");
        db.execSQL("CREATE INDEX IF NOT EXISTS cue_item_lru ON cue_items(touched)");
    }
    private static void createMediaIndex(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS cue_media (route TEXT NOT NULL, cid TEXT NOT NULL, scope TEXT NOT NULL, asr INTEGER NOT NULL, PRIMARY KEY(route,cid,scope))");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int old,int v){if(old==1)createItems(db);if(old<=2&&v==3)createMediaIndex(db);else throw new IllegalStateException("Unsupported cache version");}
    public synchronized void noteMedia(String scope,String route,String cid,boolean asr){
        if(route.isEmpty()||translationLimit()==0)return;
        try{SQLiteDatabase db=getWritableDatabase();ContentValues values=new ContentValues();values.put("scope",scope);values.put("route",route);values.put("cid",cid);values.put("asr",asr?1:0);
            if(db.insertWithOnConflict("cue_media",null,values,SQLiteDatabase.CONFLICT_IGNORE)>=0)
                io.nmd29.wvttsbridge.shell.AppEvents.publish(io.nmd29.wvttsbridge.shell.AppEvents.Change.SUBTITLE_CACHE);
        }catch(Exception ignored){}
    }
    public synchronized int mediaBadge(String route,String cid){
        if(translationLimit()==0)return 0;
        int result=0;try{SQLiteDatabase db=getReadableDatabase();try(Cursor rows=db.rawQuery("SELECT DISTINCT m.asr FROM cue_media m WHERE m.route=? AND (?='' OR m.cid=?) AND EXISTS (SELECT 1 FROM cue_items i WHERE i.scope=m.scope)",new String[]{route,cid,cid})){
            while(rows.moveToNext())result|=rows.getInt(0)==0?1:2;
        }}catch(Exception ignored){}return result;
    }
    public synchronized int cachedCueCount(String scope,String[] keys){
        if(translationLimit()==0)return 0;
        int count=0;try(Cursor rows=getReadableDatabase().query("cue_items",new String[]{"cue_key"},"scope=?",new String[]{scope},null,null,null)){
            Set<String> hits=new HashSet<>();while(rows.moveToNext())hits.add(rows.getString(0));for(String key:keys)if(hits.contains(key))count++;
        }catch(Exception ignored){}return count;
    }
    public synchronized boolean hasCueScope(String scope){
        if(translationLimit()==0)return false;
        try(Cursor row=getReadableDatabase().rawQuery("SELECT 1 FROM cue_items WHERE scope=? LIMIT 1",new String[]{scope})){return row.moveToFirst();}catch(Exception ignored){return false;}
    }
    private long limit(PreferenceStore.Key<Integer> key){return Math.max(0,Math.min(1024,new AndroidPreferenceStore(c).get(key)))*1048576L;}
    private long translationLimit(){return limit(PreferenceStore.TRANSLATION_CACHE_MB);}
    private long audioLimit(){return limit(PreferenceStore.AUDIO_CACHE_MB);}
    private long sampleLimit(){return limit(PreferenceStore.PIPER_SAMPLE_CACHE_MB);}
    private static boolean sampleKeyName(String key){return key.startsWith("piper-sample-");}
    private long wavLimit(String key){return sampleKeyName(key)?sampleLimit():audioLimit();}
    public static String scope(Settings s,String track){return CueContext.hash("translation-v2",s.cacheProfile(),track);}
    public synchronized Map<Integer,String> restore(String scope){
        Map<Integer,String> result=new HashMap<>();if(translationLimit()==0)return result;
        try{SQLiteDatabase db=getWritableDatabase();try(Cursor rows=db.query("cues",new String[]{"idx","text"},"scope=?",new String[]{scope},null,null,null)){
            while(rows.moveToNext())result.put(rows.getInt(0),rows.getString(1));
        }if(!result.isEmpty()){ContentValues touch=new ContentValues();touch.put("touched",System.currentTimeMillis());db.update("cues",touch,"scope=?",new String[]{scope});}}
        catch(Exception e){BridgeLog.add("Cache dịch · không đọc được");}return result;
    }
    public synchronized String translation(String scope,int i){
        if(translationLimit()==0)return null;
        try{SQLiteDatabase db=getWritableDatabase();String[] args={scope,String.valueOf(i)};
            String text;try(Cursor row=db.query("cues",new String[]{"text"},"scope=? AND idx=?",args,null,null,null)){
                if(!row.moveToFirst())return null;text=row.getString(0);
            }
            ContentValues touch=new ContentValues();touch.put("touched",System.currentTimeMillis());db.update("cues",touch,"scope=? AND idx=?",args);return text;
        }catch(Exception e){return null;}
    }
    public synchronized void translations(String scope,int index,org.json.JSONArray values){
        if(translationLimit()==0)return;
        try{SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
            for(int i=0;i<values.length();i++){String text=values.getString(i);if(text.isEmpty())continue;ContentValues v=new ContentValues();
                v.put("scope",scope);v.put("idx",index+i);v.put("text",text);v.put("size",text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length+112);v.put("touched",System.currentTimeMillis());
                if(db.insertWithOnConflict("cues",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new SQLiteException("Không ghi được cue");}
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}trimTranslation(db);}
        catch(Exception e){BridgeLog.add("Cache dịch · không lưu được");}
    }
    public static String cueScope(Settings s,String group){return CueContext.hash("translation-cue-v1",s.cacheProfile(),group);}
    private static ContentValues item(String scope,String key,String text,long now){
        ContentValues values=new ContentValues();values.put("scope",scope);values.put("cue_key",key);values.put("text",text);
        values.put("size",text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length+176);values.put("touched",now);return values;
    }
    private static void writeItem(SQLiteDatabase db,String scope,String key,String text,long now){
        if(db.insertWithOnConflict("cue_items",null,item(scope,key,text,now),SQLiteDatabase.CONFLICT_REPLACE)<0)
            throw new SQLiteException("Không ghi được cue");
    }
    public synchronized Map<Integer,String> restoreCues(String scope,String[] keys,String oldScope){
        Map<Integer,String> result=new HashMap<>();if(translationLimit()==0){BridgeLog.add("Cache dịch · đang tắt");return result;}
        int migrated=0;long now=System.currentTimeMillis();
        try{
            SQLiteDatabase db=getWritableDatabase();Map<String,String> saved=new HashMap<>();
            try(Cursor rows=db.query("cue_items",new String[]{"cue_key","text"},"scope=?",new String[]{scope},null,null,null)){
                while(rows.moveToNext())saved.put(rows.getString(0),rows.getString(1));
            }
            // Read old track only when its exact legacy digest matches. Never guess by index.
            Map<Integer,String> legacy=restore(oldScope);
            db.beginTransaction();try{
                for(int i=0;i<keys.length;i++){
                    String text=saved.get(keys[i]);if(text==null){text=legacy.get(i);if(text!=null&&!text.isEmpty()){writeItem(db,scope,keys[i],text,now);migrated++;}}
                    if(text!=null&&!text.isEmpty())result.put(i,text);
                }
                if(!result.isEmpty()){ContentValues touch=new ContentValues();touch.put("touched",now);db.update("cue_items",touch,"scope=?",new String[]{scope});}
                // Matching legacy rows are now redundant; preserve other legacy scopes.
                if(!legacy.isEmpty()&&keys.length>0)db.delete("cues","scope=? AND idx>=0 AND idx<?",new String[]{oldScope,String.valueOf(keys.length)});
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            trimTranslation(db);
            BridgeLog.add("Cache dịch · khôi phục "+result.size()+"/"+keys.length+" cue"+(migrated>0?" · chuyển "+migrated+" bản cũ":""));
        }catch(Exception e){BridgeLog.add("Cache dịch · lỗi đọc/chuyển · "+e.getClass().getSimpleName()+" · "+e.getMessage());}
        return result;
    }
    public synchronized String cueOrLegacy(String scope,String key,String legacy,int index){
        String hit=cue(scope,key);return hit==null?translation(legacy,index):hit;
    }
    public synchronized String cue(String scope,String key){
        if(translationLimit()==0)return null;
        try{SQLiteDatabase db=getWritableDatabase();String[] args={scope,key};String text;
            try(Cursor row=db.query("cue_items",new String[]{"text"},"scope=? AND cue_key=?",args,null,null,null)){if(!row.moveToFirst())return null;text=row.getString(0);}
            ContentValues touch=new ContentValues();touch.put("touched",System.currentTimeMillis());db.update("cue_items",touch,"scope=? AND cue_key=?",args);return text;
        }catch(Exception e){BridgeLog.add("Cache dịch · lỗi tra cue · "+e.getClass().getSimpleName());return null;}
    }
    public synchronized void cues(String scope,String[] keys,org.json.JSONArray values){
        if(translationLimit()==0)return;
        try{SQLiteDatabase db=getWritableDatabase();if(values.length()>keys.length)throw new IOException("Số cue cache không hợp lệ");int written=0;
            db.beginTransaction();try{long now=System.currentTimeMillis();
                for(int i=0;i<values.length();i++){String text=values.getString(i);if(text.isEmpty())continue;writeItem(db,scope,keys[i],text,now);written++;}
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            trimTranslation(db);if(written>0)io.nmd29.wvttsbridge.shell.AppEvents.publish(io.nmd29.wvttsbridge.shell.AppEvents.Change.SUBTITLE_CACHE);BridgeLog.add("Cache dịch · đã lưu "+written+" cue");
        }catch(Exception e){BridgeLog.add("Cache dịch · lỗi lưu · "+e.getClass().getSimpleName()+" · "+e.getMessage());}
    }
    private long translationSize(SQLiteDatabase db){
        try(Cursor rows=db.rawQuery("SELECT COALESCE(SUM(size),0) FROM (SELECT size FROM cues UNION ALL SELECT size FROM cue_items)",null)){return rows.moveToFirst()?rows.getLong(0):0;}
    }
    private long translationCount(SQLiteDatabase db){
        try(Cursor rows=db.rawQuery("SELECT (SELECT COUNT(*) FROM cues)+(SELECT COUNT(*) FROM cue_items)",null)){return rows.moveToFirst()?rows.getLong(0):0;}
    }
    private void trimTranslation(SQLiteDatabase db){
        long max=translationLimit(),size=translationSize(db);
        while(size>max){
            long freed=0;ArrayList<Long> old=new ArrayList<>(),fresh=new ArrayList<>();
            try(Cursor rows=db.rawQuery("SELECT kind,rid,size FROM (SELECT 0 AS kind,rowid AS rid,size,touched FROM cues UNION ALL SELECT 1 AS kind,rowid AS rid,size,touched FROM cue_items) ORDER BY touched,kind,rid LIMIT 256",null)){
                while(rows.moveToNext()&&size-freed>max){freed+=rows.getLong(2);(rows.getInt(0)==0?old:fresh).add(rows.getLong(1));}
            }
            if(old.isEmpty()&&fresh.isEmpty())break;
            db.beginTransaction();try{
                for(Long id:old)db.delete("cues","rowid=?",new String[]{id.toString()});
                for(Long id:fresh)db.delete("cue_items","rowid=?",new String[]{id.toString()});
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            long after=translationSize(db);if(after>=size)break;size=after;
        }
        db.execSQL("DELETE FROM cue_media WHERE NOT EXISTS (SELECT 1 FROM cue_items i WHERE i.scope=cue_media.scope)");
    }
    public synchronized byte[] audio(String key){
        if(wavLimit(key)==0)return null;
        File f=audioFile(key);if(!f.isFile()||f.length()<44||f.length()>8*1024*1024)return null;
        try{byte[] bytes=new byte[(int)f.length()];try(DataInputStream in=new DataInputStream(new FileInputStream(f))){in.readFully(bytes);}
            if(!wav(bytes)){f.delete();return null;}f.setLastModified(System.currentTimeMillis());return bytes;
        }catch(IOException e){f.delete();return null;}
    }
    public static String sampleKey(String url){return "piper-sample-"+CueContext.hash("piper-sample-v1",url);}
    private long sampleSize(){return audioSize(true);}
    public synchronized boolean hasSample(String url){return sampleLimit()>0&&AudioCacheMigration.valid(audioFile(sampleKey(url)));}
    public synchronized void deleteSample(String url){for(File dir:new File[]{audioDir,legacyAudioDir})deleteWav(new File(dir,sampleKey(url)+".wav"));}
    private void deleteWav(File f){f.delete();if(sampleKeyName(f.getName())&&f.getName().endsWith(".wav"))new File(f.getParentFile(),f.getName()+".json").delete();}
    synchronized void clearSamples(){for(File f:files())if(sampleKeyName(f.getName()))deleteWav(f);File[] meta=audioFiles((dir,name)->sampleKeyName(name)&&name.endsWith(".json"));if(meta!=null)for(File f:meta)f.delete();}
    public synchronized void rememberSample(PiperCatalog.Voice v){if(!hasSample(v.sample))return;File meta=new File(audioFile(sampleKey(v.sample)).getParentFile(),sampleKey(v.sample)+".wav.json");File tmp=new File(meta.getParentFile(),meta.getName()+".new");try{org.json.JSONObject j=new org.json.JSONObject().put("name",v.name).put("source",v.source).put("model",v.model).put("config",v.config).put("detail",v.detail).put("sample",v.sample);try(FileOutputStream out=new FileOutputStream(tmp)){out.write(j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}tmp.renameTo(meta);}catch(Exception ignored){}finally{tmp.delete();}}
    public synchronized java.util.List<PiperCatalog.Voice> knownSamples(){java.util.List<PiperCatalog.Voice> out=new ArrayList<>();Set<String> seen=new HashSet<>();File[] meta=audioFiles((dir,name)->sampleKeyName(name)&&name.endsWith(".wav.json"));if(meta!=null)for(File f:meta)try{org.json.JSONObject j=new org.json.JSONObject(PiperCatalog.read(new FileInputStream(f),16384));String url=j.getString("sample");if(!f.getName().equals(sampleKey(url)+".wav.json")||!hasSample(url)){f.delete();continue;}PiperCatalog.Voice voice=new PiperCatalog.Voice(j.getString("name"),j.getString("source"),j.getString("model"),j.getString("config"),j.getString("detail"),url);if(seen.add(url))out.add(voice);}catch(Exception ignored){}return out;}
    public static boolean wav(byte[] b){return b!=null&&b.length>=44&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='A'&&b[10]=='V'&&b[11]=='E';}
    public synchronized boolean audio(String key,byte[] data){
        if(wavLimit(key)==0||data.length>wavLimit(key)||!wav(data))return false;
        if(!audioDir.isDirectory()&&!audioDir.mkdirs())return false;
        File tmp=new File(audioDir,key+".tmp"),f=new File(audioDir,key+".wav");
        try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);}if(!tmp.renameTo(f))throw new IOException();trimAudio();return f.isFile();}
        catch(IOException e){tmp.delete();return false;}
    }
    private File[] files(){return audioFiles((d,n)->n.endsWith(".wav")||n.endsWith(".tmp"));}
    private long audioSize(boolean sample){long n=0;for(File f:files())if(sampleKeyName(f.getName())==sample&&f.getName().endsWith(".wav"))n+=f.length();return n;}
    private void trimAudio(){File[] all=files();Arrays.sort(all,Comparator.comparingLong(File::lastModified));for(boolean sample:new boolean[]{false,true}){long total=audioSize(sample),max=sample?sampleLimit():audioLimit();for(File f:all)if(sampleKeyName(f.getName())==sample&&(total>max||f.getName().endsWith(".tmp"))){long n=f.getName().endsWith(".wav")?f.length():0;deleteWav(f);if(!f.exists())total-=n;}}}
    public synchronized long[] stats(){long t=0,n=0;try{SQLiteDatabase db=getReadableDatabase();t=translationSize(db);n=translationCount(db);}catch(Exception e){BridgeLog.add("Cache dịch · lỗi thống kê · "+e.getClass().getSimpleName());}return new long[]{t,audioSize(false),n,sampleSize()};}
    public synchronized void trim(){try{trimTranslation(getWritableDatabase());}catch(Exception ignored){}trimAudio();}
    public synchronized boolean compactTranslation(){
        if(PlaybackService.playbackInUse())return false;
        try{
            SQLiteDatabase db=getWritableDatabase();long size=StorageInventory.database(c,"translations-v1.db");
            long free=android.database.DatabaseUtils.longForQuery(db,"PRAGMA freelist_count",null),pages=android.database.DatabaseUtils.longForQuery(db,"PRAGMA page_count",null);
            if(free<256||free<pages/5)return true;
            if(c.getFilesDir().getUsableSpace()<size*2+8*1048576L)return false;
            db.execSQL("VACUUM");return true;
        }catch(Exception e){BridgeLog.add("Cache dịch · không thu gọn được");return false;}
    }
    synchronized void clearTranslation(){try{SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{db.delete("cues",null,null);db.delete("cue_items",null,null);db.delete("cue_media",null,null);db.setTransactionSuccessful();}finally{db.endTransaction();}db.execSQL("VACUUM");}catch(Exception ignored){}io.nmd29.wvttsbridge.shell.AppEvents.publish(io.nmd29.wvttsbridge.shell.AppEvents.Change.SUBTITLE_CACHE);}
    synchronized void clearAudio(){for(File f:files())if(!sampleKeyName(f.getName()))f.delete();}
}

