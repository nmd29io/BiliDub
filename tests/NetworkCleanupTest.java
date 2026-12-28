package io.nmd29.wvttsbridge.infrastructure;

import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.narration.Softsub;
import io.nmd29.wvttsbridge.narration.TranslationContextTest;
import okhttp3.*;
import org.json.*;
import java.lang.reflect.Proxy;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

final class NetworkCleanupTest {
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        Thread caller=Thread.currentThread();CountDownLatch began=new CountDownLatch(1),release=new CountDownLatch(1),done=new CountDownLatch(1);
        AtomicReference<Thread> cancelling=new AtomicReference<>();
        Call fake=(Call)Proxy.newProxyInstance(Call.class.getClassLoader(),new Class<?>[]{Call.class},(p,m,a)->{
            if(m.getName().equals("cancel")){cancelling.set(Thread.currentThread());began.countDown();release.await(2,TimeUnit.SECONDS);done.countDown();}
            return null;
        });
        NetworkCleanup.cancel(fake);
        check(began.await(2,TimeUnit.SECONDS)&&cancelling.get()!=caller,"cancel must not use caller/UI thread");
        check(done.getCount()==1,"caller must return while TLS cancellation is blocked");release.countDown();check(done.await(2,TimeUnit.SECONDS),"cleanup completes");
        // The old call is cancelled, but the next request can run normally on the same client.
        CountDownLatch oldStarted=new CountDownLatch(1);AtomicInteger calls=new AtomicInteger();
        OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{
            if(calls.incrementAndGet()==1){
                oldStarted.countDown();long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
                while(!chain.call().isCanceled()&&System.nanoTime()<until){try{Thread.sleep(10);}catch(InterruptedException e){throw new java.io.InterruptedIOException();}}
                if(chain.call().isCanceled())throw new java.io.IOException("cancelled");
                throw new AssertionError("call not cancelled");
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(ResponseBody.create(MediaType.parse("application/json"),"{\"choices\":[{\"message\":{\"content\":\"[0] Xin chào\"}}]}")).build();
        }).build();
        Settings cfg=TranslationContextTest.config("custom","modern","test",true);
        Softsub s=new Softsub(cfg,client,"");AtomicBoolean rejected=new AtomicBoolean();
        Thread task=new Thread(()->{try{s.titles(new JSONArray().put("旧"));}catch(Exception e){rejected.set(e instanceof java.io.InterruptedIOException);}});
        task.start();check(oldStarted.await(2,TimeUnit.SECONDS),"old request started");
        s.cancelPending();task.join(4000);check(!task.isAlive()&&rejected.get(),"cancelled old request");
        check(s.titles(new JSONArray().put("新")).getString(0).equals("Xin chào"),"new generation unaffected");
        s.stop();System.out.println("PASS off-caller socket cancel and reused translator generation isolation");
    }
}

