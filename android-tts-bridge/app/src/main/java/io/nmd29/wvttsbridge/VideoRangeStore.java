package io.nmd29.wvttsbridge;
import java.io.*;
import java.util.*;

/** Exact byte ranges only. Atomic publication, no URLs or cookies in filenames. */
final class VideoRangeStore {
    private static long generation;
    static final int MAX=4*1024*1024;
    final File dir;
    final long limit;
    private final long epoch;
    VideoRangeStore(File dir,long limit){
        this.dir=dir;this.limit=limit;
        synchronized(VideoRangeStore.class){epoch=generation;trim(dir,limit);}
    }
    static synchronized long bytes(File dir){
        File[] files=dir.listFiles();long n=0;
        if(files!=null)for(File f:files)if(f.isFile())n+=f.length();
        return n;
    }
    static synchronized void resize(File dir,long limit){generation++;trim(dir,limit);}
    static synchronized void clear(File dir){generation++;trim(dir,0);}
    static synchronized void trim(File dir,long limit){
        File[] files=dir.listFiles();if(files==null)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));
        long total=bytes(dir);
        for(File f:files){
            long n=f.length();
            if((total>limit||limit==0||f.getName().endsWith(".tmp"))&&f.delete())total-=n;
        }
    }
    static final class Hit {
        final String range;final byte[] data;
        Hit(String r,byte[] b){range=r;data=b;}
    }
    static boolean valid(String requested,String actual,long length){
        if(length<=0||length>MAX||actual==null||!actual.matches("bytes [0-9]+-[0-9]+/[0-9]+")||!requested.matches("bytes=[0-9]+-[0-9]*"))return false;
        try{
            String[] parts=actual.substring(6).split("[-/]");
            long start=Long.parseLong(parts[0]),end=Long.parseLong(parts[1]),size=Long.parseLong(parts[2]);
            String[] target=requested.substring(6).split("-", -1);
            long last=target[1].isEmpty()?size-1:Math.min(size-1,Long.parseLong(target[1]));
            return start==Long.parseLong(target[0])&&end==last&&end<size&&end-start+1==length;
        }catch(NumberFormatException e){return false;}
    }
    Hit read(String key,String range){
        synchronized(VideoRangeStore.class){
            if(epoch!=generation)return null;
            File f=new File(dir,CueContext.hash(key,range));
            if(!f.isFile())return null;
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
                String r=in.readUTF();int n=in.readInt();
                if(!valid(range,r,n))throw new IOException();
                byte[] data=new byte[n];in.readFully(data);
                if(in.read()!=-1)throw new IOException();
                f.setLastModified(System.currentTimeMillis());return new Hit(r,data);
            }catch(IOException e){f.delete();return null;}
        }
    }
    void write(String key,String range,String actual,byte[] data){
        if(!valid(range,actual,data.length)||data.length+128>limit)return;
        synchronized(VideoRangeStore.class){
            if(epoch!=generation)return;
            if(!dir.isDirectory()&&!dir.mkdirs())return;
            File target=new File(dir,CueContext.hash(key,range)),tmp=new File(dir,target.getName()+".tmp");
            try{
                try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))){
                    out.writeUTF(actual);out.writeInt(data.length);out.write(data);
                }
                if(tmp.renameTo(target))trim(dir,limit);
            }catch(IOException ignored){}finally{tmp.delete();}
        }
    }
}
