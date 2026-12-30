package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.catalog.BiliFeed;
import io.nmd29.wvttsbridge.catalog.WebSource;
import io.nmd29.wvttsbridge.catalog.WebVideoMetadata;
import io.nmd29.wvttsbridge.catalog.XMetadata;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.*;
import android.widget.ImageView;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import okhttp3.*;

/** All screens and MediaSession share two workers, decoded/disk cache and one flight per URL/epoch. */
public final class CoverLoader {
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final ExecutorService IO=workers();
    private static ExecutorService workers(){
        ThreadPoolExecutor pool=new ThreadPoolExecutor(2,2,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64));
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
    private static final OkHttpClient HTTP=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(12,TimeUnit.SECONDS).build();
    private static final Map<String,List<Consumer<Bitmap>>> pending=new HashMap<>();
    private static final LinkedHashMap<String,Long> failed=new LinkedHashMap<>();
    private static final Map<ImageView,Object> bindings=new WeakHashMap<>();
    // Request a small CDN variant; cache remains keyed by the validated original URL.
    private static String validated(String raw){
        String x=XMetadata.cover(raw);return x.isEmpty()?BiliFeed.cover(raw):x;
    }
    static String thumbnailUrl(String url){
        HttpUrl u=HttpUrl.parse(url);
        if(u==null)return url;
        if("pbs.twimg.com".equalsIgnoreCase(u.host()))return u.newBuilder().setQueryParameter("name","small").build().toString();
        return u.newBuilder().encodedPath(CoverPath.thumbnail(u.encodedPath())).build().toString();
    }
    public static void bind(ImageView v,String raw){bind(v,raw,FeedCache.epoch());}
    public static void bindCachedBili(ImageView v,String raw){v.setTag(null);v.setImageBitmap(FeedCovers.get(BiliFeed.cover(raw)));}
    public static void bind(ImageView v,String raw,long epoch){bind(v,raw,epoch,false);}
    public static void bindWeb(ImageView v,String raw,long epoch){bind(v,raw,epoch,true);}
    private static void bind(ImageView v,String raw,long epoch,boolean web){
        String url=web?WebVideoMetadata.publicLink(raw,raw):validated(raw),key=epoch+":"+url;
        if(key.equals(v.getTag())&&(v.getDrawable()!=null||bindings.containsKey(v)))return;
        v.setTag(key);v.setImageDrawable(null);
        Object token=new Object();bindings.put(v,token);
        bindAttempt(new WeakReference<>(v),url,key,epoch,token,0,web);
    }
    private static void bindAttempt(WeakReference<ImageView> ref,String url,String key,long epoch,Object token,int attempt,boolean web){
        ImageView v=ref.get();
        if(v==null||!key.equals(v.getTag())||bindings.get(v)!=token)return;
        if(!FeedCache.usable(epoch)||url.isEmpty()||(attempt>0&&!v.isAttachedToWindow())){bindings.remove(v);return;}
        load(v.getContext(),url,epoch,web,bitmap->{
            ImageView img=ref.get();
            if(img==null||!key.equals(img.getTag())||bindings.get(img)!=token)return;
            if(bitmap!=null){bindings.remove(img);img.setImageBitmap(bitmap);}
            else if(attempt==0&&FeedCache.usable(epoch))UI.postDelayed(()->bindAttempt(ref,url,key,epoch,token,1,web),1500);
            else bindings.remove(img);
        });
    }
    /** Main-thread API: all callbacks are delivered on main, including cache hits. */
    public static void load(Context context,String raw,long epoch,Consumer<Bitmap> result){load(context,raw,epoch,false,result);}
    private static void load(Context context,String raw,long epoch,boolean web,Consumer<Bitmap> result){
        String url=web?WebVideoMetadata.publicLink(raw,raw):validated(raw),key=epoch+":"+url;
        if(url.isEmpty()||!FeedCache.usable(epoch)){result.accept(null);return;}
        Bitmap hit=FeedCovers.get(url);if(hit!=null){result.accept(hit);return;}
        Long fail=failed.get(key);if(fail!=null&&SystemClock.elapsedRealtime()-fail<1000){result.accept(null);return;}
        List<Consumer<Bitmap>> list=pending.get(key);
        if(list!=null){if(list.size()<64)list.add(result);else result.accept(null);return;}
        list=new ArrayList<>();list.add(result);pending.put(key,list);
        Context app=context.getApplicationContext();
        try{IO.execute(()->{
            Bitmap bitmap=FeedCovers.read(app,url,epoch);
            if(bitmap==null&&FeedCache.usable(epoch)){
                String thumb=web?url:thumbnailUrl(url);
                bitmap=fetch(app,thumb,url,epoch,web);
                if(bitmap==null&&!thumb.equals(url)&&FeedCache.usable(epoch))bitmap=fetch(app,url,url,epoch,web);
            }
            Bitmap decoded=bitmap;UI.post(()->{List<Consumer<Bitmap>> callbacks=pending.remove(key);if(callbacks==null)return;
                Bitmap value=FeedCache.usable(epoch)?decoded:null;
                if(value==null&&FeedCache.usable(epoch)){failed.put(key,SystemClock.elapsedRealtime());while(failed.size()>128)failed.remove(failed.keySet().iterator().next());}
                if(value!=null)failed.remove(key);
                for(Consumer<Bitmap> callback:callbacks)callback.accept(value);
            });
        });}catch(RejectedExecutionException e){pending.remove(key);result.accept(null);}
    }
    private static Bitmap fetch(Context app,String request,String key,long epoch,boolean web){
        Request.Builder bld=new Request.Builder().url(request);
        if(!web&&XMetadata.cover(key).isEmpty())bld.header("Referer","https://www.bilibili.com/");
        try(Response r=(web?WebSource.HTTP:HTTP).newCall(bld.build()).execute()){
            ResponseBody b=r.body();
            if(r.isSuccessful()&&b!=null&&!b.source().request(1048577L))return FeedCovers.store(app,key,b.bytes(),epoch);
        }catch(Exception ignored){}
        return null;
    }
}
