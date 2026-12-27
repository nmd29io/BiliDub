package io.nmd29.wvttsbridge.runtime;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class PiperNativeRuntimeTest {
    public static void main(String[] args)throws Exception{
        Map<String,PiperNativePack.Entry> manifest;
        try(InputStream in=new FileInputStream(args[0])){manifest=PiperNativePack.manifest(in);}
        File root=Files.createTempDirectory("piper-native-test").toFile();
        File local=new File(root,"local"),online=new File(root,"online");
        try{
            try(InputStream in=new FileInputStream(args[1])){PiperNativePack.install(in,local,manifest,new PiperCatalog.Job());}
            PiperNativePack.verify(local,manifest);
            if(!PiperNativePack.valid(local,manifest))throw new AssertionError("pack");
            if(new File(local,"assets/espeak-ng-data/ru_dict").exists())throw new AssertionError("omitted dictionary");
            long total=0;
            try(RandomAccessFile apk=new RandomAccessFile(args[2],"r");PiperNativePack.Installer installer=new PiperNativePack.Installer(online,manifest)){
                for(PiperNativeDownload.Range range:PiperNativeDownload.RANGES){
                    if(!PiperNativeDownload.validRange(range,"bytes "+range.start+"-"+range.end+"/"+PiperNativeDownload.APK_SIZE,range.size()))throw new AssertionError("range");
                    apk.seek(range.start);byte[] bytes=new byte[(int)range.size()];apk.readFully(bytes);ByteArrayOutputStream out=new ByteArrayOutputStream();
                    PiperNativeDownload.receive(range,new ByteArrayInputStream(bytes),out,new PiperCatalog.Job(),null);
                    installer.add(new ByteArrayInputStream(out.toByteArray()),()->{});total+=range.size();
                }
                installer.commit();
            }
            if(total!=PiperNativeDownload.TOTAL||!PiperNativePack.valid(online,manifest))throw new AssertionError("online");
            if(PiperNativePack.safe("assets/espeak-ng-data/../../secret")||PiperNativePack.safe("anything"))throw new AssertionError("safe path");
            System.out.println("PASS Piper compact ZIP, exact official APK ranges, all 382 pinned payload hashes and retained eSpeak data");
        }finally{PiperNativePack.erase(root);}
    }
}
