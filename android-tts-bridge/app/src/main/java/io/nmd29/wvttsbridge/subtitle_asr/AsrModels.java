package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.runtime.PiperCatalog;
import io.nmd29.wvttsbridge.runtime.ModelEntry;
import io.nmd29.wvttsbridge.runtime.PiperConfig;
import io.nmd29.wvttsbridge.runtime.PiperModels;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.util.*;

/** Pinned model packages. Model loading is owned by AsrJob. */
public final class AsrModels {
    static final long MAX_FILE=512L*1024*1024, MAX_PACK=1024L*1024*1024;
    static final class Part {
        final String name,sha;final long size;
        Part(String n,long s,String h){name=n;size=s;sha=h;}
    }
    static final class Pack {
        final String id,name,languages,mode,repo,revision;final List<Part> parts;final long size;
        Pack(String id,String name,String langs,String mode,String repo,String revision,List<Part> files,long size){
            this.id=id;this.name=name;languages=langs;this.mode=mode;this.repo=repo;this.revision=revision;parts=Collections.unmodifiableList(files);this.size=size;
        }
        String url(Part p){return "https://huggingface.co/"+repo+"/resolve/"+revision+"/"+PiperCatalog.encodePath(p.name)+"?download=true";}
    }
    interface Progress {void update(String part,int index,int count,long bytes,long total);}
    static List<Pack> parse(String raw)throws Exception{
        JSONArray a=new JSONArray(raw);ArrayList<Pack> out=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(int i=0;i<a.length();i++){
            JSONObject j=a.getJSONObject(i);String id=j.getString("id"),repo=j.getString("repo"),rev=j.getString("revision");
            if(!id.matches("[a-z0-9-]{1,64}")||!ids.add(id)||!repo.matches("[A-Za-z0-9_-]+/[A-Za-z0-9_.-]+")||!rev.matches("[a-f0-9]{40}"))throw new IOException("Danh mục ASR không hợp lệ");
            JSONArray parts=j.getJSONArray("files");ArrayList<Part> list=new ArrayList<>();Set<String> names=new HashSet<>();long total=0;
            for(int k=0;k<parts.length();k++){
                JSONObject f=parts.getJSONObject(k);String n=f.getString("name"),h=f.getString("sha256");long size=f.getLong("size");
                if(!n.matches("[A-Za-z0-9_.-]+")||!(n.endsWith(".onnx")||n.endsWith(".txt"))||!names.add(n)||!h.matches("[a-f0-9]{64}")||size<1||size>MAX_FILE)throw new IOException("File ASR không hợp lệ");
                total+=size;if(total>MAX_PACK)throw new IOException("Gói ASR quá lớn");list.add(new Part(n,size,h));
            }
            if(list.size()<2||!names.contains("tokens.txt"))throw new IOException("Thiếu file ASR");
            out.add(new Pack(id,j.getString("name"),j.getString("languages"),j.getString("mode"),repo,rev,list,total));
        }
        return out;
    }
    public static List<ModelEntry> entries(Context c)throws Exception{
        AsrConfig config=AsrConfig.read(c);
        List<ModelEntry> entries=new ArrayList<>();
        for(Pack p:list(c))entries.add(entry(c,p,config));
        entries.add(new ModelEntry("vad","Silero VAD","Phát hiện tiếng nói",AsrVad.SIZE,AsrVad.installed(c),config.vad));
        entries.add(new ModelEntry("classifier","CED-mini","Phân loại âm thanh · INT8",AsrClassifier.SIZE,AsrClassifier.installed(c),config.classifier));
        return entries;
    }
    static ModelEntry entry(Context c,Pack p,AsrConfig config){
        String detail=p.languages+" · "+p.mode+(AsrConfig.compatible(p,config.language)?"":" · Không tương thích ngôn ngữ");
        return new ModelEntry(p.id,p.name,detail,p.size,installed(root(c),p),"offline".equals(config.mode)&&p.id.equals(config.model));
    }
    static List<Pack> list(Context c)throws Exception{return parse(PiperCatalog.read(c.getAssets().open("asr-models.json"),PiperCatalog.CATALOG_LIMIT));}
    static File root(Context c){return new File(c.getFilesDir(),"asr-models");}
    static boolean installed(File root,Pack p){
        File dir=new File(root,p.id);try{if(!p.revision.equals(PiperConfig.read(new File(dir,".complete"))))return false;}catch(IOException e){return false;}
        for(Part f:p.parts){File local=new File(dir,f.name);if(!local.isFile()||local.length()!=f.size)return false;}return true;
    }
    static void verify(File file,Part part)throws Exception{
        if(file.length()!=part.size)throw new IOException("Sai dung lượng "+part.name);
        if(!PiperModels.sha(file).equals(part.sha))throw new IOException("SHA-256 không khớp · "+part.name);
    }
    static void install(File root,Pack pack,PiperCatalog.Job job,Progress progress)throws Exception{
        if(installed(root,pack))return;
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Không tạo được thư mục ASR");
        if(root.getUsableSpace()<pack.size+8*1024*1024)throw new IOException("Không đủ bộ nhớ trống");
        File tmp=new File(root,"tmp-"+UUID.randomUUID()),target=new File(root,pack.id);
        if(!tmp.mkdir())throw new IOException("Không tạo được thư mục tạm");
        try{
            long done=0;
            for(int i=0;i<pack.parts.size();i++){
                job.check();Part part=pack.parts.get(i);long prior=done;int index=i+1;
                File file=new File(tmp,part.name);
                if(progress!=null)progress.update(part.name,index,pack.parts.size(),prior,pack.size);
                PiperCatalog.download(job,pack.url(part),file,part.size,(bytes,total)->{if(progress!=null)progress.update(part.name,index,pack.parts.size(),prior+bytes,pack.size);});
                job.check();verify(file,part);job.check();done+=part.size;
            }
            File marker=new File(tmp,".complete");try(FileOutputStream out=new FileOutputStream(marker)){out.write(pack.revision.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            job.check();
            synchronized(AsrModels.class){
                job.check();if(installed(root,pack))return;
                if(target.exists())PiperModels.erase(target);
                if(!tmp.renameTo(target))throw new IOException("Không lưu được gói ASR");
            }
        }finally{PiperModels.erase(tmp);}
    }
    static void delete(File root,Pack pack){PiperModels.erase(new File(root,pack.id));}
}
