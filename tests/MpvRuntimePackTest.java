package io.nmd29.wvttsbridge.runtime;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
public final class MpvRuntimePackTest {
    public static void main(String[] args)throws Exception {
        File pack=new File(args[0]);File dir=Files.createTempDirectory("mpv-pack-test").toFile();
        File target=new File(dir,MpvRuntimePack.ID);
        File bad=new File(dir,"bad.zip");
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(bad))){z.putNextEntry(new ZipEntry("../evil"));z.write(0);z.closeEntry();}
        try(InputStream in=new FileInputStream(bad)){try{MpvRuntimePack.install(in,target);throw new AssertionError("accepted untrusted entry");}catch(IOException expected){}}
        if(target.exists()||new File(dir.getParentFile(),"evil").exists())throw new AssertionError("unsafe install");
        try(InputStream in=new FileInputStream(pack)){MpvRuntimePack.install(in,target);}
        if(!MpvRuntimePack.available(target))throw new AssertionError("not installed");
        MpvRuntimePack.verify(target);
        try(InputStream in=new FileInputStream(bad)){MpvRuntimePack.install(in,target);}
        MpvRuntimePack.verify(target);
        System.out.println("PASS pinned pack import, path traversal rejection, integrity, existing runtime retention");
    }
}
