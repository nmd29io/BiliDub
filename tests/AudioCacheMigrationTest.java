package io.nmd29.wvttsbridge.history_storage;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;

public final class AudioCacheMigrationTest {
    static final String T="a".repeat(64)+".wav",S="piper-sample-"+"b".repeat(64)+".wav",C="c".repeat(64)+".wav",D="d".repeat(64)+".wav",E="e".repeat(64)+".wav";
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static File wav(File dir,String name,int value,long time)throws Exception{
        File f=new File(dir,name);byte[] bytes=new byte[48];System.arraycopy("RIFF".getBytes(),0,bytes,0,4);System.arraycopy("WAVE".getBytes(),0,bytes,8,4);bytes[44]=(byte)value;Files.write(f.toPath(),bytes);Files.setLastModifiedTime(f.toPath(),FileTime.fromMillis(time));return f;
    }
    static int value(File dir,String name)throws Exception{return Files.readAllBytes(new File(dir,name).toPath())[44];}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("audio-migration-test");
        try{
            File old=root.resolve("files/tts-cache-v1").toFile(),now=root.resolve("cache/tts-cache-v1").toFile();
            check(old.mkdirs()&&now.getParentFile().mkdirs(),"setup");
            long t=1700000000000L;
            wav(old,T,1,t);wav(old,S,2,t);Files.writeString(new File(old,S+".json").toPath(),"{\"sample\":\"test\"}");
            check(AudioCacheMigration.migrate(old,now)>0&&!old.exists(),"initial directory migration");
            check(value(now,T)==1&&value(now,S)==2&&new File(now,S+".json").isFile(),"WAV and metadata preserved");
            check(new File(now,T).lastModified()==t,"LRU time retained");
            check(old.mkdirs(),"recreate old");
            wav(old,T,3,t-1000);wav(old,S,4,t+1000);
            wav(old,C,5,t);Files.writeString(new File(now,C).toPath(),"bad");
            wav(old,D,6,t);check(new File(now,D).mkdir(),"obstruct target");
            wav(old,E,7,t);Files.writeString(new File(old,"unknown.txt").toPath(),"keep");
            AudioCacheMigration.migrate(old,now);
            check(value(now,T)==1&&value(now,S)==4,"newer valid copy retained");
            check(value(now,C)==5&&value(now,E)==7,"replace invalid and migrate missing");
            check(new File(old,D).isFile()&&new File(old,"unknown.txt").isFile(),"failure and unknown file retained");
            check(AudioCacheMigration.migrate(old,now)==0,"idempotent failure");
            check(new File(now,D).delete(),"unblock");
            check(AudioCacheMigration.migrate(old,now)>0&&value(now,D)==6,"retry");
            check(AudioCacheMigration.migrate(old,now)==0&&new File(old,"unknown.txt").isFile(),"idempotent success");
            System.out.println("AudioCacheMigrationTest OK");
        }finally{try(var files=Files.walk(root)){for(Path f:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(f);}}
    }
}
