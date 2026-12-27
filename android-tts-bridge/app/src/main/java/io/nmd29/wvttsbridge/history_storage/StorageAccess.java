package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.subtitle_asr.AsrSegmentCache;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleCache;

import android.content.Context;
import java.io.File;

/** Storage operations shared by settings surfaces; destructive actions are explicitly scoped. */
final class StorageAccess {
    private final Context app;
    private final DiskCache disk;
    private final SubtitleCache subtitles;
    private final PreferenceStore preferences;
    StorageAccess(Context context){
        app=context.getApplicationContext();disk=DiskCache.get(app);
        subtitles=new SubtitleCache(new File(app.getCacheDir(),"raw-subtitles"));
        preferences=new AndroidPreferenceStore(app);
    }
    StorageInventory.Snapshot snapshot(){disk.migrateAudio();return StorageInventory.snapshot(app);}
    void clearAudio(){disk.clearAudio();}
    void clearSamples(){disk.clearSamples();}
    void clearFeeds(){FeedCache.clearAll(app);}
    void clearSubtitles(){subtitles.clear();}
    void clearAsr(){AsrSegmentCache.clear(app);}
    void clearTranslation(){disk.clearTranslation();}
    boolean compactTranslation(){return disk.compactTranslation();}
    void clearLog(){BridgeLog.clear();}
    long migrateAudio(){return disk.migrateAudio();}
    long cleanTemporary(){return StorageInventory.clean(app);}
    int audioLimit(){return preferences.get(PreferenceStore.AUDIO_CACHE_MB);}
    void setAudioLimit(int mb){preferences.edit().put(PreferenceStore.AUDIO_CACHE_MB,mb).apply();}
    void trim(){disk.trim();subtitles.trim(preferences.get(PreferenceStore.SUBTITLE_CACHE_MB));}
}
