package io.nmd29.wvttsbridge;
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
final class CoverLoader {
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final ExecutorService IO=new ThreadPoolExecutor(2,2,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64));
    private static final OkHttpClient HTTP=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(12,TimeUnit.SECONDS).build();
    private static final Map<String,List<Consumer<Bitmap>>> pending=new HashMap<>();
    private static final LinkedHashMap<String,Long> failed=new LinkedHashMap<>();
    static void bind(ImageView v,String raw,long epoch){
        String url=BiliFeed.cover(raw),key=epoch+":"+url;
        if(key.equals(v.getTag())&&v.getDrawable()!=null)return;
        v.animate().cancel();v.setAlpha(1);v.setTag(key);v.setImageDrawable(null);
        WeakReference<ImageView> ref=new WeakReference<>(v);
        final boolean[] synchronous={true};
        load(v.getContext(),url,epoch,bitmap->{ImageView img=ref.get();if(img!=null&&key.equals(img.getTag())&&bitmap!=null){
            img.animate().cancel();img.setImageBitmap(bitmap);
            if(!synchronous[0]&&img.isShown()&&NativeMotion.enabled()){img.setAlpha(0);img.animate().alpha(1).setDuration(120).start();}else img.setAlpha(1);
        }});synchronous[0]=false;
    }
    /** Main-thread API: all callbacks are delivered on main, including cache hits. */
    static void load(Context context,String raw,long epoch,Consumer<Bitmap> result){
        String url=BiliFeed.cover(raw),key=epoch+":"+url;
        if(url.isEmpty()||!FeedCache.usable(epoch)){result.accept(null);return;}
        Bitmap hit=FeedCovers.get(url);if(hit!=null){result.accept(hit);return;}
        Long fail=failed.get(key);if(fail!=null&&SystemClock.elapsedRealtime()-fail<30000){result.accept(null);return;}
        List<Consumer<Bitmap>> list=pending.get(key);
        if(list!=null){if(list.size()<64)list.add(result);else result.accept(null);return;}
        list=new ArrayList<>();list.add(result);pending.put(key,list);
        Context app=context.getApplicationContext();
        try{IO.execute(()->{
            Bitmap bitmap=FeedCovers.read(app,url,epoch);
            if(bitmap==null&&FeedCache.usable(epoch))try(Response r=HTTP.newCall(new Request.Builder().url(url).header("Referer","https://www.bilibili.com/").build()).execute()){
                ResponseBody b=r.body();if(r.isSuccessful()&&b!=null&&!b.source().request(1048577L))bitmap=FeedCovers.store(app,url,b.bytes(),epoch);
            }catch(Exception ignored){}
            Bitmap decoded=bitmap;UI.post(()->{List<Consumer<Bitmap>> callbacks=pending.remove(key);if(callbacks==null)return;
                Bitmap value=FeedCache.usable(epoch)?decoded:null;
                if(value==null&&FeedCache.usable(epoch)){failed.put(key,SystemClock.elapsedRealtime());while(failed.size()>128)failed.remove(failed.keySet().iterator().next());}
                for(Consumer<Bitmap> callback:callbacks)callback.accept(value);
            });
        });}catch(RejectedExecutionException e){pending.remove(key);result.accept(null);}
    }
}
