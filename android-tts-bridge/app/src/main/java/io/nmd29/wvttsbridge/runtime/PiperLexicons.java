package io.nmd29.wvttsbridge.runtime;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Optional dictionaries from the same bundled eSpeak release. Only known, verified bytes are accepted. */
final class PiperLexicons {
    static final String[] NAMES={"ru_dict","fo_dict","ps_dict"};
    private static final int[] SIZES={9079506,5715836,2683082};
    private static final String[] SHA={
        "e87b6829ddec864d14cc69d84761b53e4705a3ed3f8d3f5477bca9e49c408691",
        "395a8bf57695aa905f5234dec0042d8eb65924d6a3ae6a818a3daeafe4296769",
        "f69a59499a293e98d5936b0a3105a905da2c19880f20d209d25a3c44fab2b2b3"};
    static String missing(File data,String voice){
        String base=voice==null?"":voice.toLowerCase(Locale.ROOT).split("[-_+]",2)[0];
        for(String name:NAMES)if(name.equals(base+"_dict")&&!new File(data,name).isFile())return name;
        return "";
    }
    static boolean complete(File data){
        for(int i=0;i<NAMES.length;i++)if(new File(data,NAMES[i]).length()!=SIZES[i])return false;
        return true;
    }
    static void install(InputStream source,File data)throws Exception {
        File stage=new File(data,".lexicon-stage");
        PiperModels.erase(stage);if(!stage.mkdir())throw new IOException("Không tạo được thư mục từ điển");
        Set<String> done=new HashSet<>();
        try{
            try(ZipInputStream zip=new ZipInputStream(source)){
                for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                    String n=e.getName();int i=Arrays.asList(NAMES).indexOf(n);
                    if(i<0||e.isDirectory()||!done.add(n))throw new IOException("Gói từ điển không đúng định dạng");
                    MessageDigest digest=MessageDigest.getInstance("SHA-256");
                    int count=0;byte[] buf=new byte[65536];
                    try(OutputStream out=new FileOutputStream(new File(stage,n))){
                        for(int len;(len=zip.read(buf))!=-1;){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();count+=len;if(count>SIZES[i])throw new IOException("Từ điển quá lớn");digest.update(buf,0,len);out.write(buf,0,len);}
                    }
                    StringBuilder hash=new StringBuilder();for(byte b:digest.digest())hash.append(String.format(Locale.ROOT,"%02x",b&255));
                    if(count!=SIZES[i]||!SHA[i].equals(hash.toString()))throw new IOException("Từ điển không khớp phiên bản");
                    zip.closeEntry();
                }
            }
            if(done.size()!=NAMES.length)throw new IOException("Thiếu từ điển");
            for(String n:NAMES)Files.move(new File(stage,n).toPath(),new File(data,n).toPath(),StandardCopyOption.REPLACE_EXISTING);
        }finally{PiperModels.erase(stage);}
    }
}
