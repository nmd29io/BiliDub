package io.nmd29.wvttsbridge;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.io.*;
import java.util.*;

/** Private, bounded SQLite translation cache + atomic WAV files. */
final class DiskCache extends SQLiteOpenHelper {
    private static DiskCache instance;
    static synchronized DiskCache get(Context c){if(instance==null)instance=new DiskCache(c.getApplicationContext());return instance;}
    private final Context c;private final File audioDir;
    private DiskCache(Context c){super(c,"translations-v1.db",null,2);this.c=c;audioDir=new File(c.getFilesDir(),"tts-cache-v1");}
    @Override public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE cues (scope TEXT NOT NULL, idx INTEGER NOT NULL, text TEXT NOT NULL, size INTEGER NOT NULL, touched INTEGER NOT NULL, PRIMARY KEY(scope,idx))");db.execSQL("CREATE INDEX cue_lru ON cues(touched)");createItems(db);}
    private static void createItems(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS cue_items (scope TEXT NOT NULL, cue_key TEXT NOT NULL, text TEXT NOT NULL, size INTEGER NOT NULL, touched INTEGER NOT NULL, PRIMARY KEY(scope,cue_key))");
        db.execSQL("CREATE INDEX IF NOT EXISTS cue_item_lru ON cue_items(touched)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int old,int v){if(old==1&&v==2)createItems(db);else throw new IllegalStateException("Unsupported cache version");}
    private long limit(String key,int def){return Math.max(0,Math.min(1024,TtsChoices.prefs(c).getInt(key,def)))*1048576L;}
    private long translationLimit(){return limit("translationCacheMB",32);}
    private long audioLimit(){return limit("audioCacheMB",128);}
    static String scope(Settings s,String track){return CueContext.hash("translation-v2",s.cacheProfile(),track);}
    synchronized Map<Integer,String> restore(String scope){
        Map<Integer,String> result=new HashMap<>();if(translationLimit()==0)return result;
        try{SQLiteDatabase db=getWritableDatabase();try(Cursor rows=db.query("cues",new String[]{"idx","text"},"scope=?",new String[]{scope},null,null,null)){
            while(rows.moveToNext())result.put(rows.getInt(0),rows.getString(1));
        }if(!result.isEmpty()){ContentValues touch=new ContentValues();touch.put("touched",System.currentTimeMillis());db.update("cues",touch,"scope=?",new String[]{scope});}}
        catch(Exception e){BridgeLog.add("Cache dịch · không đọc được");}return result;
    }
    synchronized String translation(String scope,int i){
        if(translationLimit()==0)return null;
        try{SQLiteDatabase db=getWritableDatabase();String[] args={scope,String.valueOf(i)};
            String text;try(Cursor row=db.query("cues",new String[]{"text"},"scope=? AND idx=?",args,null,null,null)){
                if(!row.moveToFirst())return null;text=row.getString(0);
            }
            ContentValues touch=new ContentValues();touch.put("touched",System.currentTimeMillis());db.update("cues",touch,"scope=? AND idx=?",args);return text;
        }catch(Exception e){return null;}
    }
    synchronized void translations(String scope,int index,org.json.JSONArray values){
        if(translationLimit()==0)return;
        try{SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
            for(int i=0;i<values.length();i++){String text=values.getString(i);if(text.isEmpty())continue;ContentValues v=new ContentValues();
                v.put("scope",scope);v.put("idx",index+i);v.put("text",text);v.put("size",text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length+112);v.put("touched",System.currentTimeMillis());
                if(db.insertWithOnConflict("cues",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new SQLiteException("Không ghi được cue");}
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}trimTranslation(db);}
        catch(Exception e){BridgeLog.add("Cache dịch · không lưu được");}
    }
    static String cueScope(Settings s,String group){return CueContext.hash("translation-cue-v1",s.cacheProfile(),group);}
    private static ContentValues item(String scope,String key,String text,long now){
        ContentValues values=new ContentValues();values.put("scope",scope);values.put("cue_key",key);values.put("text",text);
        values.put("size",text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length+176);values.put("touched",now);return values;
    }
    private static void writeItem(SQLiteDatabase db,String scope,String key,String text,long now){
        if(db.insertWithOnConflict("cue_items",null,item(scope,key,text,now),SQLiteDatabase.CONFLICT_REPLACE)<0)
            throw new SQLiteException("Không ghi được cue");
    }
    synchronized Map<Integer,String> restoreCues(String scope,String[] keys,String oldScope){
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
    synchronized String cue(String scope,String key){
        if(translationLimit()==0)return null;
        try{SQLiteDatabase db=getWritableDatabase();String[] args={scope,key};String text;
            try(Cursor row=db.query("cue_items",new String[]{"text"},"scope=? AND cue_key=?",args,null,null,null)){if(!row.moveToFirst())return null;text=row.getString(0);}
            ContentValues touch=new ContentValues();touch.put("touched",System.currentTimeMillis());db.update("cue_items",touch,"scope=? AND cue_key=?",args);return text;
        }catch(Exception e){BridgeLog.add("Cache dịch · lỗi tra cue · "+e.getClass().getSimpleName());return null;}
    }
    synchronized void cues(String scope,String[] keys,org.json.JSONArray values){
        if(translationLimit()==0)return;
        try{SQLiteDatabase db=getWritableDatabase();if(values.length()>keys.length)throw new IOException("Số cue cache không hợp lệ");int written=0;
            db.beginTransaction();try{long now=System.currentTimeMillis();
                for(int i=0;i<values.length();i++){String text=values.getString(i);if(text.isEmpty())continue;writeItem(db,scope,keys[i],text,now);written++;}
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            trimTranslation(db);BridgeLog.add("Cache dịch · đã lưu "+written+" cue");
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
    }
    synchronized byte[] audio(String key){
        if(audioLimit()==0)return null;
        File f=new File(audioDir,key+".wav");if(!f.isFile()||f.length()<44||f.length()>8*1024*1024)return null;
        try{byte[] bytes=new byte[(int)f.length()];try(DataInputStream in=new DataInputStream(new FileInputStream(f))){in.readFully(bytes);}
            if(!wav(bytes)){f.delete();return null;}f.setLastModified(System.currentTimeMillis());return bytes;
        }catch(IOException e){f.delete();return null;}
    }
    static String sampleKey(String url){return "piper-sample-"+CueContext.hash("piper-sample-v1",url);}
    private long sampleSize(){long n=0;for(File f:files())if(f.getName().startsWith("piper-sample-")&&f.getName().endsWith(".wav"))n+=f.length();return n;}
    static boolean wav(byte[] b){return b!=null&&b.length>=44&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='A'&&b[10]=='V'&&b[11]=='E';}
    synchronized boolean audio(String key,byte[] data){
        if(audioLimit()==0||data.length>audioLimit()||!wav(data))return false;
        if(!audioDir.isDirectory()&&!audioDir.mkdirs())return false;
        File tmp=new File(audioDir,key+".tmp"),f=new File(audioDir,key+".wav");
        try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);}if(!tmp.renameTo(f))throw new IOException();trimAudio();return f.isFile();}
        catch(IOException e){tmp.delete();return false;}
    }
    private File[] files(){File[] x=audioDir.listFiles((d,n)->n.endsWith(".wav")||n.endsWith(".tmp"));return x==null?new File[0]:x;}
    private long audioSize(){long n=0;for(File f:files())n+=f.length();return n;}
    private void trimAudio(){File[] all=files();Arrays.sort(all,Comparator.comparingLong(File::lastModified));long total=audioSize(),max=audioLimit();for(File f:all)if(total>max||f.getName().endsWith(".tmp")){long n=f.length();if(f.delete())total-=n;}}
    synchronized long[] stats(){long t=0,n=0;try{SQLiteDatabase db=getReadableDatabase();t=translationSize(db);n=translationCount(db);}catch(Exception e){BridgeLog.add("Cache dịch · lỗi thống kê · "+e.getClass().getSimpleName());}return new long[]{t,audioSize(),n,sampleSize()};}
    synchronized void trim(){try{trimTranslation(getWritableDatabase());}catch(Exception ignored){}trimAudio();}
    synchronized void clearTranslation(){try{SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{db.delete("cues",null,null);db.delete("cue_items",null,null);db.setTransactionSuccessful();}finally{db.endTransaction();}db.execSQL("VACUUM");}catch(Exception ignored){}}
    synchronized void clearAudio(){for(File f:files())f.delete();}
}
