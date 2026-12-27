package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.infrastructure.NetworkCleanup;

import android.content.Context;
import okhttp3.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** The catalogue is metadata only; never execute code or bundle voices from a provider. */
public final class PiperCatalog {
    static final String HUB="PiperHub", NGHI="NghiTTS";
    static final String NGHI_URL="https://nghitts.app/api/models";
    static final String HUB_URL="https://raw.githubusercontent.com/itsbeko/piperhub/main/src/data/models.json";
    public static final long CATALOG_LIMIT=12L*1024*1024;
    public static final OkHttpClient HTTP=new OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS)
        .readTimeout(35,TimeUnit.SECONDS).followSslRedirects(false).build();
    public static final class Voice {
        public final String name,source,model,config,detail,sample;
        public Voice(String n,String s,String m,String c,String d,String p){name=n;source=s;model=m;config=c;detail=d;sample=p;}
        public String key(){return model+"\n"+config;}
    }
    public static final class Job {
        private volatile Call call; public volatile boolean canceled;
        public void cancel(){canceled=true;Call c=call;if(c!=null)NetworkCleanup.cancel(c);}
        public void check()throws IOException{if(canceled||Thread.currentThread().isInterrupted())throw new IOException("Đã hủy");}
        public Response open(OkHttpClient client,Request req)throws IOException{
            check();Call next=client.newCall(req);call=next;if(canceled)next.cancel();return next.execute();
        }
    }
    /** A dialog owns only its own task; stale dismiss/completion cannot cancel a new download. */
    public static final class JobSlot {
        private Job current;
        public boolean busy(){return current!=null;}
        public Job begin(){if(current!=null)throw new IllegalStateException("Job đang chạy");return current=new Job();}
        public boolean complete(Job expected){if(current!=expected)return false;current=null;return true;}
        public void cancel(){Job owned=current;current=null;if(owned!=null)owned.cancel();}
    }
    public interface Progress { void update(long bytes,long total); }
    public static String read(InputStream in,long limit)throws IOException{
        try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;while((n=source.read(b))!=-1){if((long)out.size()+n>limit)throw new IOException("Danh mục quá lớn");out.write(b,0,n);}
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    public static String get(Job job,String url,long limit)throws IOException{
        try(Response r=job.open(HTTP,new Request.Builder().url(url).header("User-Agent","BiliDub").build())){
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
            Voice v=new Voice(label,HUB,base+encodePath(model),base+encodePath(cfg),repo+" · "+j.optString("quality","")+" · "+j.optInt("voices",1)+" giọng · "+j.optString("license","Không rõ giấy phép"),hubSample(repo,model));
            voices.put(v.key(),v);
        }
        return new ArrayList<>(voices.values());
    }
    static String hubSample(String repo,String model){
        String base=(repo.replace("/","--")+"__"+model.replace("/","_").replaceFirst("\\.onnx$","")).replaceAll("[^a-zA-Z0-9_.-]","_");
        return "https://huggingface.co/datasets/fox3000foxy/piper-samples/resolve/main/"+base+"__sp0__0.wav";
    }
    static String nghiSample(String name){
        switch(name){
            case "Duy Oryx":return "https://nghitts.app/demo/duy_oryx_demo.wav";
            case "Mạnh Dũng":return "https://nghitts.app/demo/manh_dung_demo.wav";
            case "Mỹ Tâm":return "https://nghitts.app/demo/my_tam_demo.wav";
            case "Ngọc Huyền (mới)":return "https://nghitts.app/demo/ngoc_huyen_moi_demo.wav";
            case "Ngọc Ngạn":return "https://nghitts.app/demo/ngoc_ngan_demo.wav";
            case "Trấn Thành":return "https://nghitts.app/demo/tran_thanh_demo.wav";
            case "Việt Thảo":return "https://nghitts.app/demo/viet_thao_demo.wav";
            case "Minh Quang":return "https://nghitts.app/demo/minh_quang_demo.wav";
            case "Mai Phương":return "https://nghitts.app/demo/mai_phuong_demo.wav";
            case "Mỹ Tâm Real":return "https://nghitts.app/demo/my_tam_real_demo.wav";
            case "Chiếu Thành":return "https://nghitts.app/demo/chieu_thanh_demo.wav";
            case "Lạc Phi":return "https://nghitts.app/demo/lac_phi_demo.wav";
            case "Thanh Phương Viettel":return "https://nghitts.app/demo/thanh_phuong_viettel_demo.wav";
            case "Phương Trang":return "https://nghitts.app/demo/phuong_trang_demo.wav";
            case "Thiện Tâm":return "https://nghitts.app/demo/thien_tam_demo.wav";
            case "Ban Mai":return "https://nghitts.app/demo/ban_mai_demo.wav";
            case "Tài An":return "https://nghitts.app/demo/tai_an_demo.wav";
            case "Minh Khang":return "https://nghitts.app/demo/minh_khang_demo.wav";
            default:return "";
        }
    }
    static boolean validPath(String p,String suffix){
        if(p.isEmpty()||p.length()>512||p.startsWith("/")||p.contains("\\")||!p.endsWith(suffix))return false;
        for(String s:p.split("/",-1))if(s.isEmpty()||s.equals(".")||s.equals(".."))return false;
        return true;
    }
    public static String encodePath(String p){
        HttpUrl.Builder b=new HttpUrl.Builder().scheme("https").host("example.invalid");
        for(String segment:p.split("/",-1))b.addPathSegment(segment);
        return b.build().encodedPath().substring(1);
    }
    static List<Voice> parseNghi(String raw)throws Exception{
        JSONArray a=new JSONObject(raw).getJSONArray("models");LinkedHashMap<String,Voice> voices=new LinkedHashMap<>();
        for(int i=0;i<a.length();i++){
            String n=a.optString(i,"").trim();if(n.isEmpty()||n.contains("/")||n.contains("\\")||n.length()>120||n.equals(".")||n.equals(".."))continue;
            String base="https://nghitts.app/api/model/"+encodePath(n);
            Voice v=new Voice(n,NGHI,base+".onnx",base+".onnx.json","nghitts.app · Tiếng Việt",nghiSample(n));voices.put(v.key(),v);
        }
        return new ArrayList<>(voices.values());
    }
    public static List<Voice> load(Context c,String src,boolean refresh,Job job)throws Exception{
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
    private static final OkHttpClient SAMPLE_HTTP=HTTP.newBuilder().connectTimeout(5,TimeUnit.SECONDS).readTimeout(8,TimeUnit.SECONDS).callTimeout(15,TimeUnit.SECONDS).build();
    /** The preview shares DiskCache's WAV budget, eviction, statistics and clear action. */
    static boolean prepareSample(Context context,Job job,Voice voice,File playback)throws Exception{boolean hit=prepareSample(context,job,voice.sample,playback);job.check();DiskCache.get(context).rememberSample(voice);return hit;}
    static List<Voice> cachedSamples(Context context){DiskCache disk=DiskCache.get(context);Map<String,Voice> rows=new LinkedHashMap<>();for(Voice v:disk.knownSamples())rows.put(v.sample,v);for(String src:new String[]{HUB,NGHI})try{for(Voice v:load(context,src,false,new Job()))if(!v.sample.isEmpty()&&disk.hasSample(v.sample))rows.putIfAbsent(v.sample,v);}catch(Exception ignored){}List<Voice> out=new ArrayList<>(rows.values());out.sort(Comparator.comparing(v->v.name));return out;}
    static boolean prepareSample(Context context,Job job,String url,File playback)throws Exception{
        DiskCache cache=DiskCache.get(context);String key=DiskCache.sampleKey(url);
        job.check();byte[] hit=cache.audio(key);
        if(hit!=null){try(OutputStream out=new FileOutputStream(playback)){out.write(hit);}job.check();return true;}
        sample(job,url,playback);job.check();
        byte[] bytes=new byte[(int)playback.length()];
        try(DataInputStream in=new DataInputStream(new FileInputStream(playback))){in.readFully(bytes);}
        if(!DiskCache.wav(bytes))throw new IOException("Mẫu WAV không hợp lệ");
        cache.audio(key,bytes);return false;
    }
    public static void sample(Job job,String url,File to)throws Exception{
        final long limit=4L*1024*1024;
        try(Response r=job.open(SAMPLE_HTTP,new Request.Builder().url(url).header("User-Agent","BiliDub").build())){
            if(!r.isSuccessful()||r.body()==null)throw new IOException("Không có mẫu · HTTP "+r.code());
            if(r.body().contentLength()>limit)throw new IOException("Mẫu quá lớn");
            try(InputStream in=r.body().byteStream();OutputStream out=new FileOutputStream(to)){
                byte[] header=new byte[12];new DataInputStream(in).readFully(header);
                if(!"RIFF".equals(new String(header,0,4,StandardCharsets.US_ASCII))||!"WAVE".equals(new String(header,8,4,StandardCharsets.US_ASCII)))throw new IOException("Mẫu không phải WAV");
                out.write(header);byte[] b=new byte[8192];long count=12;int n;
                while((n=in.read(b))!=-1){job.check();count+=n;if(count>limit)throw new IOException("Mẫu quá lớn");out.write(b,0,n);}
            }
        }
    }
    public static void download(Job job,String url,File to,long max,Progress progress)throws Exception{
        try(Response r=job.open(HTTP,new Request.Builder().url(url).header("User-Agent","BiliDub").build())){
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
        try(Response r=job.open(HTTP.newBuilder().followRedirects(false).build(),new Request.Builder().url(v.model).header("User-Agent","BiliDub").head().build())){
            String s=r.header("X-Linked-ETag","").replace("\"","").toLowerCase(Locale.ROOT);
            return s.matches("[a-f0-9]{64}")?s:"";
        }
    }
}
