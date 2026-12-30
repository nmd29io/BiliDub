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
    static void scopedTransport()throws Exception{
        CountDownLatch started=new CountDownLatch(2),release=new CountDownLatch(1);
        OkHttpClient transport=new OkHttpClient.Builder().followRedirects(false).callTimeout(5,TimeUnit.SECONDS)
            .addInterceptor(chain->{
                started.countDown();
                try{
                    long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
                    while(!chain.call().isCanceled()&&!release.await(10,TimeUnit.MILLISECONDS)&&System.nanoTime()<until){}
                    if(chain.call().isCanceled())throw new java.io.IOException("cancelled");
                    return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body(ResponseBody.create(MediaType.parse("text/plain"),"OK")).build();
                }catch(InterruptedException e){throw new java.io.InterruptedIOException();}
            }).build();
        OkHttpClient old=NetworkCleanup.scopedClient(transport),next=NetworkCleanup.scopedClient(transport);
        check(old.connectionPool()==next.connectionPool()&&next.connectionPool()==transport.connectionPool(),"same transport pool");
        check(old.dispatcher()!=next.dispatcher()&&old.dispatcher()!=transport.dispatcher(),"independent cancellation");
        check(!old.followRedirects()&&!next.followRedirects()&&old.callTimeoutMillis()==transport.callTimeoutMillis(),"transport policy preserved");
        Call first=old.newCall(new Request.Builder().url("https://example.test/old").build());
        Call second=next.newCall(new Request.Builder().url("https://example.test/next").build());
        AtomicBoolean firstCancelled=new AtomicBoolean(),secondSucceeded=new AtomicBoolean();
        Thread a=new Thread(()->{try(Response ignored=first.execute()){}catch(java.io.IOException e){firstCancelled.set(first.isCanceled());}});
        Thread b=new Thread(()->{try(Response response=second.execute()){secondSucceeded.set(response.isSuccessful());}catch(Exception ignored){}});
        a.start();b.start();
        try{
            check(started.await(2,TimeUnit.SECONDS),"both scopes active");
            NetworkCleanup.closeRetainingPool(old,first);
            a.join(3000);
            check(!a.isAlive()&&firstCancelled.get(),"retired scope cancelled");
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(1);
            while(!old.dispatcher().executorService().isShutdown()&&System.nanoTime()<deadline)Thread.sleep(5);
            check(old.dispatcher().executorService().isShutdown()&&!second.isCanceled()&&!next.dispatcher().executorService().isShutdown(),"other active scope unaffected by cleanup");
            release.countDown();b.join(3000);
            check(!b.isAlive()&&secondSucceeded.get(),"other request completes");
        }finally{release.countDown();NetworkCleanup.closeRetainingPool(next,second);a.join(5000);b.join(5000);}
    }
    static void redaction(){
        String[] samples={"ordinary message","multiple\nlines\r\n", "HTTPS://example.test/private?token=secret more",
            "https://example.test/private", "Cookie: session-value", "Authorization=Bearer secret", "SESSDATA=secret; next",
            "password=secret, sign=secret2", "Bearer secret", "a".repeat(64), "x".repeat(300)};
        for(String raw:samples){
            String expected=raw.replaceAll("[\\r\\n]+"," ").replaceAll("(?i)https?://\\S+","[URL]")
                .replaceAll("(?i)\\b(?:cookie|authorization)\\s*[:=].*","[credential]")
                .replaceAll("(?i)\\b(?:SESSDATA|bili_jct|DedeUserID|api[_ -]?key|access[_ -]?token|refresh[_ -]?token|password|sign)\\s*[:=]\\s*[^\\s;,]+","[credential]")
                .replaceAll("(?i)\\bbearer\\s+\\S+","[credential]")
                .replaceAll("(?i)\\b[a-f0-9]{64}\\b","[token]");
            check(BridgeLog.redact(raw).equals(expected.substring(0,Math.min(240,expected.length()))),"redaction parity");
            String shortError=raw.replaceAll("https?://\\S+","[URL]");
            check(BridgeLog.shortError(raw).equals(shortError.substring(0,Math.min(160,shortError.length()))),"error parity");
        }
        check(BridgeLog.shortError(null).isEmpty(),"null error");
    }
    public static void main(String[] args)throws Exception{
        redaction();
        scopedTransport();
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
        s.stop();System.out.println("PASS redaction parity, shared-pool scope isolation, off-caller socket cancel and reused translator generation isolation");
    }
}

