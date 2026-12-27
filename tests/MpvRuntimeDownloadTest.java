package io.nmd29.wvttsbridge.runtime;
import java.io.*;
import java.nio.file.*;

public final class MpvRuntimeDownloadTest {
    public static void main(String[] args)throws Exception{
        if(!MpvRuntimeDownload.URL.equals("https://github.com/abdallahmehiz/mpv-android/releases/download/v0.2.1/mpv-android-lib-v0.2.1.aar"))throw new AssertionError("GitHub primary");
        if(!MpvRuntimeDownload.FALLBACK_URL.startsWith("https://repo.maven.apache.org/maven2/"))throw new AssertionError("Maven fallback");
        if(!MpvRuntimeDownload.validRange("bytes 3068016-22267095/81120729",MpvRuntimeDownload.SIZE))throw new AssertionError();
        if(MpvRuntimeDownload.validRange("bytes 0-22267095/81120729",MpvRuntimeDownload.SIZE))throw new AssertionError();
        if(MpvRuntimeDownload.validRange("bytes 3068016-22267095/81120729",99))throw new AssertionError();
        File dir=Files.createTempDirectory("mpv-online-test").toFile(), slice=new File(dir,"slice");
        try(RandomAccessFile aar=new RandomAccessFile(args[0],"r");OutputStream out=new FileOutputStream(slice)){
            aar.seek(MpvRuntimeDownload.START);byte[] b=new byte[65536];long left=MpvRuntimeDownload.SIZE;while(left>0){int n=aar.read(b,0,(int)Math.min(left,b.length));if(n<0)throw new EOFException();out.write(b,0,n);left-=n;}
        }
        File verified=new File(dir,"verified-slice");
        try(InputStream in=new FileInputStream(slice);OutputStream out=new FileOutputStream(verified)){MpvRuntimeDownload.receive(in,out,new PiperCatalog.Job(),null);}
        File target=new File(dir,MpvRuntimePack.ID);
        try(InputStream in=new FileInputStream(verified)){MpvRuntimePack.install(in,target,true,()->{});}
        MpvRuntimePack.verify(target);
        if(!MpvRuntimePack.available(target)||MpvRuntimePack.bytes(target)<=40000000)throw new AssertionError();
        try(RandomAccessFile f=new RandomAccessFile(slice,"rw")){f.seek(100);int b=f.read();f.seek(100);f.write(b^1);}
        try(InputStream in=new FileInputStream(slice)){try{MpvRuntimeDownload.receive(in,new ByteArrayOutputStream(),new PiperCatalog.Job(),null);throw new AssertionError("tampered range accepted");}catch(IOException expected){}}
        PiperCatalog.Job canceled=new PiperCatalog.Job();canceled.cancel();
        try(InputStream in=new FileInputStream(verified)){try{MpvRuntimeDownload.receive(in,new ByteArrayOutputStream(),canceled,null);throw new AssertionError("cancel ignored");}catch(IOException expected){}}
        MpvRuntimePack.delete(target);if(MpvRuntimePack.available(target)||target.exists())throw new AssertionError();
        System.out.println("PASS verified upstream ARM64 byte range, pinned upstream libraries, tamper rejection, cancellation and deletion");
    }
}
