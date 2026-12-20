package io.nmd29.wvttsbridge;
import java.io.File;
/** Only the old disk range cache can be removed. No relay or range reader remains. */
final class LegacyVideoCache {
    static long bytes(File dir){File[] files=dir.listFiles();long n=0;if(files!=null)for(File f:files)if(f.isFile())n+=f.length();return n;}
    static void clear(File dir){File[] files=dir.listFiles();if(files!=null)for(File f:files)if(f.isFile())f.delete();dir.delete();}
}
