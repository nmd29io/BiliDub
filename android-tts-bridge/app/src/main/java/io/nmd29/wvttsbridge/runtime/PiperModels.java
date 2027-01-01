package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.narration.VoiceCommit;
import android.content.*;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

public final class PiperModels {
    public static final String ENGINE="builtin:piper";
    static final long MAX_MODEL=512L*1024*1024;
    public static final class Model {
        public final String id,label;public final File model,config;public final PiperConfig info;
        public Model(File dir)throws Exception{
            id=dir.getName();model=new File(dir,"voice.onnx");config=new File(dir,"voice.onnx.json");
            if(!model.isFile()||!config.isFile()||model.length()<1024)throw new IOException("Thiếu model");
            File labelFile=new File(dir,"name.txt");String fallback=labelFile.isFile()?PiperConfig.read(labelFile).trim():id;
            info=PiperConfig.parse(PiperConfig.read(config),fallback);
            label=fallback.equals(id)?info.name:fallback;
        }
        public String display(){return label+(info.language.isEmpty()?"":" · "+info.language)+" · "+(model.length()/1048576)+" MB";}
    }
    public static File root(Context c){return new File(c.getFilesDir(),"piper-models");}
    public static List<Model> list(Context c){
        ArrayList<Model> items=new ArrayList<>();File[] dirs=root(c).listFiles();
        if(dirs!=null)for(File f:dirs)if(f.isDirectory()&&validId(f.getName()))try{items.add(new Model(f));}catch(Exception ignored){}
        items.sort(Comparator.comparing(m->m.label.toLowerCase(Locale.ROOT)));return items;
    }
    static boolean validId(String id){return id!=null&&id.matches("[a-f0-9]{32}");}
    public static Model selected(Context c)throws Exception{
        String id=TtsChoices.prefs(c).getString("ttsVoice","");
        if(!validId(id))throw new IOException("Chưa chọn model Piper. Mở Giọng đọc để nhập model.");
        return new Model(new File(root(c),id));
    }
    public static String name(Context c,Uri uri){
        try(Cursor cur=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cur!=null&&cur.moveToFirst())return cur.getString(0);
        }catch(Exception ignored){}return "model";
    }
    private static void copy(Context c,Uri uri,File file,long limit)throws Exception{
        try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)){
            if(in==null)throw new IOException("Không mở được file");byte[] b=new byte[65536];long size=0;int n;
            while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedException();size+=n;if(size>limit)throw new IOException("File quá lớn");out.write(b,0,n);}
            if(size==0)throw new IOException("File trống");
        }
    }
    public static Model install(Context c,Uri modelUri,Uri configUri)throws Exception{
        File root=root(c);if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Không tạo được thư mục model");
        String id=UUID.randomUUID().toString().replace("-","");
        File temp=new File(root,"tmp-"+id),target=new File(root,id);
        if(!temp.mkdir())throw new IOException("Không tạo được thư mục tạm");
        try{
            File cfg=new File(temp,"voice.onnx.json");
            copy(c,configUri,cfg,PiperConfig.MAX_CONFIG);
            String fallback=name(c,modelUri).replaceFirst("(?i)\\.onnx$","").trim();
            if(fallback.isEmpty())fallback="Piper";
            if(fallback.length()>128)fallback=fallback.substring(0,128);
            PiperConfig.parse(PiperConfig.read(cfg),fallback);
            copy(c,modelUri,new File(temp,"voice.onnx"),MAX_MODEL);
            if(new File(temp,"voice.onnx").length()<1024)throw new IOException("ONNX quá nhỏ");
            try(Writer w=new OutputStreamWriter(new FileOutputStream(new File(temp,"name.txt")),"UTF-8")){w.write(fallback);}
            return commit(c,temp,target,fallback,"","");
        }finally{erase(temp);}
    }
    public static String sha(File f)throws Exception{
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedException();md.update(b,0,n);}}
        StringBuilder hex=new StringBuilder();for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));return hex.toString();
    }
    public static String canonical(Object value)throws Exception{
        if(value instanceof org.json.JSONObject){
            org.json.JSONObject j=(org.json.JSONObject)value;java.util.TreeSet<String> keys=new java.util.TreeSet<>();for(Iterator<String> i=j.keys();i.hasNext();)keys.add(i.next());
            StringBuilder b=new StringBuilder("{");for(String k:keys){if(b.length()>1)b.append(',');b.append(org.json.JSONObject.quote(k)).append(':').append(canonical(j.get(k)));}return b.append('}').toString();
        }
        if(value instanceof org.json.JSONArray){org.json.JSONArray a=(org.json.JSONArray)value;StringBuilder b=new StringBuilder("[");for(int i=0;i<a.length();i++){if(i>0)b.append(',');b.append(canonical(a.get(i)));}return b.append(']').toString();}
        return value instanceof String?org.json.JSONObject.quote((String)value):String.valueOf(value);
    }
    public static String configKey(File f)throws Exception{return canonical(new org.json.JSONObject(PiperConfig.read(f)));}
    public static synchronized String hash(Model m)throws Exception{
        File f=new File(m.model.getParentFile(),"sha256.txt");
        if(f.isFile()){String h=PiperConfig.read(f).trim();if(h.matches("[a-f0-9]{64}"))return h;}
        String h=sha(m.model);
        File stage=new File(f.getParentFile(),".sha256.tmp");
        try{write(stage,h);VoiceCommit.replace(stage,f);}finally{stage.delete();}
        return h;
    }
    private static void write(File f,String s)throws IOException{try(Writer w=new OutputStreamWriter(new FileOutputStream(f),"UTF-8")){w.write(s);}}
    static Set<String> sourceKeys(Model m){
        Set<String> keys=new HashSet<>();File f=new File(m.model.getParentFile(),"sources.json");
        try{org.json.JSONArray a=new org.json.JSONArray(PiperConfig.read(f));for(int i=0;i<a.length();i++)keys.add(a.optString(i));}catch(Exception ignored){}return keys;
    }
    static boolean hasSource(Model m,PiperCatalog.Voice voice){return sourceKeys(m).contains(voice.key());}
    private static void addSource(Model m,String key)throws Exception{
        if(key.isEmpty())return;File f=new File(m.model.getParentFile(),"sources.json");org.json.JSONArray a;
        try{a=new org.json.JSONArray(PiperConfig.read(f));}catch(Exception e){a=new org.json.JSONArray();}
        for(int i=0;i<a.length();i++)if(key.equals(a.optString(i)))return;
        a.put(key);File tmp=new File(f.getParentFile(),"sources.tmp");write(tmp,a.toString());if(!tmp.renameTo(f))throw new IOException("Không lưu được nguồn");
    }
    private static Model match(Context c,String h,String cfg)throws Exception{
        if(h.isEmpty())return null;
        for(Model m:list(c))if(configKey(m.config).equals(cfg)&&hash(m).equals(h))return m;
        return null;
    }
    private static synchronized Model commit(Context c,File tmp,File target,String name,String source,String expected)throws Exception{
        File m=new File(tmp,"voice.onnx"),cfg=new File(tmp,"voice.onnx.json");String h=sha(m);
        if(!expected.isEmpty()&&!expected.equals(h))throw new IOException("SHA-256 model không khớp");
        Model existing=match(c,h,configKey(cfg));
        if(existing!=null){addSource(existing,source);return existing;}
        write(new File(tmp,"name.txt"),name);write(new File(tmp,"sha256.txt"),h);
        if(!source.isEmpty())write(new File(tmp,"sources.json"),new org.json.JSONArray().put(source).toString());
        if(!tmp.renameTo(target))throw new IOException("Không lưu được model");
        Model installed=new Model(target);
        PiperRuntime.installed(c,installed);
        return installed;
    }
    public static Model download(Context c,PiperCatalog.Voice v,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        for(Model m:list(c))if(hasSource(m,v))return m;
        File root=root(c);if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Không tạo được thư mục model");
        String id=UUID.randomUUID().toString().replace("-","");File tmp=new File(root,"tmp-"+id),target=new File(root,id);
        if(!tmp.mkdir())throw new IOException("Không tạo được thư mục tạm");
        try{
            File cfg=new File(tmp,"voice.onnx.json");
            try{PiperCatalog.download(job,v.config,cfg,PiperConfig.MAX_CONFIG,null);
                PiperConfig.parse(PiperConfig.read(cfg),v.name);
            }catch(Exception e){job.check();throw new IOException("Cấu hình JSON: "+e.getMessage(),e);}
            String expected="";try{expected=PiperCatalog.remoteHash(job,v);}catch(IOException e){job.check();}
            Model duplicate=match(c,expected,configKey(cfg));if(duplicate!=null){addSource(duplicate,v.key());return duplicate;}
            job.check();File m=new File(tmp,"voice.onnx");
            try{PiperCatalog.download(job,v.model,m,MAX_MODEL,progress);}catch(Exception e){job.check();throw new IOException("File ONNX: "+e.getMessage(),e);}
            job.check();if(m.length()<1024)throw new IOException("ONNX quá nhỏ");
            return commit(c,tmp,target,v.name,v.key(),expected);
        }finally{erase(tmp);}
    }
    static void rename(Model model,String name)throws IOException{String n=name.trim();if(n.isEmpty()||n.length()>128)throw new IOException("Tên không hợp lệ");write(new File(model.model.getParentFile(),"name.txt"),n);}
    public static void select(Context c,Model m){TtsChoices.prefs(c).edit().putString("ttsEngine",ENGINE).putString("ttsVoice",m.id).putInt("piperSpeaker",0).apply();DongLaoRuntime.releaseMemory();PiperRuntime.warmSelected(c);}
    public static void erase(File f){if(f.isDirectory()){File[] all=f.listFiles();if(all!=null)for(File a:all)erase(a);}f.delete();}
    public static void delete(Context c,Model m){if(validId(m.id))erase(new File(root(c),m.id));}
}
