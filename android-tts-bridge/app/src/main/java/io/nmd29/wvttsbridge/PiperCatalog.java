package io.nmd29.wvttsbridge;

import android.content.Context;
import okhttp3.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** The catalogue is metadata only; never execute code or bundle voices from a provider. */
final class PiperCatalog {
    static final String HUB="PiperHub", NGHI="NghiTTS";
    static final String NGHI_URL="https://nghitts.app/api/models";
    static final String HUB_URL="https://raw.githubusercontent.com/itsbeko/piperhub/main/src/data/models.json";
    static final long CATALOG_LIMIT=12L*1024*1024;
    static final OkHttpClient HTTP=new OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS)
        .readTimeout(35,TimeUnit.SECONDS).followSslRedirects(false).build();
    static final class Voice {
        final String name,source,model,config,detail;
        Voice(String n,String s,String m,String c,String d){name=n;source=s;model=m;config=c;detail=d;}
        String key(){return model+"\n"+config;}
    }
    static final class Job {
        private volatile Call call; volatile boolean canceled;
        void cancel(){canceled=true;Call c=call;if(c!=null)NetworkCleanup.cancel(c);}
        void check()throws IOException{if(canceled||Thread.currentThread().isInterrupted())throw new IOException("Đã hủy");}
        Response open(OkHttpClient client,Request req)throws IOException{
            check();Call next=client.newCall(req);call=next;if(canceled)next.cancel();return next.execute();
        }
    }
    /** A dialog owns only its own task; stale dismiss/completion cannot cancel a new download. */
    static final class JobSlot {
        private Job current;
        boolean busy(){return current!=null;}
        Job begin(){if(current!=null)throw new IllegalStateException("Job đang chạy");return current=new Job();}
        boolean complete(Job expected){if(current!=expected)return false;current=null;return true;}
        void cancel(){Job owned=current;current=null;if(owned!=null)owned.cancel();}
    }
    interface Progress { void update(long bytes,long total); }
    static String read(InputStream in,long limit)throws IOException{
        try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;while((n=source.read(b))!=-1){if((long)out.size()+n>limit)throw new IOException("Danh mục quá lớn");out.write(b,0,n);}
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    static String get(Job job,String url,long limit)throws IOException{
        try(Response r=job.open(HTTP,new Request.Builder().url(url).header("User-Agent","BiliDub/0.7.6").build())){
            if(!r.isSuccessful()||r.body()==null)throw new IOException("HTTP "+r.code());
            return read(r.body().byteStream(),limit);
        }
    }
    static List<Voice> parseHub(String raw)throws Exception{
        JSONArray a=new JSONArray(raw);LinkedHashMap<String,Voice> voices=new LinkedHashMap<>();
        for(int i=0;i<a.length();i++){
            JSONObject j=a.optJSONObject(i);if(j==null||!"vi".equals(j.optString("lang"))||!j.optBoolean("usable")||j.optBoolean("piperPlus"))continue;
            String repo=j.optString("repo"),model=j.optString("onnx"),cfg=j.optString("json");
            if(!repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")||!validPath(model,".onnx")||!validPath(cfg,".json"))continue;
            String base="https://huggingface.co/"+repo+"/resolve/main/";
            String label=j.optString("name",model).replaceFirst("(?i)\\s*-\\s*Vietnamese.*$","").trim();
            Voice v=new Voice(label,HUB,base+encodePath(model),base+encodePath(cfg),repo+" · "+j.optString("quality","")+" · "+j.optInt("voices",1)+" giọng · "+j.optString("license","Không rõ giấy phép"));
            voices.put(v.key(),v);
        }
        return new ArrayList<>(voices.values());
    }
    static boolean validPath(String p,String suffix){
        if(p.isEmpty()||p.length()>512||p.startsWith("/")||p.contains("\\")||!p.endsWith(suffix))return false;
        for(String s:p.split("/",-1))if(s.isEmpty()||s.equals(".")||s.equals(".."))return false;
        return true;
    }
    static String encodePath(String p){
        HttpUrl.Builder b=new HttpUrl.Builder().scheme("https").host("example.invalid");
        for(String segment:p.split("/",-1))b.addPathSegment(segment);
        return b.build().encodedPath().substring(1);
    }
    static List<Voice> parseNghi(String raw)throws Exception{
        JSONArray a=new JSONObject(raw).getJSONArray("models");LinkedHashMap<String,Voice> voices=new LinkedHashMap<>();
        for(int i=0;i<a.length();i++){
            String n=a.optString(i,"").trim();if(n.isEmpty()||n.contains("/")||n.contains("\\")||n.length()>120||n.equals(".")||n.equals(".."))continue;
            String base="https://nghitts.app/api/model/"+encodePath(n);
            Voice v=new Voice(n,NGHI,base+".onnx",base+".onnx.json","nghitts.app · Tiếng Việt");voices.put(v.key(),v);
        }
        return new ArrayList<>(voices.values());
    }
    static List<Voice> load(Context c,String src,boolean refresh,Job job)throws Exception{
        boolean hub=HUB.equals(src);String name=hub?"piperhub-vi.json":"nghitts-vi.json";
        File cache=new File(c.getFilesDir(),name);
        if(refresh){
            String raw=get(job,hub?HUB_URL:NGHI_URL,CATALOG_LIMIT);
            List<Voice> list=hub?parseHub(raw):parseNghi(raw);
            if(list.isEmpty())throw new IOException("Danh mục rỗng");
            File tmp=new File(c.getFilesDir(),name+".tmp");
            try{try(OutputStream out=new FileOutputStream(tmp)){out.write(raw.getBytes(StandardCharsets.UTF_8));}if(!tmp.renameTo(cache))throw new IOException("Không lưu được danh mục");}
            finally{tmp.delete();}
            return list;
        }
        if(cache.isFile())try{String raw=read(new FileInputStream(cache),CATALOG_LIMIT);List<Voice> list=hub?parseHub(raw):parseNghi(raw);if(!list.isEmpty())return list;}catch(Exception ignored){}
        String raw=read(c.getAssets().open(name),CATALOG_LIMIT);
        return hub?parseHub(raw):parseNghi(raw);
    }
    static void download(Job job,String url,File to,long max,Progress progress)throws Exception{
        try(Response r=job.open(HTTP,new Request.Builder().url(url).header("User-Agent","BiliDub/0.7.6").build())){
            if(!r.isSuccessful()||r.body()==null)throw new IOException("HTTP "+r.code());
            String type=r.header("Content-Type","");
            if(type.toLowerCase(Locale.ROOT).contains("text/html"))throw new IOException("Nguồn trả về trang web, không phải model");
            long total=r.body().contentLength();if(total>max)throw new IOException("File quá lớn");
            if(total>0&&to.getParentFile().getUsableSpace()<total+4*1024*1024)throw new IOException("Không đủ bộ nhớ trống");
            try(InputStream in=r.body().byteStream();OutputStream out=new FileOutputStream(to)){
                byte[] b=new byte[65536];long count=0,last=0;int n;
                while((n=in.read(b))!=-1){job.check();count+=n;if(count>max)throw new IOException("File quá lớn");out.write(b,0,n);long now=System.nanoTime();if(progress!=null&&now-last>200000000L){progress.update(count,total);last=now;}}
                if(count==0||(total>=0&&count!=total))throw new IOException("File tải chưa đầy đủ");
                if(progress!=null)progress.update(count,total);
            }
        }
    }
    static String remoteHash(Job job,Voice v)throws IOException{
        if(!HUB.equals(v.source))return "";
        try(Response r=job.open(HTTP.newBuilder().followRedirects(false).build(),new Request.Builder().url(v.model).header("User-Agent","BiliDub/0.7.6").head().build())){
            String s=r.header("X-Linked-ETag","").replace("\"","").toLowerCase(Locale.ROOT);
            return s.matches("[a-f0-9]{64}")?s:"";
        }
    }
}
