package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import org.json.JSONObject;

/** Owns one cancellable API resolution and transfers its service session exactly once. */
final class MediaOpenCoordinator implements AutoCloseable {
    interface Listener { void available(String session); void failed(Exception error); }
    private final Activity host;
    private final SessionTrace trace;
    private final Listener listener;
    private volatile boolean canceled;
    private volatile BiliSource resolver;
    private volatile SubtitlePrefetch subtitlePrefetch;
    private volatile XSource xResolver;
    private volatile String session;
    private volatile double position;
    double position(){return position;}
    private boolean held,transferred,openingLease;
    final long started=SystemClock.elapsedRealtime();

    MediaOpenCoordinator(Activity host,Listener listener){this.host=host;this.listener=listener;trace=TtsChoices.prefs(host).getBoolean(SessionTrace.PREF,false)?new SessionTrace(true,SystemClock::elapsedRealtime,android.os.Process::getElapsedCpuTime,BridgeLog::add):SessionTrace.OFF;}
    static void open(Activity from,String raw,double startAt){
        Class<?> target=MpvRuntime.usable(from)?MainActivity.class:RuntimeManagerActivity.class;
        Intent intent=new Intent(from,target).putExtra("raw",raw);
        if(startAt>=0)intent.putExtra("resumeAt",startAt);
        from.startActivity(intent);
        from.overridePendingTransition(0,0);
    }
    static boolean platform(String raw){if(XSource.identity(raw)!=null)return true;try{BiliSource.shareUrl(raw);return true;}catch(Exception e){return false;}}
    static void validate(String raw)throws Exception{if(!platform(raw)&&WebStreamResolver.clean(raw).isEmpty())throw new java.io.IOException("Chỉ hỗ trợ link Bilibili, X hoặc web HTTPS công khai");}
    void start(String raw,double requested){
        try{
            validate(raw);if(!RuntimeAccess.beginOpen())throw new java.io.IOException("Đang thay đổi runtime · thử lại sau");openingLease=true;PlaybackService.acquireUse();held=true;
            host.startForegroundService(new Intent(host,PlaybackService.class));
            final int preference=TtsChoices.prefs(host).getInt("videoQuality",StreamQuality.AUTO);
            final boolean xLowQuality=TtsChoices.prefs(host).getBoolean("xLowQuality",false);
            final boolean web=!platform(raw);final WebStreamResolver.Prepared prepared=web?WebStreamResolver.prepared(raw):null;
            if(web&&prepared==null)throw new java.io.IOException("Web · cần chọn lại luồng công khai");
            BiliSource source=web?null:new BiliSource(host,trace);resolver=source;
            new Thread(()->{
                boolean adopted=false;SubtitlePrefetch prefetch=null;
                try{
                    String scope=BiliAccountStore.feedScope(host);long generation=StreamCache.epoch();
                    String qualityScope=scope+":qn="+StreamQuality.requestQn(preference);
                    boolean x=XSource.identity(raw)!=null;
                    if(!x&&!web){prefetch=new SubtitlePrefetch(host,scope,trace);subtitlePrefetch=prefetch;}
                    if(canceled)return;
                    JSONObject data=x||web?null:StreamCache.get(qualityScope,raw,System.currentTimeMillis());
                    if(web){data=prepared.payload();}
                    else if(x){
                        String xScope=XSessionStore.scope(host);
                        XSession xSession=XSessionStore.read(host);
                        try(XSource xs=new XSource(xSession)){xResolver=xs;if(canceled)return;data=xs.resolve(raw,xLowQuality);}finally{xResolver=null;}
                        if(!xScope.equals(XSessionStore.scope(host)))throw new java.io.IOException("X · tài khoản đã thay đổi");
                    }
                    else if(data==null){data=source.resolveMedia(raw,step->BridgeLog.add("Mở video · "+step),preference,prefetch::start);
                        if(!canceled&&scope.equals(BiliAccountStore.feedScope(host))){StreamCache.put(qualityScope,raw,data,System.currentTimeMillis(),generation);trace.inc(SessionTrace.Count.STREAM_WRITE);}
                    }else{trace.inc(SessionTrace.Count.STREAM_HIT);BridgeLog.add("Mở video · dùng stream cache");prefetch.start(data,"");}
                    trace.resolved();BridgeLog.add("Mở video · stream sẵn sàng sau "+(SystemClock.elapsedRealtime()-started)+" ms");
                    if(!x&&!web&&!scope.equals(BiliAccountStore.feedScope(host)))throw new java.io.IOException("Tài khoản đã thay đổi");
                    if(canceled)return;
                    if(!PlaybackService.awaitReady(()->canceled,6000)){if(canceled)return;throw new java.io.IOException("Trình phát chưa sẵn sàng");}
                    // Wait for the old session's final history write before accepting replacement.
                    java.util.concurrent.CountDownLatch history=new java.util.concurrent.CountDownLatch(1);
                    HistoryRecorder.afterPending(history::countDown);
                    if(!history.await(3,java.util.concurrent.TimeUnit.SECONDS)){if(canceled)return;throw new java.io.IOException("Chưa đóng được lịch sử phiên trước");}
                    if(canceled)return;
                    String accepted=PlaybackService.acceptShared(data,()->canceled,trace,prefetch);
                    adopted=true;
                    NativeMedia current=PlaybackService.currentMedia();
                    position=requested>=0?requested:current!=null&&accepted.equals(current.id)
                        ?HistoryRepository.resumePosition(host.getApplicationContext(),current):0;
                    session=accepted;
                    if(canceled){PlaybackService.closeMedia(session);return;}
                    if(current!=null&&accepted.equals(current.id))HistoryRepository.opened(host.getApplicationContext(),current,position);
                    trace.handoff();BridgeLog.add("Mở video · bàn giao phiên phát sau "+(SystemClock.elapsedRealtime()-started)+" ms");
                    host.runOnUiThread(()->{if(!canceled)listener.available(session);});
                }catch(Exception e){if(!canceled){trace.finish("open-error");BridgeLog.add("Mở video · không mở được phiên · "+e.getClass().getSimpleName());BridgeLog.flushNow();}host.runOnUiThread(()->{if(!canceled){release();listener.failed(e);}});}
                finally{if(source!=null)source.close();if(!adopted&&prefetch!=null)prefetch.close();}
            },"bili-open-media").start();
        }catch(Exception e){trace.finish("open-error");release();listener.failed(e);}
    }
    String session(){return session;}
    void transfer(){transferred=true;release();}
    private void release(){if(held){held=false;PlaybackService.releaseUse();}if(openingLease){openingLease=false;RuntimeAccess.endOpen();}}
    @Override public void close(){
        canceled=true;PlaybackService.wakeOpenWaiters();BiliSource source=resolver;if(source!=null)source.close();XSource xs=xResolver;if(xs!=null)xs.close();
        if(!transferred){SubtitlePrefetch sub=subtitlePrefetch;if(sub!=null)sub.close();if(session!=null)PlaybackService.closeMedia(session);trace.finish("open-cancel");if(trace.enabled())BridgeLog.flushNow();}
        release();
    }
}
