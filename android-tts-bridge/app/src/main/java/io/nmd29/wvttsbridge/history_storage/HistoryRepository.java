package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.playback.ResumePolicy;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Account partitioned SQLite history; legacy device-only rows stay in local scope. */
public final class HistoryRepository {
    public static final int LIMIT=500;
    public static final String LOCAL=HistoryScopePolicy.LOCAL;
    private static String suppressedSession="";
    private static Store store;
    private static final class Store extends SQLiteOpenHelper {
        Store(Context c){super(c,"watch-history-v2.db",null,1);}
        public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE watch (scope TEXT NOT NULL,url TEXT NOT NULL,at INTEGER NOT NULL,body TEXT NOT NULL, PRIMARY KEY(scope,url))");db.execSQL("CREATE INDEX watch_time ON watch(scope,at DESC)");db.execSQL("CREATE TABLE meta (k TEXT PRIMARY KEY)");db.execSQL("CREATE TABLE hidden (scope TEXT,url TEXT,at INTEGER,PRIMARY KEY(scope,url))");}
        public void onUpgrade(SQLiteDatabase db,int a,int b){}
    }
    public static SharedPreferences prefs(Context c){return c.getSharedPreferences("watchHistory",0);}
    public static boolean enabled(Context c){return prefs(c).getBoolean("enabled",true);}
    static boolean syncEnabled(Context c){return BiliAccountStore.exists(c);}
    static void setSync(Context c,boolean value){prefs(c).edit().putBoolean("syncBili",value).apply();}
    public static synchronized void setEnabled(Context c,boolean enabled){if(enabled)suppressedSession="";prefs(c).edit().putBoolean("enabled",enabled).apply();}
    public static String scope(Context c){
        if(!BiliAccountStore.exists(c))return LOCAL;
        try{String uid=BiliHistoryApi.cookieValue(BiliAccountStore.read(c),"DedeUserID");if(uid.matches("[0-9]{1,20}"))return "uid:"+uid;}catch(Exception ignored){}
        return BiliAccountStore.feedScope(c);
    }
    /** X account history is local to BiliDub, never reported to X. Old device rows retain their original scope. */
    public static String xScope(Context c){return LOCAL;}
    public static String mediaScope(Context c,boolean isX){return isX?xScope(c):scope(c);}
    private static void changed(Context c){prefs(c).edit().putLong("revision",prefs(c).getLong("revision",0)+1).apply();}
    private static SQLiteDatabase db(Context c){
        if(store==null)store=new Store(c.getApplicationContext());
        SQLiteDatabase db=store.getWritableDatabase();
        try(Cursor cur=db.rawQuery("SELECT k FROM meta WHERE k='legacy'",null)){
            if(!cur.moveToFirst()){
                db.beginTransaction();try{
                    JSONArray rows=new JSONArray(prefs(c).getString("items","[]"));
                    for(int i=0;i<rows.length();i++){JSONObject j=rows.optJSONObject(i);if(j!=null){WatchEntry e=WatchEntry.parse(j);if(e.videoId!=null)upsert(db,LOCAL,e);}}
                    db.execSQL("INSERT INTO meta VALUES ('legacy')");db.setTransactionSuccessful();
                }catch(Exception e){BridgeLog.add("Lịch sử · chưa chuyển được dữ liệu cũ");}finally{db.endTransaction();}
            }
        }return db;
    }
    private static void upsert(SQLiteDatabase db,String scope,WatchEntry e)throws Exception{
        ContentValues v=new ContentValues();v.put("scope",scope);v.put("url",e.url);v.put("at",e.at);v.put("body",e.json().toString());if(db.insertWithOnConflict("watch",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new IllegalStateException("Không ghi được lịch sử");
    }
    private static void trim(SQLiteDatabase db,String scope){db.execSQL("DELETE FROM watch WHERE scope=? AND url NOT IN (SELECT url FROM watch WHERE scope=? ORDER BY at DESC LIMIT "+LIMIT+")",new Object[]{scope,scope});}
    public static synchronized List<WatchEntry> entries(Context c){return entries(c,scope(c));}
    public static synchronized List<WatchEntry> entries(Context c,String scope){
        List<WatchEntry> out=new ArrayList<>();
        try(Cursor cur=db(c).query("watch",new String[]{"body"},"scope=?",new String[]{scope},null,null,"at DESC",String.valueOf(LIMIT))){
            while(cur.moveToNext())try{out.add(WatchEntry.parse(new JSONObject(cur.getString(0))));}catch(Exception ignored){}
        }catch(Exception e){BridgeLog.add("Lịch sử · lỗi đọc");}return out;
    }
    public static synchronized double resumePosition(Context context,HistoryMedia media){
        if(media==null||media.isWeb()||media.preview()||media.videoId()==null||!enabled(context)||!media.historyScope().equals(mediaScope(context,media.isX())))return 0;
        String url=media.videoId().url();
        String alias=media.videoId().key.startsWith("BV")&&!media.aid().isEmpty()
            ?"https://www.bilibili.com/video/av"+media.aid()+"/?p="+media.videoId().part:url;
        try(Cursor rows=db(context).query("watch",new String[]{"body"},"scope=? AND url IN (?,?)",
                new String[]{media.historyScope(),url,alias},null,null,"at DESC","1")){
            if(rows.moveToFirst())return ResumePolicy.position(WatchEntry.parse(new JSONObject(rows.getString(0))),
                media.videoId(),media.aid(),media.cid(),media.duration());
        }catch(Exception e){BridgeLog.add("Lịch sử · không đọc được mốc xem tiếp");}
        return 0;
    }
    private static boolean contains(SQLiteDatabase db,String scope,String url){
        try(Cursor row=db.query("watch",new String[]{"url"},"scope=? AND url=?",new String[]{scope,url},null,null,null,"1")){return row.moveToFirst();}
    }
    private static void writeScope(SQLiteDatabase db,String scope,WatchEntry e,boolean opening)throws Exception{
        if(opening&&contains(db,scope,e.url))return;
        upsert(db,scope,e);db.delete("hidden","scope=? AND url=?",new String[]{scope,e.url});trim(db,scope);
    }
    /** Save metadata before MPV opens, without overwriting an existing resume position. */
    public static synchronized void opened(Context c,HistoryMedia media,double position,BooleanSupplier current){
        if(media==null||media.isWeb()||media.preview()||media.videoId()==null||!enabled(c)||!current.getAsBoolean())return;
        String scope=mediaScope(c,media.isX());if(!scope.equals(media.historyScope()))return;
        WatchEntry entry=new WatchEntry(media.videoId().url(),media.title(),media.duration(),position,System.currentTimeMillis(),media.cover(),media.aid(),media.cid(),media.published(),media.views(),media.author());
        try{SQLiteDatabase db=db(c);db.beginTransaction();try{
            writeScope(db,LOCAL,entry,true);if(!LOCAL.equals(scope))writeScope(db,scope,entry,true);db.setTransactionSuccessful();
        }finally{db.endTransaction();}changed(c);media.historyTrace().inc(SessionTrace.Count.HISTORY_OPEN);BridgeLog.add("Lịch sử · đã lưu video vào thiết bị");}
        catch(Exception err){BridgeLog.add("Lịch sử · lỗi lưu khi mở · "+err.getClass().getSimpleName());}
    }
    public static synchronized WatchEntry save(Context c,HistoryMedia media,double position){
        if(media==null||media.isWeb()||media.preview()||media.videoId()==null||!enabled(c)||!Double.isFinite(position)||media.id().equals(suppressedSession))return null;
        String scope=mediaScope(c,media.isX());if(!scope.equals(media.historyScope()))return null;
        WatchEntry e=new WatchEntry(media.videoId().url(),media.title(),media.duration(),position,System.currentTimeMillis(),media.cover(),media.aid(),media.cid(),media.published(),media.views(),media.author());
        try{SQLiteDatabase db=db(c);db.beginTransaction();try{writeScope(db,LOCAL,e,false);if(!LOCAL.equals(scope))writeScope(db,scope,e,false);db.setTransactionSuccessful();}finally{db.endTransaction();}changed(c);return e;}catch(Exception err){BridgeLog.add("Lịch sử · lỗi lưu tiến độ · "+err.getClass().getSimpleName());return null;}
    }
    /** Explicit pulls may restore locally deleted account rows; automatic pulls respect tombstones. */
    public static synchronized int merge(Context c,String scope,List<WatchEntry> rows,long restoreBefore){
        if(LOCAL.equals(scope)||!scope.equals(scope(c)))throw new IllegalStateException("Tài khoản đã đổi");
        SQLiteDatabase db=db(c);int stored=0;db.beginTransaction();try{
            if(restoreBefore>0&&!rows.isEmpty())
                db.delete("hidden","scope=? AND at<?",new String[]{scope,String.valueOf(restoreBefore)});
            Map<String,WatchEntry> old=new HashMap<>();for(WatchEntry e:entries(c,scope))old.put(e.url,e);
            Set<String> accepted=new HashSet<>();
            for(WatchEntry e:rows){
                WatchEntry prev=old.get(e.url);
                if(!hidden(db,scope,e)&&(prev==null||e.at>prev.at)){WatchEntry merged=e.withMissingIdentityFrom(prev);upsert(db,scope,merged);old.put(e.url,merged);accepted.add(e.url);}
                else if(prev!=null)accepted.add(e.url);
            }
            trim(db,scope);
            for(String url:accepted)if(contains(db,scope,url))stored++;
            db.setTransactionSuccessful();
        }catch(Exception e){throw new IllegalStateException("Không lưu được lịch sử",e);}finally{db.endTransaction();}changed(c);return stored;
    }
    private static boolean hidden(SQLiteDatabase db,String scope,WatchEntry e){
        try(Cursor cur=db.rawQuery("SELECT max(at) FROM hidden WHERE scope=? AND (url=? OR url='*')",new String[]{scope,e.url})){return cur.moveToFirst()&&cur.getLong(0)>=e.at;}
    }
    static synchronized boolean isLatest(Context c,String scope,WatchEntry e){
        try(Cursor cur=db(c).rawQuery("SELECT at FROM watch WHERE scope=? AND url=?",new String[]{scope,e.url})){return cur.moveToFirst()&&cur.getLong(0)==e.at;}
    }
    public static synchronized void delete(Context c,WatchEntry entry,String scope,Supplier<? extends HistoryMedia> active){
        HistoryMedia current=active.get();if(current!=null&&HistoryScopePolicy.suppressDelete(scope,current.historyScope(),current.videoId()!=null&&current.videoId().equals(entry.videoId)))suppressedSession=current.id();
        db(c).execSQL("INSERT OR REPLACE INTO hidden VALUES (?,?,?)",new Object[]{scope,entry.url,System.currentTimeMillis()});db(c).delete("watch","scope=? AND url=?",new String[]{scope,entry.url});changed(c);
    }
    private static synchronized void clear(Context c,String scope,Supplier<? extends HistoryMedia> active){
        HistoryMedia current=active.get();if(current!=null&&HistoryScopePolicy.includes(scope,current.historyScope()))suppressedSession=current.id();
        db(c).execSQL("INSERT OR REPLACE INTO hidden VALUES (?,?,?)",new Object[]{scope,"*",System.currentTimeMillis()});db(c).delete("watch","scope=?",new String[]{scope});changed(c);
    }
    /** Clearing the device view removes only the selected platform, not the other platform's watch history. */
    static synchronized void clearPlatform(Context c,String scope,boolean x,Supplier<? extends HistoryMedia> active){
        if(!LOCAL.equals(scope)){clear(c,scope,active);return;}
        HistoryMedia current=active.get();
        if(current!=null&&HistoryScopePolicy.suppressClear(scope,current.historyScope(),x,current.isX()))suppressedSession=current.id();
        db(c).delete("watch","scope=? AND url "+(x?"LIKE":"NOT LIKE")+" ?",new String[]{LOCAL,"https://x.com/i/status/%"});
        changed(c);
    }
}

