package io.nmd29.wvttsbridge;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;

/** Account partitioned SQLite history; legacy device-only rows stay in local scope. */
final class HistoryRepository {
    static final int LIMIT=500;
    static final String LOCAL="local";
    private static String suppressedSession="";
    private static Store store;
    private static final class Store extends SQLiteOpenHelper {
        Store(Context c){super(c,"watch-history-v2.db",null,1);}
        public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE watch (scope TEXT NOT NULL,url TEXT NOT NULL,at INTEGER NOT NULL,body TEXT NOT NULL, PRIMARY KEY(scope,url))");db.execSQL("CREATE INDEX watch_time ON watch(scope,at DESC)");db.execSQL("CREATE TABLE meta (k TEXT PRIMARY KEY)");db.execSQL("CREATE TABLE hidden (scope TEXT,url TEXT,at INTEGER,PRIMARY KEY(scope,url))");}
        public void onUpgrade(SQLiteDatabase db,int a,int b){}
    }
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("watchHistory",0);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",true);}
    static boolean syncEnabled(Context c){return prefs(c).getBoolean("syncBili",false);}
    static void setSync(Context c,boolean value){prefs(c).edit().putBoolean("syncBili",value).apply();}
    static synchronized void setEnabled(Context c,boolean enabled){if(enabled)suppressedSession="";prefs(c).edit().putBoolean("enabled",enabled).apply();}
    static String scope(Context c){
        if(!BiliAccountStore.exists(c))return LOCAL;
        try{String uid=BiliHistoryApi.cookieValue(BiliAccountStore.read(c),"DedeUserID");if(uid.matches("[0-9]{1,20}"))return "uid:"+uid;}catch(Exception ignored){}
        return BiliAccountStore.feedScope(c);
    }
    /** X account history is local to BiliDub, never reported to X. Old device rows retain their original scope. */
    static String xScope(Context c){
        try{XSession session=XSessionStore.read(c);if(session!=null)return "xuid:"+session.userId;}catch(Exception ignored){}
        return LOCAL;
    }
    static String mediaScope(Context c,boolean isX){return isX?xScope(c):scope(c);}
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
    static synchronized List<WatchEntry> entries(Context c){return entries(c,scope(c));}
    static synchronized List<WatchEntry> entries(Context c,String scope){
        List<WatchEntry> out=new ArrayList<>();
        try(Cursor cur=db(c).query("watch",new String[]{"body"},"scope=?",new String[]{scope},null,null,"at DESC",String.valueOf(LIMIT))){
            while(cur.moveToNext())try{out.add(WatchEntry.parse(new JSONObject(cur.getString(0))));}catch(Exception ignored){}
        }catch(Exception e){BridgeLog.add("Lịch sử · lỗi đọc");}return out;
    }
    static synchronized double resumePosition(Context context,NativeMedia media){
        if(media==null||media.isWeb||media.videoId==null||!enabled(context)||!media.historyScope.equals(mediaScope(context,media.isX)))return 0;
        String url=media.videoId.url();
        String alias=media.videoId.key.startsWith("BV")&&!media.aid.isEmpty()
            ?"https://www.bilibili.com/video/av"+media.aid+"/?p="+media.videoId.part:url;
        try(Cursor rows=db(context).query("watch",new String[]{"body"},"scope=? AND url IN (?,?)",
                new String[]{media.historyScope,url,alias},null,null,"at DESC","1")){
            if(rows.moveToFirst())return ResumePolicy.position(WatchEntry.parse(new JSONObject(rows.getString(0))),
                media.videoId,media.aid,media.cid,media.duration);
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
    static synchronized void opened(Context c,NativeMedia media,double position){
        if(media==null||media.isWeb||media.videoId==null||!enabled(c)||PlaybackService.currentMedia()!=media)return;
        String scope=mediaScope(c,media.isX);if(!scope.equals(media.historyScope))return;
        WatchEntry entry=new WatchEntry(media.videoId.url(),media.title,media.duration,position,System.currentTimeMillis(),media.cover,media.aid,media.cid);
        try{SQLiteDatabase db=db(c);db.beginTransaction();try{
            writeScope(db,LOCAL,entry,true);if(!LOCAL.equals(scope))writeScope(db,scope,entry,true);db.setTransactionSuccessful();
        }finally{db.endTransaction();}changed(c);media.trace.inc(SessionTrace.Count.HISTORY_OPEN);BridgeLog.add("Lịch sử · đã lưu video vào thiết bị");}
        catch(Exception err){BridgeLog.add("Lịch sử · lỗi lưu khi mở · "+err.getClass().getSimpleName());}
    }
    static synchronized WatchEntry save(Context c,NativeMedia media,double position){
        if(media==null||media.isWeb||media.videoId==null||!enabled(c)||!Double.isFinite(position)||media.id.equals(suppressedSession))return null;
        String scope=mediaScope(c,media.isX);if(!scope.equals(media.historyScope))return null;
        WatchEntry e=new WatchEntry(media.videoId.url(),media.title,media.duration,position,System.currentTimeMillis(),media.cover,media.aid,media.cid);
        try{SQLiteDatabase db=db(c);db.beginTransaction();try{writeScope(db,LOCAL,e,false);if(!LOCAL.equals(scope))writeScope(db,scope,e,false);db.setTransactionSuccessful();}finally{db.endTransaction();}changed(c);return e;}catch(Exception err){BridgeLog.add("Lịch sử · lỗi lưu tiến độ · "+err.getClass().getSimpleName());return null;}
    }
    /** Explicit pulls may restore locally deleted account rows; automatic pulls respect tombstones. */
    static synchronized int merge(Context c,String scope,List<WatchEntry> rows,long restoreBefore){
        if(LOCAL.equals(scope)||!scope.equals(scope(c)))throw new IllegalStateException("Tài khoản đã đổi");
        SQLiteDatabase db=db(c);int stored=0;db.beginTransaction();try{
            if(restoreBefore>0&&!rows.isEmpty())
                db.delete("hidden","scope=? AND at<?",new String[]{scope,String.valueOf(restoreBefore)});
            Map<String,WatchEntry> old=new HashMap<>();for(WatchEntry e:entries(c,scope))old.put(e.url,e);
            Set<String> accepted=new HashSet<>();
            for(WatchEntry e:rows){
                WatchEntry prev=old.get(e.url);
                if(!hidden(db,scope,e)&&(prev==null||e.at>prev.at)){upsert(db,scope,e);old.put(e.url,e);accepted.add(e.url);}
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
    static synchronized void delete(Context c,WatchEntry entry,String scope){
        NativeMedia current=PlaybackService.currentMedia();if(current!=null&&(LOCAL.equals(scope)||scope.equals(current.historyScope))&&current.videoId.equals(entry.videoId))suppressedSession=current.id;
        db(c).execSQL("INSERT OR REPLACE INTO hidden VALUES (?,?,?)",new Object[]{scope,entry.url,System.currentTimeMillis()});db(c).delete("watch","scope=? AND url=?",new String[]{scope,entry.url});changed(c);
    }
    static synchronized void clear(Context c,String scope){
        NativeMedia current=PlaybackService.currentMedia();if(current!=null&&(LOCAL.equals(scope)||scope.equals(current.historyScope)))suppressedSession=current.id;
        db(c).execSQL("INSERT OR REPLACE INTO hidden VALUES (?,?,?)",new Object[]{scope,"*",System.currentTimeMillis()});db(c).delete("watch","scope=?",new String[]{scope});changed(c);
    }
    /** Clearing the device view removes only the selected platform, not the other platform's watch history. */
    static synchronized void clearPlatform(Context c,String scope,boolean x){
        if(!LOCAL.equals(scope)){clear(c,scope);return;}
        NativeMedia current=PlaybackService.currentMedia();
        if(current!=null&&current.isX==x)suppressedSession=current.id;
        db(c).delete("watch","scope=? AND url "+(x?"LIKE":"NOT LIKE")+" ?",new String[]{LOCAL,"https://x.com/i/status/%"});
        changed(c);
    }
    static String stamp(double n){int s=(int)Math.max(0,n);return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    static String date(long at){return at<=0?"":new java.text.SimpleDateFormat("dd/MM/yyyy · HH:mm",new Locale("vi","VN")).format(new Date(at));}
}

