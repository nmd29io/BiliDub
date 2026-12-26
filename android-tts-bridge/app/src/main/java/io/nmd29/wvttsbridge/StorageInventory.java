package io.nmd29.wvttsbridge;

import android.content.Context;
import java.io.File;
import java.nio.file.Files;
import java.util.*;

/** Read-only inventory plus opt-in/startup cleanup of explicitly recognized abandoned transfer files. */
final class StorageInventory {
    private static final long AGE=24L*60*60*1000;
    private static final String UUID="[a-fA-F0-9-]{32,36}";
    static long bytes(File f){
        if(f==null||Files.isSymbolicLink(f.toPath()))return 0;
        if(f.isFile())return f.length();
        long n=0;File[] list=f.listFiles();if(list!=null)for(File x:list)n+=bytes(x);return n;
    }
    private static long newest(File f){
        if(Files.isSymbolicLink(f.toPath()))return Long.MAX_VALUE;
        long n=f.lastModified();File[] children=f.listFiles();if(children!=null)for(File x:children)n=Math.max(n,newest(x));return n;
    }
    private static File[] children(File f){File[] all=f.listFiles();return all==null?new File[0]:all;}
    private static boolean runtimeTemp(String name,String base){return name.matches(java.util.regex.Pattern.quote(base)+"\\.(?:stage|old|deleted)-"+UUID);}
    private static boolean temp(File f,File files,File cache){
        String n=f.getName();File parent=f.getParentFile();
        if(files.equals(parent))return runtimeTemp(n,MpvRuntimePack.ID)||runtimeTemp(n,PiperNativePack.ID)||"piper-espeak-stage".equals(n)||"settings.tmp".equals(n)||"piperhub-vi.json.tmp".equals(n)||"nghitts-vi.json.tmp".equals(n);
        if(new File(files,"piper-models").equals(parent)||new File(files,"asr-models").equals(parent))return n.matches("tmp-"+UUID);
        if(new File(files,"asr-runtime-"+AsrRuntime.VERSION).equals(parent))return n.matches("sherpa-[0-9]+\\.(?:aar|so)");
        if(new File(files,"tts-cache-v1").equals(parent))return n.endsWith(".tmp")||n.endsWith(".new");
        if(cache.equals(parent))return n.matches("(?:mpv-arm64-|piper-range-)[0-9]+\\.part")||n.matches("(?:tts-|tts-preview-|piper-sample-)[0-9]+\\.wav");
        return false;
    }
    private static List<File> candidates(Context c){
        File files=c.getFilesDir(),cache=c.getCacheDir();List<File> out=new ArrayList<>();
        for(File dir:new File[]{files,cache,new File(files,"asr-models"),new File(files,"piper-models"),new File(files,"asr-runtime-"+AsrRuntime.VERSION),new File(files,"tts-cache-v1")}){
            if(Files.isSymbolicLink(dir.toPath()))continue;
            for(File f:children(dir))if(!Files.isSymbolicLink(f.toPath())&&temp(f,files,cache))out.add(f);
        }
        return out;
    }
    static long temporaryBytes(Context c){long n=0;for(File f:candidates(c))n+=bytes(f);return n;}
    /** Only old known temporary files. Preserve backups if no verified installed runtime remains. */
    private static boolean safe(Context c,File f,long now){
        if(newest(f)<=0||now-newest(f)<AGE)return false;
        String n=f.getName();
        if(runtimeTemp(n,MpvRuntimePack.ID)&&!n.contains(".deleted-"))return MpvRuntimePack.available(MpvRuntime.directory(c));
        if(runtimeTemp(n,PiperNativePack.ID)&&!n.contains(".deleted-"))return PiperNativePack.available(c);
        // A completed stage or model could be recoverable; don't erase it automatically.
        if(new File(f,".complete").exists()||new File(f,"verified").exists())return false;
        if("settings.tmp".equals(n)&&!new File(c.getFilesDir(),"settings.json").isFile())return false;
        return true;
    }
    private static void erase(File f){if(Files.isSymbolicLink(f.toPath()))return;for(File x:children(f))erase(x);f.delete();}
    static synchronized long clean(Context c){
        if(PlaybackService.playbackInUse())return 0;
        long n=0,now=System.currentTimeMillis();
        for(File f:candidates(c))if(safe(c,f,now)){long before=bytes(f);erase(f);n+=Math.max(0,before-bytes(f));}
        return n;
    }
    static long database(Context c,String name){
        File db=c.getDatabasePath(name);long n=bytes(db);
        for(String suffix:new String[]{"-wal","-shm","-journal"})n+=bytes(new File(db.getPath()+suffix));
        return n;
    }
    static String report(Context c){
        File files=c.getFilesDir(),cache=c.getCacheDir(),root=c.getDataDir();
        StringBuilder b=new StringBuilder();
        long total=bytes(root),cacheTotal=bytes(cache)+bytes(c.getCodeCacheDir());
        add(b,"Dữ liệu nội bộ (không gồm cache)",Math.max(0,total-cacheTotal));add(b,"Cache Android (gồm code cache)",cacheTotal);
        b.append("\nDữ liệu lâu dài\n");
        add(b,"MPV runtime",bytes(MpvRuntime.directory(c)));add(b,"Piper runtime",bytes(PiperNativePack.directory(c)));
        add(b,"Sherpa runtime",bytes(new File(files,"asr-runtime-"+AsrRuntime.VERSION)));
        add(b,"Model ASR (gồm cả tải dở)",bytes(new File(files,"asr-models")));add(b,"Model Piper (gồm cả tải dở)",bytes(new File(files,"piper-models")));
        // Only compare hashes already recorded by the existing Piper installer. No rehash of large ONNX files on UI.
        Map<String,String> seen=new HashMap<>();int duplicate=0;
        for(PiperModels.Model model:PiperModels.list(c))try{
            File sha=new File(model.model.getParentFile(),"sha256.txt");
            if(!sha.isFile()||sha.length()>128)continue;
            String hash=PiperConfig.read(sha).trim();if(!hash.matches("[a-f0-9]{64}"))continue;
            String key=CueContext.hash(hash,PiperModels.configKey(model.config));
            if(seen.putIfAbsent(key,model.id)!=null)duplicate++;
        }catch(Exception ignored){}
        if(duplicate>0)b.append("Model Piper có hash/config trùng: ").append(duplicate).append(" (giữ nguyên, không tự xóa)\n");
        add(b,"eSpeak riêng",bytes(new File(files,"piper-espeak-0295dce")));
        add(b,"TTS và mẫu Piper (file thực)",bytes(new File(files,"tts-cache-v1")));
        add(b,"Bản dịch (DB + journal/WAL)",database(c,"translations-v1.db"));
        add(b,"Lịch sử (DB + journal/WAL)",database(c,"watch-history-v2.db"));
        add(b,"Cài đặt, phiên đăng nhập",bytes(new File(root,"shared_prefs"))+bytes(new File(files,"settings.json")));
        add(b,"Nhật ký",bytes(new File(files,"bridge-log-v1.txt"))+bytes(new File(files,"previous-java-crash.txt")));
        b.append("\nCache\n");
        File explore=new File(cache,"explore-v1");
        add(b,"Bilibili · danh sách",bytes(new File(explore,"lists")));add(b,"X / thư viện · danh sách",bytes(new File(explore,"platform-lists")));
        add(b,"Thumbnail dùng chung",bytes(new File(explore,"covers")));add(b,"Dịch tiêu đề",bytes(new File(explore,"titles")));
        add(b,"Phụ đề gốc",bytes(new File(cache,"raw-subtitles")));add(b,"Kết quả ASR",bytes(new File(cache,"asr-segments-v1")));add(b,"MPV cache",bytes(new File(cache,"mpv")));
        add(b,"WebView (nếu có)",bytes(new File(root,"app_webview")));
        b.append("\nFile tạm nhận diện được (đã tính trong tổng)\n");add(b,"Tải dở / runtime cũ / file tạm",temporaryBytes(c));
        b.append("\nChi tiết thư mục cấp đầu\n");
        for(File f:children(root))if(f.isDirectory()&&!Files.isSymbolicLink(f.toPath()))add(b,f.getName()+"/",bytes(f));
        b.append("Dung lượng tính theo chiều dài file, có thể khác số Android do block filesystem và dữ liệu hệ thống.");
        return b.toString();
    }
    private static void add(StringBuilder b,String name,long n){b.append(name).append(": ").append(CacheOptions.size(n)).append('\n');}
}
