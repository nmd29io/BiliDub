package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.infrastructure.HomePanel;
import android.app.Activity;
import android.os.SystemClock;
import org.json.JSONArray;
public final class TranslationTest {
    public static final java.util.concurrent.atomic.AtomicBoolean busy=new java.util.concurrent.atomic.AtomicBoolean();
    public static void run(Activity a,HomePanel home){
        home.translationMessage("Đang thử dịch…");run(a,home::translationMessage);
    }
    public static void run(Activity a,java.util.function.Consumer<String> resultCallback){
        if(!busy.compareAndSet(false,true)){resultCallback.accept("Đang có một lần thử dịch khác");return;}
        new Thread(()->{Softsub test=null;String message;long start=SystemClock.elapsedRealtime();
            try{Settings cfg=Settings.load(a.getFilesDir());if(!cfg.translate)throw new IllegalStateException("Bộ dịch đang tắt");test=new Softsub(cfg,cfg.isApi()?ApiSecret.read(a,cfg):"",(id,text,current)->io.nmd29.wvttsbridge.runtime.TranslationModels.translate(a,id,text,current));String result=test.first("zh",new JSONArray().put("你好，谢谢你。"));message=cfg.translationLabel()+(!cfg.isOffline()&&(cfg.isApi()?cfg.apiDoh:cfg.stvDoh)?" · DNS Cloudflare":"")+" · "+(SystemClock.elapsedRealtime()-start)+" ms\n"+result;}
            catch(Exception e){message="Lỗi thử dịch · "+(SystemClock.elapsedRealtime()-start)+" ms · "+Softsub.reason(e);}
            finally{if(test!=null)test.stop();busy.set(false);}
            final String result=message;BridgeLog.add(result);a.runOnUiThread(()->{if(!a.isDestroyed()&&!a.isFinishing())resultCallback.accept(result);});
        },"translation-test").start();
    }
}
