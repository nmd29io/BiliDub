package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.playback.PlaybackService;
import io.nmd29.wvttsbridge.catalog.XSessionStore;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.List;
import java.util.function.*;
public final class StoreHistoryAccess implements HistoryAccess {
    private final Context app;private final boolean x;
    public StoreHistoryAccess(Context c,boolean x){app=c.getApplicationContext();this.x=x;}
    public boolean signedIn(){return x?XSessionStore.present(app):BiliAccountStore.exists(app);}
    public boolean canSync(){return !x&&HistoryRepository.syncEnabled(app)&&BiliAccountStore.exists(app);}
    public String session(){return x?"device-x":BiliAccountStore.feedScope(app);}
    public String scope(boolean device){return device?HistoryRepository.LOCAL:HistoryRepository.mediaScope(app,x);}
    public long revision(){return HistoryRepository.prefs(app).getLong("revision",0);}
    public AutoCloseable observe(Runnable changed){
        SharedPreferences prefs=HistoryRepository.prefs(app);
        SharedPreferences.OnSharedPreferenceChangeListener listener=(p,k)->changed.run();
        prefs.registerOnSharedPreferenceChangeListener(listener);return ()->prefs.unregisterOnSharedPreferenceChangeListener(listener);
    }
    public void read(String requested,BiConsumer<String,List<WatchEntry>> result,Consumer<RuntimeException> failure){
        HistoryRecorder.afterPending(()->{try{String scope=requested==null?scope(false):requested;result.accept(scope,HistoryViewModel.platform(HistoryRepository.entries(app,scope),x));}catch(RuntimeException e){failure.accept(e);}});
    }
    public void delete(String scope,WatchEntry item){HistoryRecorder.afterPending(()->HistoryRepository.delete(app,item,scope,PlaybackService::currentMedia));}
    public void clear(String scope){HistoryRecorder.afterPending(()->HistoryRepository.clearPlatform(app,scope,x,PlaybackService::currentMedia));}
    public void pull(boolean manual,Consumer<String> result){if(canSync())HistorySync.pull(app,manual,result);else result.accept("Không đồng bộ được · Chưa đăng nhập Bilibili");}
}
