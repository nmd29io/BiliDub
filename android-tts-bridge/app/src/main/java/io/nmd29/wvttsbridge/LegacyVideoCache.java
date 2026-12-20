package io.nmd29.wvttsbridge;
import java.io.File;
/** Upgrade cleanup only: obsolete range files, never MPV's active buffer. */
final class LegacyVideoCache {
    static void clear(File dir){
        File[] files=dir.listFiles();
        if(files!=null)for(File f:files)if(f.isFile())f.delete();
        dir.delete();
    }
}
