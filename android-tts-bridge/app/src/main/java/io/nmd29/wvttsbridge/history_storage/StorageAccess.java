package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.subtitle_asr.SubtitleCache;

import android.content.Context;
import java.io.File;

/** Storage operations shared by settings surfaces; destructive actions are explicitly scoped. */
final class StorageAccess {
    private final Context app;
    private final DiskCache disk;
    private final SubtitleCache subtitles;
    StorageAccess(Context context){
        app=context.getApplicationContext();disk=DiskCache.get(app);
        subtitles=new SubtitleCache(new File(app.getCacheDir(),"raw-subtitles"));
    }
    StorageInventory.Snapshot snapshot(){return StorageInventory.snapshot(app);}
    /** Only disposable caches, never user data, downloaded models or persistent ASR/translation results. */
    String clearCache(){
        if(!io.nmd29.wvttsbridge.runtime.RuntimeAccess.beginMutation(io.nmd29.wvttsbridge.playback.PlaybackService.playbackInUse()))return "Đóng video trước khi xóa cache";
        try{disk.clearAudio();disk.clearSamples();FeedCache.clearAll(app);subtitles.clear();return "Đã xóa cache";}
        finally{io.nmd29.wvttsbridge.runtime.RuntimeAccess.endMutation();}
    }
}
