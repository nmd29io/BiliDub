package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;

/** Public Hub metadata and verified, staged model downloads. Engine availability is separate from data installation. */
public final class HuggingFaceModels {
    private HuggingFaceModels(){}
    private static final String HUB="https://huggingface.co/", MARKER=".hf-manifest.json";
    private static final long METADATA_LIMIT=4L*1024*1024;
    static final class Part {
        final String path,hash;final long size;final boolean lfs;
        Part(String path,long size,String hash,boolean lfs){this.path=path;this.size=size;this.hash=hash;this.lfs=lfs;}
        String name(){return HuggingFacePolicy.basename(path);}
    }
    static final class Pack {
        final HuggingFacePolicy.Spec spec;final String revision;final List<Part> parts;final long bytes;
        Pack(HuggingFacePolicy.Spec spec,String revision,List<Part> parts)throws IOException{
            if(!HuggingFacePolicy.revision(revision)||!spec.revision.isEmpty()&&!spec.revision.equals(revision))throw new IOException("Revision model không hợp lệ");
            if(parts.size()!=spec.paths.size())throw new IOException("Thiếu file model");
            long total=0;Set<String> names=new HashSet<>();
            for(Part p:parts){
                if(!spec.paths.contains(p.path)||!names.add(p.path)||p.size<=0||p.size>HuggingFacePolicy.MAX_FILE||!HuggingFacePolicy.hash(p.hash,p.lfs)
                    ||(!p.lfs&&!p.path.equals("phonemes.json"))||p.path.equals("phonemes.json")&&p.size>2L*1024*1024)throw new IOException("File model không hợp lệ");
                if(spec.asr()&&spec.id.equals(HuggingFacePolicy.TINY_PREFIX+"zh")&&!p.hash.equals("533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59"))throw new IOException("SHA-256 TinyASR Trung không khớp bản chính thức");
                if(spec.asr()&&spec.id.equals(HuggingFacePolicy.TINY_PREFIX+"vi")&&!p.hash.equals("57435cb0ccc03aabd571b15fe550dcb5474f7abc75d4e7f541aaa7d5cf6d25fe"))throw new IOException("SHA-256 TinyASR Việt không khớp bản chính thức");
                total+=p.size;if(total>HuggingFacePolicy.MAX_PACK)throw new IOException("Gói model quá lớn");
            }
            this.spec=spec;this.revision=revision;this.parts=Collections.unmodifiableList(new ArrayList<>(parts));this.bytes=total;
        }
    }
    private static String metadataUrl(HuggingFacePolicy.Spec spec){
        return HUB+"api/models/"+spec.repo+(spec.revision.isEmpty()?"":"/revision/"+spec.revision)+"?blobs=true";
    }
    private static JSONObject metadata(PiperCatalog.Job job,HuggingFacePolicy.Spec spec)throws Exception{
        job.check();JSONObject data=new JSONObject(PiperCatalog.get(job,metadataUrl(spec),METADATA_LIMIT));job.check();
        if(!spec.repo.equals(data.optString("id"))||data.optBoolean("private")||!HuggingFacePolicy.revision(data.optString("sha"))
            ||!spec.revision.isEmpty()&&!spec.revision.equals(data.optString("sha")))throw new IOException("Metadata Hugging Face không khớp");
        return data;
    }
    static Pack parse(HuggingFacePolicy.Spec spec,JSONObject json)throws Exception{
        if(!spec.repo.equals(json.optString("id"))||json.optBoolean("private"))throw new IOException("Kho model không khớp");
        JSONArray all=json.getJSONArray("siblings");List<Part> parts=new ArrayList<>();
        for(int i=0;i<all.length();i++){
            JSONObject f=all.getJSONObject(i);String path=f.optString("rfilename");
            if(!spec.paths.contains(path))continue;
            JSONObject lfs=f.optJSONObject("lfs");
            long size=f.optLong("size",-1);
            if(lfs!=null){
                if(lfs.optLong("size",-1)!=size)throw new IOException("Dung lượng Git LFS không khớp");
                parts.add(new Part(path,size,lfs.optString("sha256"),true));
            }else parts.add(new Part(path,size,f.optString("blobId"),false));
        }
        return new Pack(spec,json.getString("sha"),parts);
    }
    static List<Pack> catalog(PiperCatalog.Job job,String repo)throws Exception{
        String verified=HuggingFacePolicy.repo(repo);if(verified.isEmpty())throw new IOException("Kho chưa có bộ tương thích trong BiliDub");
        HuggingFacePolicy.Spec seed=verified.equals(HuggingFacePolicy.TINY)?HuggingFacePolicy.tiny("zh"):HuggingFacePolicy.dong();
        JSONObject json=metadata(job,seed);List<Pack> packs=new ArrayList<>();
        if(!seed.asr())packs.add(parse(seed,json));
        else{
            JSONArray files=json.getJSONArray("siblings");Set<String> seen=new HashSet<>();
            for(int i=0;i<files.length();i++){
                String lang=HuggingFacePolicy.tinyLanguage(files.getJSONObject(i).optString("rfilename"));
                if(!lang.isEmpty()&&seen.add(lang))packs.add(parse(HuggingFacePolicy.tiny(lang),json));
            }
            packs.sort(Comparator.comparing(p->p.spec.title));
        }
        if(packs.isEmpty())throw new IOException("Không tìm thấy model đúng định dạng");
        return packs;
    }
    static Pack resolve(PiperCatalog.Job job,HuggingFacePolicy.Spec spec)throws Exception{return parse(spec,metadata(job,spec));}
    static File directory(Context c,HuggingFacePolicy.Spec spec){return new File(new File(c.getFilesDir(),spec.asr()?"asr-models":"tts-models"),spec.id);}
    private static JSONObject manifest(Pack pack)throws JSONException{
        JSONObject result=new JSONObject().put("id",pack.spec.id).put("repo",pack.spec.repo).put("revision",pack.revision);
        JSONArray files=new JSONArray();for(Part p:pack.parts)files.put(new JSONObject().put("path",p.path).put("size",p.size).put("hash",p.hash).put("lfs",p.lfs));
        return result.put("files",files);
    }
    private static Pack installedManifest(File folder,HuggingFacePolicy.Spec spec)throws Exception{
        JSONObject data=new JSONObject(PiperCatalog.read(new FileInputStream(new File(folder,MARKER)),64*1024));
        if(!spec.id.equals(data.getString("id"))||!spec.repo.equals(data.getString("repo")))throw new IOException("Manifest model không khớp");
        JSONArray files=data.getJSONArray("files");List<Part> parts=new ArrayList<>();
        for(int i=0;i<files.length();i++){JSONObject f=files.getJSONObject(i);parts.add(new Part(f.getString("path"),f.getLong("size"),f.getString("hash"),f.getBoolean("lfs")));}
        return new Pack(spec,data.getString("revision"),parts);
    }
    private static Pack installedPack(Context c,HuggingFacePolicy.Spec spec){
        try{
            File dir=directory(c,spec);Pack pack=installedManifest(dir,spec);
            for(Part p:pack.parts){File f=new File(dir,p.name());if(!f.isFile()||f.length()!=p.size)return null;}
            return pack;
        }catch(Exception e){return null;}
    }
    public static boolean isTiny(String id){HuggingFacePolicy.Spec spec=HuggingFacePolicy.spec(id);return spec!=null&&spec.asr();}
    public static String tinyLanguage(String id){
        if(!isTiny(id))return "";
        String group=id.substring(HuggingFacePolicy.TINY_PREFIX.length());
        for(String l:group.split("-"))if(Arrays.asList("zh","vi","yue","en","ja","ko").contains(l))return l;
        return "";
    }
    public static boolean tinyCompatible(String id,String language){return isTiny(id)&&!language.isEmpty()&&Arrays.asList("zh","vi","yue","en","ja","ko").contains(language)&&Arrays.asList(id.substring(HuggingFacePolicy.TINY_PREFIX.length()).split("-")).contains(language);}
    public static boolean ready(Context c,String id){
        HuggingFacePolicy.Spec spec=HuggingFacePolicy.spec(id);
        return spec!=null&&(!spec.asr()||!tinyLanguage(id).isEmpty())&&SpeechRuntimePack.forModel(spec).ready(c)&&installedPack(c,spec)!=null;
    }
    public static String revision(Context c,String id){
        HuggingFacePolicy.Spec spec=HuggingFacePolicy.spec(id);Pack p=spec==null?null:installedPack(c,spec);return p==null?"":p.revision;
    }
    public static File verifiedModel(Context c,String id)throws Exception{
        HuggingFacePolicy.Spec spec=HuggingFacePolicy.spec(id);
        if(spec==null||!ready(c,id))throw new IOException("Cần cài model và runtime");
        verify(c,spec,new PiperCatalog.Job());
        return new File(directory(c,spec),HuggingFacePolicy.basename(spec.paths.get(0)));
    }
    static boolean owns(String id){return HuggingFacePolicy.spec(id)!=null;}
    static ModelEntry entry(Context c,HuggingFacePolicy.Spec spec){
        Pack pack=installedPack(c,spec);
        boolean ready=ready(c,spec.id);
        android.content.SharedPreferences prefs=c.getSharedPreferences("bridge",Context.MODE_PRIVATE);
        boolean selected=spec.asr()?"offline".equals(prefs.getString("asrMode","offline"))&&spec.id.equals(prefs.getString("asrModel","")):spec.id.equals(prefs.getString("ttsEngine",""));
        return new ModelEntry(spec.id,spec.title,spec.detail+" · Hugging Face · "+(ready?"Sẵn sàng":spec.asr()&&tinyLanguage(spec.id).isEmpty()?"Ngôn ngữ chưa hỗ trợ":"Cần model / runtime"),pack!=null?pack.bytes:spec.estimate,pack!=null,ready&&selected);
    }
    static List<ModelEntry> entries(Context c,boolean asr){
        LinkedHashMap<String,HuggingFacePolicy.Spec> specs=new LinkedHashMap<>();
        if(asr){for(String lang:new String[]{"zh","vi","yue","en-es-it-pt"}){HuggingFacePolicy.Spec spec=HuggingFacePolicy.tiny(lang);specs.put(spec.id,spec);}}
        else {HuggingFacePolicy.Spec spec=HuggingFacePolicy.dong();specs.put(spec.id,spec);}
        File root=new File(c.getFilesDir(),asr?"asr-models":"tts-models");File[] dirs=root.listFiles();
        if(dirs!=null)for(File dir:dirs){HuggingFacePolicy.Spec spec=HuggingFacePolicy.spec(dir.getName());if(spec!=null&&spec.asr()==asr&&dir.isDirectory())specs.putIfAbsent(spec.id,spec);}
        List<ModelEntry> out=new ArrayList<>();for(HuggingFacePolicy.Spec spec:specs.values())out.add(entry(c,spec));return out;
    }
    private static void verifyPart(File file,Part p,PiperCatalog.Job job)throws Exception{
        job.check();if(!file.isFile()||file.length()!=p.size||!p.hash.equals(HuggingFacePolicy.digest(file,p.lfs)))throw new IOException("Sai kiểm tra toàn vẹn · "+p.name());job.check();
    }
    static void verify(Context c,HuggingFacePolicy.Spec spec,PiperCatalog.Job job)throws Exception{
        File dir=directory(c,spec);Pack pack=installedManifest(dir,spec);
        for(Part p:pack.parts)verifyPart(new File(dir,p.name()),p,job);
    }
    static void install(Context c,Pack pack,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        File dest=directory(c,pack.spec),root=dest.getParentFile();
        if(dest.exists())throw new IOException("Đã có thư mục model; kiểm tra hoặc xóa trước khi tải lại");
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Không tạo được thư mục model");
        if(root.getUsableSpace()<pack.bytes+8L*1024*1024)throw new IOException("Không đủ bộ nhớ trống");
        File stage=new File(root,"hf-stage-"+UUID.randomUUID());
        if(!stage.mkdir())throw new IOException("Không tạo được thư mục tạm");
        try{
            long done=0;
            for(Part p:pack.parts){
                job.check();File file=new File(stage,p.name());long offset=done;
                PiperCatalog.download(job,HUB+pack.spec.repo+"/resolve/"+pack.revision+"/"+p.path+"?download=true",file,p.size,(n,t)->{if(progress!=null)progress.update(offset+n,pack.bytes);});
                verifyPart(file,p,job);done+=p.size;
            }
            try(FileOutputStream out=new FileOutputStream(new File(stage,MARKER))){out.write(manifest(pack).toString().getBytes(StandardCharsets.UTF_8));}
            job.check();Files.move(stage.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE);
        }finally{if(stage.exists())PiperModels.erase(stage);}
    }
    static void remove(Context c,HuggingFacePolicy.Spec spec)throws IOException{
        android.content.SharedPreferences prefs=c.getSharedPreferences("bridge",Context.MODE_PRIVATE);
        if(spec.id.equals(prefs.getString(spec.asr()?"asrModel":"ttsEngine","")))throw new IOException("Chọn model/engine khác trước khi xóa");
        File dir=directory(c,spec);PiperModels.erase(dir);if(dir.exists())throw new IOException("Không xóa được gói model");
    }
}
