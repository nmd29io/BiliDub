package io.nmd29.wvttsbridge;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.*;
import android.widget.ImageView;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;

/** All screens share two workers, decoded/disk cache and one flight per URL/epoch. */
final class CoverLoader {
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final ExecutorService IO=new ThreadPoolExecutor(2,2,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64));
    private static final OkHttpClient HTTP=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(12,TimeUnit.SECONDS).build();
    private static final Map<String,List<WeakReference<ImageView>>> pending=new HashMap<>();
    private static final LinkedHashMap<String,Long> failed=new LinkedHashMap<>();
    static void bind(ImageView v,String raw,long epoch){
        String url=BiliFeed.cover(raw),key=epoch+":"+url;
        if(key.equals(v.getTag())&&v.getDrawable()!=null)return;
        v.setTag(key);v.setImageDrawable(null);
        if(url.isEmpty()||!FeedCache.usable(epoch))return;
        Bitmap hit=FeedCovers.get(url);if(hit!=null){v.setImageBitmap(hit);return;}
        Long fail=failed.get(key);if(fail!=null&&SystemClock.elapsedRealtime()-fail<30000)return;
        List<WeakReference<ImageView>> list=pending.get(key);if(list!=null){for(WeakReference<ImageView> ref:list)if(ref.get()==v)return;if(list.size()<64)list.add(new WeakReference<>(v));return;}
        list=new ArrayList<>();list.add(new WeakReference<>(v));pending.put(key,list);
        Context app=v.getContext().getApplicationContext();
        try{IO.execute(()->{
            Bitmap bitmap=FeedCovers.read(app,url,epoch);
            if(bitmap==null&&FeedCache.usable(epoch))try(Response r=HTTP.newCall(new Request.Builder().url(url).header("Referer","https://www.bilibili.com/").build()).execute()){
                ResponseBody b=r.body();if(r.isSuccessful()&&b!=null&&!b.source().request(1048577L))bitmap=FeedCovers.store(app,url,b.bytes(),epoch);
            }catch(Exception ignored){}
            Bitmap result=bitmap;UI.post(()->{List<WeakReference<ImageView>> refs=pending.remove(key);if(refs==null||!FeedCache.usable(epoch))return;
                if(result==null){failed.put(key,SystemClock.elapsedRealtime());while(failed.size()>128)failed.remove(failed.keySet().iterator().next());return;}
                for(WeakReference<ImageView> ref:refs){ImageView img=ref.get();if(img!=null&&key.equals(img.getTag()))img.setImageBitmap(result);}
            });
        });}catch(RejectedExecutionException e){pending.remove(key);}
    }
}
