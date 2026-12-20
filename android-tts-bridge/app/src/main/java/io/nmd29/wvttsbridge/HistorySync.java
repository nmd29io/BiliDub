package io.nmd29.wvttsbridge;
import android.content.Context;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Explicit opt-in reporting; never uploads guest/legacy history or deletes remote rows. */
final class HistorySync {
    private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(4),new ThreadPoolExecutor.DiscardOldestPolicy());
    static void pull(Context c,Consumer<String> result){
        Context app=c.getApplicationContext();String session=BiliAccountStore.feedScope(app);
        new Thread(()->{try{
            String scope=HistoryRepository.scope(app);
            if(!session.equals(BiliAccountStore.feedScope(app))||!BiliAccountStore.exists(app))throw new java.io.IOException("Chưa đăng nhập");
            try(BiliHistoryApi api=new BiliHistoryApi(BiliAccountStore.read(app))){
                java.util.List<WatchEntry> rows=api.recent();
                if(!session.equals(BiliAccountStore.feedScope(app)))throw new java.io.IOException("Tài khoản đã đổi");
                HistoryRepository.merge(app,scope,rows);result.accept("Đã đồng bộ "+rows.size()+" video gần đây");
            }
        }catch(Exception e){result.accept("Không đồng bộ được · "+e.getClass().getSimpleName());}},"history-pull").start();
    }
    static void report(Context c,NativeMedia media,WatchEntry e){
        Context app=c.getApplicationContext();if(!HistoryRepository.syncEnabled(app)||!BiliAccountStore.exists(app)||e.position<=0)return;
        String session=BiliAccountStore.feedScope(app);
        IO.execute(()->{if(!HistoryRepository.enabled(app)||!HistoryRepository.syncEnabled(app)||!session.equals(BiliAccountStore.feedScope(app))||!media.historyScope.equals(HistoryRepository.scope(app))||!HistoryRepository.isLatest(app,media.historyScope,e))return;
            try(BiliHistoryApi api=new BiliHistoryApi(BiliAccountStore.read(app))){if(session.equals(BiliAccountStore.feedScope(app)))api.report(e);}
            catch(Exception err){BridgeLog.add("Lịch sử Bilibili · chưa gửi được tiến độ");}
        });
    }
}
