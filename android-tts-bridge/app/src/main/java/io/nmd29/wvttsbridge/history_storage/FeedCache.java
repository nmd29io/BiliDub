package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.catalog.BiliFeed;
import io.nmd29.wvttsbridge.catalog.CatalogMode;
import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.catalog.VideoListItem;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Account-scoped list snapshots; small private disk cache and bounded process memory. */
public final class FeedCache {
    private static final long MAX_AGE=7L*24*60*60*1000;
    private static final int MAX_LIST_BYTES=1024*1024;
    private static final long LIST_QUOTA=4L*1024*1024,COVER_QUOTA=24L*1024*1024,TITLE_QUOTA=1024*1024;
    private static final Object DISK=new Object();
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"feed-cache");t.setDaemon(true);return t;});
    private static final LinkedHashMap<String,Snapshot> memory=new LinkedHashMap<>(16,.75f,true);
    private static long generation;private static boolean clearing;
    public static boolean usable(long epoch){synchronized(memory){return epoch==generation&&!clearing;}}
    public static long epoch(){synchronized(memory){return generation;}}
    public static String scope(Context c){return BiliAccountStore.feedScope(c);}
    public static long followingChangedAt(Context c,String scope){return c.getSharedPreferences("feed_nav",0).getLong(scope+"-following-changed",0);}
    public static synchronized void markFollowingChanged(Context c,String scope){
        long now=Math.max(System.currentTimeMillis(),followingChangedAt(c,scope)+1);
        c.getSharedPreferences("feed_nav",0).edit().putLong(scope+"-following-changed",now).apply();
    }
    public static String key(String scope,BiliFeed.Mode mode,String query){return CueContext.hash("feed-list-v1",scope,mode.name(),query==null?"":query);}
    public static String key(String scope,CatalogMode mode,String query){return key(scope,BiliFeed.Mode.valueOf(mode.name()),query);}
    public static void saveCatalog(Context c,String key,List<VideoListItem> rows,String cursor,int page,boolean more,int first,int top,long updated,long epoch){
        List<BiliFeed.Item> items=new ArrayList<>();for(VideoListItem row:rows){if(!(row instanceof BiliFeed.Item))return;items.add((BiliFeed.Item)row);}save(c,key,new Snapshot(items,cursor,page,more,first,top,updated),epoch);
    }
    public static final class Snapshot {
        public final List<BiliFeed.Item> items;public final String cursor;public final int page,first,top;public final boolean more;public final long updated;
        // Transient UI state only; never written to the disk feed format.
        public final Map<String,String> titles;public final String titleProfile,presentation;
        public Snapshot(List<BiliFeed.Item> items,String cursor,int page,boolean more,int first,int top,long updated){
            this(items,cursor,page,more,first,top,updated,Collections.emptyMap(),"","");
        }
        public Snapshot(List<BiliFeed.Item> items,String cursor,int page,boolean more,int first,int top,long updated,Map<String,String> titles,String titleProfile,String presentation){
            this.titles=Collections.unmodifiableMap(new LinkedHashMap<>(titles));this.titleProfile=titleProfile;this.presentation=presentation;
            this.items=Collections.unmodifiableList(new ArrayList<>(items.subList(0,Math.min(300,items.size()))));
            this.cursor=cursor;this.page=page;this.more=more;this.first=Math.max(0,first);this.top=top;this.updated=updated;
        }
        public boolean expired(long now){return updated<=0||now-updated>MAX_AGE||updated-now>60000;}
        public boolean stale(long now){return now-updated>15*60*1000;}
        public JSONObject json()throws Exception{
            JSONArray rows=new JSONArray();
            for(BiliFeed.Item i:items)rows.put(new JSONArray().put(i.id).put(i.title).put(i.author).put(i.cover).put(i.duration).put(i.aid).put(i.cid).put(i.views).put(i.authorMid).put(i.avatar).put(i.published));
            return new JSONObject().put("items",rows).put("cursor",cursor).put("page",page).put("more",more).put("first",first).put("top",top).put("updated",updated);
        }
        public static Snapshot parse(JSONObject j)throws Exception{
            JSONArray rows=j.getJSONArray("items");if(rows.length()>300)throw new IOException("Feed cache too large");
            int page=j.getInt("page");String cursor=j.getString("cursor");if(page<1||page>100||cursor.length()>512||!cursor.matches("[A-Za-z0-9_.,:+/=-]*"))throw new IOException("Invalid feed cache");
            List<BiliFeed.Item> items=new ArrayList<>();Set<String> ids=new HashSet<>();
            for(int i=0;i<rows.length();i++){JSONArray r=rows.getJSONArray(i);String id=r.getString(0),title=r.getString(1),author=r.getString(2),url=r.getString(3),duration=r.getString(4);
                if(!id.matches("BV[0-9A-Za-z]{10}")||title.isEmpty()||title.length()>250||author.length()>250||!ids.add(id)||(!duration.isEmpty()&&!duration.matches("[0-9]{1,5}:[0-9]{2}(:[0-9]{2})?")))throw new IOException("Invalid feed row");
                items.add(new BiliFeed.Item(id,title,author,BiliFeed.cover(url),duration,r.optString(5),r.optString(6),r.optLong(7,-1),r.optString(8),r.optString(9),r.optLong(10)));
            }
            int first=Math.max(0,Math.min(j.optInt("first"),Math.max(0,items.size()-1))),top=Math.max(-10000,Math.min(10000,j.optInt("top")));
            return new Snapshot(items,cursor,page,j.optBoolean("more")&&items.size()<300,first,top,j.getLong("updated"));
        }
    }
    public static Snapshot memory(String key){
        synchronized(memory){Snapshot s=memory.get(key);if(s!=null&&s.expired(System.currentTimeMillis())){memory.remove(key);return null;}return s;}
    }
    public static void read(Context c,String key,java.util.function.Consumer<Snapshot> done){
        Context app=c.getApplicationContext();final long epoch;synchronized(memory){epoch=generation;}
        IO.execute(()->{Snapshot s=memory(key);
            if(s==null)try{
                byte[] data=readBlob(dir(app,"lists"),key,MAX_LIST_BYTES);
                if(data!=null){Snapshot candidate=Snapshot.parse(new JSONObject(new String(data,StandardCharsets.UTF_8)));if(!candidate.expired(System.currentTimeMillis()))s=candidate;}
            }catch(Exception ignored){}
            synchronized(memory){if(epoch!=generation)s=null;else{Snapshot latest=memory(key);if(latest!=null)s=latest;if(s!=null)putMemory(key,s);}}
            done.accept(s);
        });
    }
    private static void putMemory(String key,Snapshot snapshot){memory.put(key,snapshot);while(memory.size()>16)memory.remove(memory.keySet().iterator().next());}
    public static void save(Context c,String key,Snapshot snapshot){save(c,key,snapshot,epoch());}
    public static void save(Context c,String key,Snapshot snapshot,long epoch){
        if(snapshot.page<1)return;synchronized(memory){if(epoch!=generation||clearing)return;putMemory(key,snapshot);}
        Context app=c.getApplicationContext();
        IO.execute(()->{synchronized(memory){if(epoch!=generation)return;}
            try{byte[] bytes=snapshot.json().toString().getBytes(StandardCharsets.UTF_8);synchronized(DISK){if(usable(epoch)&&bytes.length<=MAX_LIST_BYTES)writeBlob(dir(app,"lists"),key,bytes,LIST_QUOTA,32);}}catch(Exception ignored){}
        });
    }
    // Reuse the same serialized I/O, atomic write, validation and LRU infrastructure.
    public static void readPlatform(Context c,String key,long epoch,java.util.function.Consumer<byte[]> done){
        Context app=c.getApplicationContext();IO.execute(()->{
            byte[] data=usable(epoch)?readBlob(dir(app,"platform-lists"),key,MAX_LIST_BYTES):null;
            done.accept(usable(epoch)?data:null);
        });
    }
    public static void savePlatform(Context c,String key,byte[] data,long epoch){
        Context app=c.getApplicationContext();IO.execute(()->{synchronized(DISK){
            if(usable(epoch)&&data.length<=MAX_LIST_BYTES)writeBlob(dir(app,"platform-lists"),key,data,LIST_QUOTA,32);
        }});
    }
    public static void removePlatform(Context c,String key){Context app=c.getApplicationContext();IO.execute(()->{synchronized(DISK){if(validKey(key))new File(dir(app,"platform-lists"),key).delete();}});}
    public static void readWeb(Context c,String key,long epoch,java.util.function.Consumer<byte[]> done){
        Context app=c.getApplicationContext();IO.execute(()->{byte[] data=usable(epoch)?readBlob(dir(app,"web-lists"),key,MAX_LIST_BYTES):null;done.accept(usable(epoch)?data:null);});
    }
    public static void saveWeb(Context c,String key,byte[] data,long epoch){
        Context app=c.getApplicationContext();IO.execute(()->{synchronized(DISK){if(usable(epoch)&&data.length<=MAX_LIST_BYTES)writeBlob(dir(app,"web-lists"),key,data,LIST_QUOTA,32);}});
    }
    public static void removeWeb(Context c,String key){Context app=c.getApplicationContext();IO.execute(()->{synchronized(DISK){if(validKey(key))new File(dir(app,"web-lists"),key).delete();}});}
    private static File dir(Context c,String type){return new File(new File(c.getCacheDir(),"explore-v1"),type);}
    private static boolean validKey(String key){return key!=null&&key.matches("[a-f0-9]{64}");}
    public static byte[] readBlob(File directory,String key,int max){
        if(!validKey(key))return null;
        synchronized(DISK){try{
            File f=new File(directory,key);long len=f.length();if(len<=0||len>max)return null;
            byte[] data=new byte[(int)len];try(DataInputStream in=new DataInputStream(new FileInputStream(f))){in.readFully(data);if(in.read()!=-1)return null;}
            f.setLastModified(System.currentTimeMillis());return data;
        }catch(Exception e){return null;}}
    }
    public static void writeBlob(File directory,String key,byte[] data,long quota,int maxFiles){
        if(!validKey(key)||data.length==0||data.length>quota)return;
        synchronized(DISK){File tmp=null;try{
            if(!directory.isDirectory()&&!directory.mkdirs())return;
            tmp=File.createTempFile("stage-",null,directory);
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);}
            File dest=new File(directory,key);try{Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(java.nio.file.AtomicMoveNotSupportedException e){Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING);}dest.setLastModified(System.currentTimeMillis());
            File[] files=directory.listFiles(f->f.isFile()&&validKey(f.getName()));if(files==null)return;
            Arrays.sort(files,Comparator.comparingLong(File::lastModified));long total=0;for(File f:files)total+=f.length();int count=files.length;
            for(File f:files){if(total<=quota&&count<=maxFiles)break;long len=f.length();if(f.delete()){total-=len;count--;}}
        }catch(Exception ignored){}finally{if(tmp!=null)tmp.delete();}}
    }
    private static File statusDir(Context c){return new File(c.getFilesDir(),"subtitle-status-v1");}
    public static byte[] subtitleStatus(Context c,String key){
        byte[] value=readBlob(statusDir(c),key,4096);
        if(value!=null)return value;
        value=readBlob(dir(c,"subtitle-status"),key,4096);
        if(value!=null)subtitleStatus(c,key,value,epoch());
        return value;
    }
    public static void subtitleStatus(Context c,String key,byte[] bytes,long epoch){synchronized(DISK){if(usable(epoch))writeBlob(statusDir(c),key,bytes,2*1024*1024,8192);}}
    public static byte[] cover(Context c,String url){return readBlob(dir(c,"covers"),CueContext.hash("cover-v1",url),1024*1024);}
    public static void cover(Context c,String url,byte[] bytes,long epoch){synchronized(DISK){if(usable(epoch)&&bytes.length<=1024*1024)writeBlob(dir(c,"covers"),CueContext.hash("cover-v1",url),bytes,COVER_QUOTA,512);}}
    public static String title(Context c,String key){byte[] bytes=readBlob(dir(c,"titles"),key,4096);return bytes==null?null:new String(bytes,StandardCharsets.UTF_8);}
    public static void title(Context c,String key,String value,long epoch){byte[] bytes=value.getBytes(StandardCharsets.UTF_8);synchronized(DISK){if(usable(epoch)&&bytes.length<=4096)writeBlob(dir(c,"titles"),key,bytes,TITLE_QUOTA,1024);}}
    private static void erase(File f){File[] children=f.listFiles();if(children!=null)for(File child:children)erase(child);f.delete();}
    public static long bytes(Context c){return size(new File(c.getCacheDir(),"explore-v1"))+size(statusDir(c));}
    private static long size(File f){if(f.isFile())return f.length();File[] entries=f.listFiles();long n=0;if(entries!=null)for(File e:entries)n+=size(e);return n;}
    public static void clearLists(Context c){
        StreamCache.clear();
        Context app=c.getApplicationContext();synchronized(memory){generation++;memory.clear();}
        app.getSharedPreferences("feed_nav",0).edit().clear().apply();
        IO.execute(()->{synchronized(DISK){erase(dir(app,"lists"));erase(dir(app,"subtitle-status"));}});AppEvents.publish(AppEvents.Change.FEED_CACHE);
    }
    static synchronized void clearAll(Context c){
        StreamCache.clear();
        Context app=c.getApplicationContext();synchronized(memory){generation++;clearing=true;memory.clear();}
        app.getSharedPreferences("feed_nav",0).edit().clear().apply();
        TitleRepository.clear();FeedCovers.clearMemory();
        try{IO.submit(()->{synchronized(DISK){erase(new File(app.getCacheDir(),"explore-v1"));erase(statusDir(app));}}).get();}catch(InterruptedException e){Thread.currentThread().interrupt();}catch(ExecutionException ignored){}finally{synchronized(memory){clearing=false;}}
        AppEvents.publish(AppEvents.Change.FEED_CACHE);
    }
}

