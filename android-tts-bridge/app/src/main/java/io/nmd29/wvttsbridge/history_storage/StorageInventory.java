package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.runtime.MpvRuntime;
import io.nmd29.wvttsbridge.runtime.TranslationModels;
import io.nmd29.wvttsbridge.runtime.SharedOrtPack;
import io.nmd29.wvttsbridge.runtime.RuntimeAccess;
import io.nmd29.wvttsbridge.runtime.MpvRuntimePack;
import io.nmd29.wvttsbridge.runtime.PiperConfig;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.runtime.PiperNativePack;
import io.nmd29.wvttsbridge.playback.PlaybackService;

import android.content.Context;
import java.io.File;
import java.nio.file.Files;
import java.util.*;

/** Read-only inventory plus opt-in/startup cleanup of explicitly recognized abandoned transfer files. */
public final class StorageInventory {
    private static final long AGE=24L*60*60*1000;
    private static final String UUID="[a-fA-F0-9-]{32,36}";
    public static long bytes(File f){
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
        if(files.equals(parent))return n.matches("donglao-voices-stage-[0-9]+\\.part")||n.matches("(?:tinyasr|donglao)-runtime-stage-[0-9]+")||n.matches("shared-ort-[0-9]+")||runtimeTemp(n,MpvRuntimePack.ID)||runtimeTemp(n,PiperNativePack.ID)||"piper-espeak-stage".equals(n)||"settings.tmp".equals(n)||"piperhub-vi.json.tmp".equals(n)||"nghitts-vi.json.tmp".equals(n);
        if(new File(files,"translation-models").equals(parent))return n.matches("hachimi-[0-9]+")||runtimeTemp(n,MpvRuntimePack.ID);
        if(new File(files,"asr-models").equals(parent))return n.matches("(?:tmp-|hf-stage-)"+UUID);
        if(new File(files,"tts-models").equals(parent))return n.matches("hf-stage-"+UUID);
        if(new File(files,"piper-models").equals(parent))return n.matches("tmp-"+UUID);
        if(new File(files,"asr-runtime-2.0.4").equals(parent))return n.matches("sherpa-[0-9]+\\.(?:aar|so)");
        if(new File(files,AudioCacheMigration.DIRECTORY).equals(parent)||new File(cache,AudioCacheMigration.DIRECTORY).equals(parent))return n.endsWith(".tmp")||n.endsWith(".new");
        if(cache.equals(parent))return n.matches("donglao-voice-[0-9]+\\.f32")||n.matches("tinyasr-[0-9]+\\.tzf")||n.matches("(?:mpv-arm64-|piper-range-)[0-9]+\\.part")||n.matches("(?:tts-|tts-preview-|piper-sample-)[0-9]+\\.wav");
        return false;
    }
    private static List<File> candidates(Context c){
        File files=c.getFilesDir(),cache=c.getCacheDir();List<File> out=new ArrayList<>();
        for(File dir:new File[]{files,cache,new File(files,"asr-models"),new File(files,"piper-models"),new File(files,"tts-models"),TranslationModels.directory(c),new File(files,"asr-runtime-2.0.4"),new File(files,AudioCacheMigration.DIRECTORY),new File(cache,AudioCacheMigration.DIRECTORY)}){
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
        if(new File(f,".complete").exists()||new File(f,"verified").exists()||new File(f,"verified-v1").exists())return false;
        if("settings.tmp".equals(n)&&!new File(c.getFilesDir(),"settings.json").isFile())return false;
        return true;
    }
    private static void erase(File f){if(Files.isSymbolicLink(f.toPath()))return;for(File x:children(f))erase(x);f.delete();}
    public static synchronized long clean(Context c){
        if(PlaybackService.playbackInUse()||RuntimeAccess.busy())return 0;
        long n=0,now=System.currentTimeMillis();
        for(File f:candidates(c))if(safe(c,f,now)){long before=bytes(f);erase(f);n+=Math.max(0,before-bytes(f));}
        return n;
    }
    public static long database(Context c,String name){
        File db=c.getDatabasePath(name);long n=bytes(db);
        for(String suffix:new String[]{"-wal","-shm","-journal"})n+=bytes(new File(db.getPath()+suffix));
        return n;
    }
    /** Each category is a disjoint byte count; temporary files are a separate subset, not added twice. */
    public static final class Snapshot {
        public long data,cache,temporary;
        int duplicateModels;
        final Map<String,Long> amounts=new LinkedHashMap<>(),directories=new LinkedHashMap<>();
        public long get(String name){return amounts.getOrDefault(name,0L);}
        public long sum(String... keys){long n=0;for(String key:keys)n+=get(key);return n;}
        public void put(String name,long size){amounts.put(name,Math.max(0,size));}
        public long models(){return sum("asrModels","piperModels","translationModels","ttsModels");}
        public long runtime(){return sum("mpv","piper","sherpa","espeak","sharedOrt","viettinyQuickJs","tinyasrRuntime","donglaoRuntime");}
    }
    public static Snapshot snapshot(Context c){
        File files=c.getFilesDir(),cache=c.getCacheDir(),root=c.getDataDir();
        Snapshot s=new Snapshot();
        long total=bytes(root);s.cache=bytes(cache)+bytes(c.getCodeCacheDir());s.data=Math.max(0,total-s.cache);
        s.put("mpv",bytes(MpvRuntime.directory(c)));s.put("piper",bytes(PiperNativePack.directory(c)));
        s.put("sherpa",bytes(new File(files,"asr-runtime-2.0.4")));s.put("espeak",bytes(new File(files,"piper-espeak-0295dce")));
        s.put("sharedOrt",bytes(SharedOrtPack.directory(c)));s.put("viettinyQuickJs",bytes(io.nmd29.wvttsbridge.runtime.VietTinyRuntimePack.directory(c)));s.put("translationModels",bytes(TranslationModels.directory(c)));
        s.put("tinyasrRuntime",bytes(io.nmd29.wvttsbridge.runtime.SpeechRuntimePack.TINYASR.directory(c)));s.put("donglaoRuntime",bytes(io.nmd29.wvttsbridge.runtime.SpeechRuntimePack.DONG.directory(c)));
        s.put("asrModels",bytes(new File(files,"asr-models")));s.put("piperModels",bytes(new File(files,"piper-models")));s.put("ttsModels",bytes(new File(files,"tts-models"))+bytes(io.nmd29.wvttsbridge.runtime.DongLaoVoicePack.file(c)));
        Map<String,String> seen=new HashMap<>();
        for(PiperModels.Model model:PiperModels.list(c))try{
            File sha=new File(model.model.getParentFile(),"sha256.txt");
            if(!sha.isFile()||sha.length()>128)continue;
            String hash=PiperConfig.read(sha).trim();if(!hash.matches("[a-f0-9]{64}"))continue;
            if(seen.putIfAbsent(CueContext.hash(hash,PiperModels.configKey(model.config)),model.id)!=null)s.duplicateModels++;
        }catch(Exception ignored){}
        s.put("legacyAudio",bytes(new File(files,AudioCacheMigration.DIRECTORY)));s.put("asr",bytes(new File(files,"asr-segments-v1")));
        s.put("translation",database(c,"translations-v1.db"));s.put("history",database(c,"watch-history-v2.db"));
        s.put("settings",bytes(new File(root,"shared_prefs"))+bytes(new File(files,"settings.json")));
        s.put("log",bytes(new File(files,"bridge-log-v1.txt"))+bytes(new File(files,"previous-java-crash.txt")));
        s.put("webview",bytes(new File(root,"app_webview")));
        long dataKnown=s.models()+s.runtime()+s.sum("legacyAudio","translation","history","settings","log","webview","asr");
        s.put("otherData",Math.max(0,s.data-dataKnown));

        File audio=new File(cache,AudioCacheMigration.DIRECTORY),explore=new File(cache,"explore-v1");
        long samples=0,tts=0;
        for(File f:children(audio)){
            long n=bytes(f);String name=f.getName();
            if(name.startsWith("piper-sample-")&&(name.endsWith(".wav")||name.endsWith(".wav.json")))samples+=n;
            else if(name.endsWith(".wav"))tts+=n;
        }
        s.put("tts",tts);s.put("samples",samples);s.put("audioOther",Math.max(0,bytes(audio)-tts-samples));
        s.put("biliLists",bytes(new File(explore,"lists"))+bytes(new File(explore,"subtitle-status")));s.put("platformLists",bytes(new File(explore,"platform-lists")));s.put("webLists",bytes(new File(explore,"web-lists")));
        s.put("covers",bytes(new File(explore,"covers")));s.put("titles",bytes(new File(explore,"titles")));
        s.put("subtitles",bytes(new File(cache,"raw-subtitles")));s.put("asrLegacy",bytes(new File(cache,"asr-segments-v1")));s.put("mpvCache",bytes(new File(cache,"mpv")));
        s.put("otherCache",Math.max(0,s.cache-s.sum("tts","samples","audioOther","biliLists","platformLists","webLists","covers","titles","subtitles","asrLegacy","mpvCache")));
        s.temporary=temporaryBytes(c);
        for(File f:children(root))if(f.isDirectory()&&!Files.isSymbolicLink(f.toPath()))s.directories.put(f.getName()+"/",bytes(f));
        return s;
    }
}
