package io.nmd29.wvttsbridge.shell;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.infrastructure.CrashLog;
import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.history_storage.FeedCovers;
import io.nmd29.wvttsbridge.runtime.ModelMemory;
import io.nmd29.wvttsbridge.runtime.PiperRuntime;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.history_storage.StorageInventory;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleCache;
import io.nmd29.wvttsbridge.subtitle_asr.AsrSegmentCache;
public final class BiliApplication extends android.app.Application {
    @Override public void onCreate(){super.onCreate();com.google.android.material.color.DynamicColors.applyToActivitiesIfAvailable(this);BridgeLog.init(this);CrashLog.install(this);BridgeLog.add("BiliDub · khởi động");
        // Preserve retired video-range files and saved buffer preferences; MPV ignores them.
        new Thread(()->{new SubtitleCache(new java.io.File(getCacheDir(),"raw-subtitles")).trim(new AndroidPreferenceStore(this).get(PreferenceStore.SUBTITLE_CACHE_MB));DiskCache.get(this).migrateAudio();AsrSegmentCache.migrate(this);StorageInventory.clean(this);DiskCache.get(this).trim();DiskCache.get(this).compactTranslation();},"cache-migration").start();}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);
        boolean critical=level==android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL||level>=android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE;
        if(critical){FeedCovers.trimMemory(true);PiperRuntime.trimMemory("trim "+level);ModelMemory.trimOnPressure();}
        else if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)FeedCovers.trimMemory(false);
    }
    @Override public void onLowMemory(){super.onLowMemory();FeedCovers.trimMemory(true);PiperRuntime.trimMemory("low-memory");ModelMemory.trimOnPressure();}
}


