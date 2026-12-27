package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.shared.MediaClock;
import android.content.Context;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Explicit opt-in reporting; never uploads guest/legacy history or deletes remote rows. */
final class HistorySync {
    private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(4),new ThreadPoolExecutor.DiscardOldestPolicy());
    static void pull(Context c,boolean manual,Consumer<String> result){
        final long restoreBefore=manual?System.currentTimeMillis():0;
        Context app=c.getApplicationContext();String session=BiliAccountStore.feedScope(app);
        new Thread(()->{try{
            String scope=HistoryRepository.scope(app);
            if(!session.equals(BiliAccountStore.feedScope(app))||!BiliAccountStore.exists(app))throw new java.io.IOException("Chưa đăng nhập");
            try(BiliHistoryApi api=new BiliHistoryApi(BiliAccountStore.read(app))){
                java.util.List<WatchEntry> rows=api.recent();
                if(!session.equals(BiliAccountStore.feedScope(app)))throw new java.io.IOException("Tài khoản đã đổi");
                int stored=HistoryRepository.merge(app,scope,rows,restoreBefore);result.accept("Đã đồng bộ "+stored+"/"+rows.size()+" video gần đây");
            }
        }catch(Exception e){result.accept("Không đồng bộ được · "+e.getClass().getSimpleName());}},"history-pull").start();
    }
    static void report(Context c,HistoryMedia media,WatchEntry e){
        Context app=c.getApplicationContext();if(media.isX()||!HistoryRepository.syncEnabled(app)||!BiliAccountStore.exists(app)||e.position<1)return;
        String session=BiliAccountStore.feedScope(app);
        IO.execute(()->{
            for(int attempt=0;attempt<2;attempt++){
                if(!eligible(app,media,e,session))return;
                try(BiliHistoryApi api=new BiliHistoryApi(BiliAccountStore.read(app))){
                    if(!eligible(app,media,e,session))return;
                    api.report(e,media.bvid());BridgeLog.add("Lịch sử Bilibili · đã gửi "+MediaClock.format((long)e.position));return;
                }catch(BiliHistoryApi.Rejected err){
                    BridgeLog.add("Lịch sử Bilibili · "+err.status);return;
                }catch(java.io.IOException err){
                    if(attempt==0)continue;
                    BridgeLog.add("Lịch sử Bilibili · lỗi mạng · "+err.getClass().getSimpleName());
                }catch(Exception err){BridgeLog.add("Lịch sử Bilibili · "+err.getClass().getSimpleName());return;}
            }
        });
    }
    private static boolean eligible(Context c,HistoryMedia media,WatchEntry e,String session){
        return HistoryRepository.enabled(c)&&HistoryRepository.syncEnabled(c)&&session.equals(BiliAccountStore.feedScope(c))
            &&media.historyScope().equals(HistoryRepository.scope(c))&&HistoryRepository.isLatest(c,media.historyScope(),e);
    }
}
