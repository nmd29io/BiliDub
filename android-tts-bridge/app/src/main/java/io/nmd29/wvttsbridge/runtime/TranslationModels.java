package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import io.nmd29.wvttsbridge.narration.Settings;

/** Registry of pinned model revisions; installation and runtime readiness are independent. */
public final class TranslationModels {
    private TranslationModels(){}
    public static final String HACHIMI="hachimi2-30-qt-int8-v1";
    private static final String BASE="https://huggingface.co/ngocdang83/Hachimi2-30-QT/resolve/a66b21fc1e132265059f860e461b06882aa9ef35/";
    private static final String[][] FILES={
        {"onnx/int8/encoder.onnx","1e53649db3dc565bd403c10b28145673f2ff72b340dbe4ce12df86465f1b7b79"},
        {"onnx/int8/decoder.onnx","293d448d4047b009c280cdf674f2b53fb2a137548870bc5ee6b189ad71040464"},
        {"source.spm","8968d469b328b66cec0318f8f4d5cd2e0d70de7744d1f5868cc5b7aa08bdad8e"},
        {"target.spm","40841ad979a7cd8fcef57e968f2641da1e57436bf1e3c71b609c8afdf6a311bf"},
        {"vocab.json","e72a18964f720a5b910a8ad71617e3c0decbe82e60d46a4f792885c4cf70d168"},
        {"t2s_runtime_convention_v1.json","5d33444c64db89273bd63426cf19124ac6ff649c3d31b5d1dde4e1a3da445bf8"},
        {"LICENSE.md","6ba9226e2b9dd94980eab143a0772ec7184d37561561ee6dd58b9e3481c88c76"}
    };
    private static final class Spec {
        final String id,title,base; final String[][] files;
        Spec(String id,String title,String base,String[][] files){this.id=id;this.title=title;this.base=base;this.files=files;}
        File dir(Context c){return new File(directory(c),id);}
    }
    private static final List<Spec> REGISTRY=Collections.singletonList(new Spec(HACHIMI,"Hachimi2-30-QT INT8",BASE,FILES));
    public static File directory(Context c){return new File(c.getFilesDir(),"translation-models");}
    private static Spec spec(String id)throws IOException{
        for(Spec spec:REGISTRY)if(spec.id.equals(id))return spec;
        throw new IOException("Model dịch không hỗ trợ");
    }
    private static File file(File d,String path){return new File(d,new File(path).getName());}
    // The marker is written only after verifying every hash and atomically placing the files.
    private static boolean installed(Context c,Spec spec){
        File d=spec.dir(c);
        if(!new File(d,"verified-v1").isFile())return false;
        for(String[] f:spec.files)if(!file(d,f[0]).isFile()||file(d,f[0]).length()==0)return false;
        return true;
    }
    public static boolean ready(Context c,String id){
        try{return installed(c,spec(id))&&TranslationRuntime.ready(c);}catch(IOException e){return false;}
    }
    public static List<ModelEntry> entries(Context c){
        String selected="";try{Settings s=Settings.load(c.getFilesDir());if(s.translate)selected=s.offlineModel;}catch(Exception ignored){}
        List<ModelEntry> result=new ArrayList<>();
        for(Spec spec:REGISTRY){
            long size=0;for(String[] f:spec.files)size+=file(spec.dir(c),f[0]).length();
            boolean installed=installed(c,spec);
            result.add(new ModelEntry(spec.id,spec.title,"Trung → Việt · Offline · CC BY-SA 4.0"+(installed&&!ready(c,spec.id)?" · Cần runtime chung":""),size>0?size:40_000_000,installed,spec.id.equals(selected)));
        }
        return result;
    }
    public static List<ModelEntry> selectable(Context c){
        List<ModelEntry> result=new ArrayList<>();
        for(ModelEntry entry:entries(c))if(ready(c,entry.id))result.add(entry);
        return result;
    }
    private static void verify(File d,Spec spec)throws Exception{
        for(String[] f:spec.files)if(!f[1].equals(PiperModels.sha(file(d,f[0]))))throw new IOException("Model sai SHA-256: "+f[0]);
    }
    public static void download(Context c,String id,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        Spec spec=spec(id);if(installed(c,spec)){verify(spec.dir(c),spec);return;}
        File dst=spec.dir(c),parent=dst.getParentFile();
        if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Không tạo được thư mục model");
        File tmp=java.nio.file.Files.createTempDirectory(parent.toPath(),"hachimi-").toFile();
        try{
            long done=0;
            for(String[] f:spec.files){
                job.check();File out=file(tmp,f[0]);long offset=done;
                PiperCatalog.download(job,spec.base+f[0],out,f[0].endsWith(".onnx")?48_000_000:4_000_000,(n,t)->{if(progress!=null)progress.update(offset+n,40_000_000);});
                if(!f[1].equals(PiperModels.sha(out)))throw new IOException("Model sai SHA-256: "+f[0]);done+=out.length();
            }
            job.check();new File(tmp,"verified-v1").createNewFile();
            if(dst.exists())MpvRuntimePack.delete(dst);
            java.nio.file.Files.move(tmp.toPath(),dst.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        }finally{if(tmp.exists())MpvRuntimePack.delete(tmp);}
    }
    public static synchronized void remove(Context c,String id)throws Exception{
        Spec spec=spec(id);
        Settings s=Settings.load(c.getFilesDir());if(id.equals(s.offlineModel))throw new IOException("Chọn bộ dịch khác trước khi xóa");
        TranslationRuntime.unload();MpvRuntimePack.delete(spec.dir(c));
    }
    static synchronized void warmSelected(Context c)throws Exception{
        Settings settings=Settings.load(c.getFilesDir());
        if(!settings.translate||!settings.isOffline()){TranslationRuntime.unload();return;}
        Spec spec=spec(settings.offlineModel);
        if(ready(c,spec.id))TranslationRuntime.warm(c,spec.dir(c),()->verify(spec.dir(c),spec));
    }
    public static synchronized String translate(Context c,String id,String text,BooleanSupplier active)throws Exception{
        if(text.trim().isEmpty()||text.length()>4000)throw new IOException("Nhập 1–4000 ký tự");
        Spec spec=spec(id);if(!ready(c,id))throw new IOException("Model hoặc runtime dịch offline chưa sẵn sàng");
        if(!active.getAsBoolean())throw new InterruptedIOException("Cancelled");
        if(!HACHIMI.equals(id))throw new IOException("Backend model chưa hỗ trợ");
        return TranslationRuntime.translate(c,spec.dir(c),text,active,()->verify(spec.dir(c),spec));
    }
}
