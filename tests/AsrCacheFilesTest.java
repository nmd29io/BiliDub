package io.nmd29.wvttsbridge.subtitle_asr;
import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;

final class AsrCacheFilesTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    static void put(File dir,String name,String text)throws Exception{
        dir.mkdirs();Files.write(new File(dir,name).toPath(),text.getBytes(StandardCharsets.UTF_8));
    }
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("asr-cache-migration").toFile();
        File old=new File(root,"cache/asr-segments-v1"),saved=new File(root,"files/asr-segments-v1");
        String window="a".repeat(64),marker="b".repeat(64);
        put(old,window,"window data");put(old,marker,"marker data");
        check(AsrCacheFiles.migrate(old,saved).equals(saved),"persistent location");
        check(new File(saved,window).isFile()&&new File(saved,marker).isFile(),"old window and marker retained");
        put(old,window,"window data");put(old,"c".repeat(64),"second window");
        AsrCacheFiles.migrate(old,saved);
        check(!new File(old,window).exists()&&new File(saved,"c".repeat(64)).isFile(),"interrupted migration idempotent");
        put(old,marker,"older duplicate");
        AsrCacheFiles.migrate(old,saved);
        check(Files.readString(new File(saved,marker).toPath()).equals("marker data"),"do not overwrite persistent data");
        check(new File(old,marker).isFile(),"retain conflicting legacy copy");
        AsrCacheFiles.clear(saved);AsrCacheFiles.clear(old);
        check(!new File(saved,window).exists()&&!new File(old,marker).exists(),"explicit clear removes both stores");
        System.out.println("PASS ASR window and marker migration, repeats, conflicts, explicit clear");
    }
}
