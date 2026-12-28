package io.nmd29.wvttsbridge.subtitle_asr;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Preserve existing hashed ASR windows/markers when moving out of Android's reclaimable cache. */
final class AsrCacheFiles {
    static final String DIRECTORY="asr-segments-v1";
    private AsrCacheFiles(){}
    static boolean entry(File f){return f.isFile()&&f.getName().matches("[a-f0-9]{64}");}
    static File migrate(File legacy,File persistent){
        if(!legacy.isDirectory())return persistent;
        // Normally both directories are on the same private app filesystem.
        if(!persistent.exists()&&legacy.renameTo(persistent))return persistent;
        if(!persistent.isDirectory()&&!persistent.mkdirs())return legacy;
        File[] files=legacy.listFiles(AsrCacheFiles::entry);
        if(files==null)return persistent;
        for(File from:files){
            File to=new File(persistent,from.getName());
            try{
                if(to.exists()){
                    // Never replace an already committed newer window; identical copies can be removed.
                    if(to.length()<=32*1024&&to.length()==from.length()&&java.util.Arrays.equals(Files.readAllBytes(to.toPath()),Files.readAllBytes(from.toPath())))from.delete();
                    continue;
                }
                try{Files.move(from.toPath(),to.toPath(),StandardCopyOption.ATOMIC_MOVE);}
                catch(IOException e){
                    File tmp=File.createTempFile("stage-",null,persistent);
                    try{
                        Files.copy(from.toPath(),tmp.toPath(),StandardCopyOption.REPLACE_EXISTING);
                        tmp.setLastModified(from.lastModified());
                        Files.move(tmp.toPath(),to.toPath());
                        from.delete();
                    }finally{tmp.delete();}
                }
            }catch(IOException ignored){/* retain the old file for a later retry */}
        }
        legacy.delete();
        return persistent;
    }
    static void clear(File dir){File[] files=dir.listFiles();if(files!=null)for(File f:files)if(f.isFile())f.delete();}
}
