package io.nmd29.wvttsbridge.history_storage;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

/** Shared decoded thumbnail cache across Explore and Related; disk bytes survive dialog dismissal. */
public final class FeedCovers {
    private static final int MEMORY_LIMIT=8*1024*1024;
    private static final LruCache<String,Bitmap> MEMORY=new LruCache<String,Bitmap>(MEMORY_LIMIT){
        protected int sizeOf(String k,Bitmap v){return v.getByteCount();}
    };
    public static Bitmap get(String key){return MEMORY.get(key);}
    public static synchronized void put(String key,Bitmap bmp,long epoch){if(FeedCache.usable(epoch))MEMORY.put(key,bmp);}
    static synchronized void clearMemory(){MEMORY.evictAll();}
    /** Release only cache references; visible views may still own the same immutable bitmap. */
    public static synchronized void trimMemory(boolean critical){
        if(critical)MEMORY.evictAll();
        else MEMORY.trimToSize(MEMORY_LIMIT/2);
    }
    public static Bitmap decode(byte[] bytes){
        if(bytes==null||bytes.length==0||bytes.length>1024*1024)return null;
        try{
            BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);
            if(o.outWidth<=0||o.outHeight<=0||o.outWidth>8192||o.outHeight>8192)return null;
            o.inJustDecodeBounds=false;o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>480)o.inSampleSize*=2;
            return BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);
        }catch(RuntimeException e){return null;}
    }
    public static Bitmap read(Context c,String url,long epoch){if(!FeedCache.usable(epoch))return null;Bitmap bmp=get(url);if(bmp!=null)return bmp;bmp=decode(FeedCache.cover(c,url));if(bmp!=null)put(url,bmp,epoch);return FeedCache.usable(epoch)?bmp:null;}
    public static Bitmap store(Context c,String url,byte[] data,long epoch){if(!FeedCache.usable(epoch))return null;Bitmap bmp=decode(data);if(bmp!=null){put(url,bmp,epoch);FeedCache.cover(c,url,data,epoch);}return FeedCache.usable(epoch)?bmp:null;}
}
