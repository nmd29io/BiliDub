package io.nmd29.wvttsbridge;
import android.app.Activity;
import android.os.SystemClock;
import org.json.JSONArray;
final class TranslationTest {
    static final java.util.concurrent.atomic.AtomicBoolean busy=new java.util.concurrent.atomic.AtomicBoolean();
    static void run(Activity a,HomePanel home){
        home.translationMessage("Đang thử dịch…");run(a,home::translationMessage);
    }
    static void run(Activity a,java.util.function.Consumer<String> resultCallback){
        if(!busy.compareAndSet(false,true)){resultCallback.accept("Đang có một lần thử dịch khác");return;}
        new Thread(()->{Softsub test=null;String message;long start=SystemClock.elapsedRealtime();
            try{Settings cfg=Settings.load(a.getFilesDir());if(!cfg.translate)throw new IllegalStateException("Bộ dịch đang tắt");test=new Softsub(cfg,"custom".equals(cfg.provider)?ApiSecret.read(a,cfg.customUrl):"");String result=test.first("zh",new JSONArray().put("你好，谢谢你。"));message=cfg.translationLabel()+("stv".equals(cfg.provider)&&cfg.stvDoh?" · DNS Cloudflare":"")+" · "+(SystemClock.elapsedRealtime()-start)+" ms\n"+result;}
            catch(Exception e){message="Lỗi thử dịch · "+(SystemClock.elapsedRealtime()-start)+" ms · "+Softsub.reason(e);}
            finally{if(test!=null)test.stop();busy.set(false);}
            final String result=message;BridgeLog.add(result);a.runOnUiThread(()->{if(!a.isDestroyed()&&!a.isFinishing())resultCallback.accept(result);});
        },"translation-test").start();
    }
}
