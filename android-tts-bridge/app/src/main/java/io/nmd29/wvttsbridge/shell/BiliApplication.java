package io.nmd29.wvttsbridge.shell;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.infrastructure.CrashLog;
import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.history_storage.LegacyVideoCache;
import io.nmd29.wvttsbridge.runtime.ModelMemory;
import io.nmd29.wvttsbridge.runtime.PiperRuntime;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.history_storage.StorageInventory;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleCache;
import io.nmd29.wvttsbridge.subtitle_asr.AsrSegmentCache;
import io.nmd29.wvttsbridge.narration.TtsChoices;
public final class BiliApplication extends android.app.Application {
    @Override public void onCreate(){super.onCreate();com.google.android.material.color.DynamicColors.applyToActivitiesIfAvailable(this);BridgeLog.init(this);CrashLog.install(this);BridgeLog.add("BiliDub · khởi động");
        new Thread(()->{LegacyVideoCache.clear(new java.io.File(getCacheDir(),"video-ranges"));TtsChoices.prefs(this).edit().remove("videoCacheMB").remove("mpvBufferMB").apply();new SubtitleCache(new java.io.File(getCacheDir(),"raw-subtitles")).trim(new AndroidPreferenceStore(this).get(PreferenceStore.SUBTITLE_CACHE_MB));DiskCache.get(this).migrateAudio();AsrSegmentCache.migrate(this);StorageInventory.clean(this);DiskCache.get(this).trim();DiskCache.get(this).compactTranslation();},"cache-migration").start();}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);
        if(level==android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL||level>=android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE){PiperRuntime.trimMemory("trim "+level);ModelMemory.trimIdle();}
    }
    @Override public void onLowMemory(){super.onLowMemory();PiperRuntime.trimMemory("low-memory");ModelMemory.trimIdle();}
}


