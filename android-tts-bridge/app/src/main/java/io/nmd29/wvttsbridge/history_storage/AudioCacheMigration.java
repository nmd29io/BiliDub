package io.nmd29.wvttsbridge.history_storage;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

/** Idempotent migration of disposable audio files. Never delete the source before the destination is committed. */
final class AudioCacheMigration {
    static final String DIRECTORY="tts-cache-v1";
    private static boolean regular(File f){return f.isFile()&&!Files.isSymbolicLink(f.toPath());}
    private static boolean recognized(String n){return n.matches("(?:[a-f0-9]{64}\\.wav|piper-sample-[a-f0-9]{64}\\.wav(?:\\.json)?)");}
    static boolean valid(File file){
        if(!regular(file))return false;
        if(file.getName().endsWith(".json"))return file.length()>0&&file.length()<=16384;
        if(file.length()<44||file.length()>8L*1024*1024)return false;
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            byte[] h=new byte[12];in.readFully(h);
            return h[0]=='R'&&h[1]=='I'&&h[2]=='F'&&h[3]=='F'&&h[8]=='W'&&h[9]=='A'&&h[10]=='V'&&h[11]=='E';
        }catch(IOException e){return false;}
    }
    static long migrate(File legacy,File current){
        if(!legacy.isDirectory()||Files.isSymbolicLink(legacy.toPath())||Files.isSymbolicLink(current.toPath()))return 0;
        File[] items=legacy.listFiles();
        if(items==null)return 0;
        if(!current.exists()&&Arrays.stream(items).allMatch(f->regular(f)&&recognized(f.getName()))){
            long size=0;for(File f:items)size+=f.length();
            if(legacy.renameTo(current))return size;
        }
        if(!current.isDirectory()&&!current.mkdirs())return 0;
        long moved=0;
        // WAVs before sidecars, so an interruption never makes a metadata-only sample available.
        Arrays.sort(items,(a,b)->Boolean.compare(a.getName().endsWith(".json"),b.getName().endsWith(".json")));
        for(File src:items){
            if(!regular(src)||!recognized(src.getName()))continue;
            File dst=new File(current,src.getName());
            if(Files.isSymbolicLink(dst.toPath())||dst.exists()&&!dst.isFile())continue;
            long size=src.length();
            if(valid(dst)&&(!valid(src)||dst.lastModified()>=src.lastModified())){
                if(src.delete())moved+=size;
                continue;
            }
            if(dst.exists()&&!valid(src))continue;
            if(move(src,dst))moved+=size;
        }
        legacy.delete(); // only succeeds when empty, preserving unknown/unmigrated files
        return moved;
    }
    private static boolean move(File src,File dst){
        try{
            long time=src.lastModified();
            // Private filesDir/cacheDir normally share a filesystem.
            try{Files.move(src.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);dst.setLastModified(time);return true;}
            catch(IOException ignored){}
            // A different filesystem or missing atomic move support: copy, sync and publish from the target directory first.
            File stage=File.createTempFile("audio-migration-",".tmp",dst.getParentFile());
            try{
                try(InputStream in=new FileInputStream(src);FileOutputStream out=new FileOutputStream(stage)){
                    byte[] buf=new byte[65536];int count;while((count=in.read(buf))!=-1)out.write(buf,0,count);out.getFD().sync();
                }
                if(stage.length()!=src.length())return false;
                stage.setLastModified(time);
                try{Files.move(stage.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
                catch(AtomicMoveNotSupportedException e){Files.move(stage.toPath(),dst.toPath(),StandardCopyOption.REPLACE_EXISTING);}
                return src.delete();
            }finally{stage.delete();}
        }catch(IOException|SecurityException ignored){return false;}
    }
}
